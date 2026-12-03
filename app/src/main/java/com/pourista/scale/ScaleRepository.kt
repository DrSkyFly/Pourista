package com.pourista.scale

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanResult
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import com.pourista.BuildConfig
import com.welie.blessed.BluetoothCentralManager
import com.welie.blessed.BluetoothPeripheral
import com.welie.blessed.ConnectionState
import com.welie.blessed.WriteType
import com.welie.blessed.asUInt8
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.Continuation
import kotlin.coroutines.startCoroutine
import kotlin.math.abs

enum class ConnectionStatus {
    IDLE,

    /** Bluetooth is off on the phone: nothing to search with, and it is not our fault. */
    BLUETOOTH_OFF,
    SCANNING,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
}

data class ScaleState(
    val status: ConnectionStatus = ConnectionStatus.IDLE,
    val deviceName: String? = null,
    /** The current weight on the scale in grams. */
    val weightGrams: Float = 0f,
    /**
     * Flow rate in grams per second, if the scale counts it itself. Null means the scale does
     * not send one, and the engine counts the rate from the weight gain.
     */
    val flowRate: Float? = null,
    val batteryPercent: Int? = null,
    /** Первое измерение именно этого соединения может совпасть с последним весом предыдущего. */
    val hasFreshWeight: Boolean = false,
    val connectionId: Long = 0,
) {
    val isConnected: Boolean get() = status == ConnectionStatus.CONNECTED
    val isBusy: Boolean
        get() = status == ConnectionStatus.SCANNING ||
            status == ConnectionStatus.CONNECTING ||
            status == ConnectionStatus.RECONNECTING
}

/** В активном приложении возвращаемся к поиску в эфире, если соединение так и не стало рабочим. */
internal fun ScaleState.needsFreshScan(waitingMs: Long): Boolean = when (status) {
    ConnectionStatus.RECONNECTING -> true
    ConnectionStatus.CONNECTING -> waitingMs >= 24_000L
    ConnectionStatus.CONNECTED -> !hasFreshWeight && waitingMs >= 40_000L
    else -> false
}

/**
 * The link to the scale: searching, connecting, the weight stream and commands. It lives for
 * as long as the app runs, so the brew screen can be closed and opened without losing the
 * connection.
 */
class ScaleRepository(context: Context) {

    private val appContext = context.applicationContext
    private val central = BluetoothCentralManager(appContext)
    private val adapter: BluetoothAdapter? =
        (appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    /**
     * The last line of defence. The connection library throws exceptions out of coroutines —
     * for example when asked to disconnect from a device it has already forgotten about.
     * Without a handler such an exception goes to the stream handler, that is, to a crash.
     */
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default +
            CoroutineExceptionHandler { _, error ->
                Log.e(TAG, "Failure while working with the scale", error)
            },
    )
    // Serialize scan ownership, connection callbacks, and changes from the UI.
    private val connectionScope = CoroutineScope(scope.coroutineContext + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(ScaleState())
    val state: StateFlow<ScaleState> = _state.asStateFlow()

    private var peripheral: BluetoothPeripheral? = null
    private var reconnectJob: Job? = null
    private var releaseJob: Job? = null
    private var manualScanPending = false
    private var heartbeatJob: Job? = null
    private var tareJob: Job? = null

    /** Ends a search that found nothing: an open-ended scan drains the battery for nobody. */
    private var scanTimeoutJob: Job? = null
    private var scanIsAutomatic = false
    private var autoDiscoveryJob: Job? = null
    private var autoConnectEnabled = false
    private var appForeground = false
    private var resumeManualScan = false
    private var linkAttemptStartedAt = 0L
    private var connectionSequence = 0L

    /**
     * The protocol of the connected scale. Until the first find it is our own: it is the only
     * one checked on hardware, and it is what the app lived with before.
     */
    private var driver: ScaleDriver = FutulaDriver

    /** The user disconnected on purpose — we do not reconnect quietly. */
    private var userDisconnected = false

    /** Whether to put the scale back into grams if it was switched by the button on its body. */
    private var keepGrams = true

    private var connectionObserverStarted = false

    /** The diagnostics looks over the air itself — the ordinary search does not run meanwhile. */
    private var diagnosticScan = false

    private var lastPacketLogAt = 0L

    /** When the scale was last asked to come back to grams. */
    private var lastUnitCommandAt = 0L

    /** A protocol recording is running: the log is kept while it is here. */
    @Volatile
    private var diagnostics: ScaleDiagnostics? = null

    private val _diagnosticsPackets = MutableStateFlow(0)

    /** How many packets are already written: the diagnostics screen shows the counter. */
    val diagnosticsPackets: StateFlow<Int> = _diagnosticsPackets.asStateFlow()

    init {
        /*
          With Bluetooth off the connection library quietly does nothing: no exception, no
          error in the callback. And it does not watch for it being turned on — its STATE_ON
          handler holds nothing but a log line. So we watch the adapter ourselves.
        */
        central.observeAdapterState { adapterState ->
            connectionScope.launch {
                when (adapterState) {
                    BluetoothAdapter.STATE_ON -> onBluetoothOn()
                    BluetoothAdapter.STATE_OFF -> onBluetoothOff()
                }
            }
        }
    }

    private fun onBluetoothOn() {
        if (_state.value.status != ConnectionStatus.BLUETOOTH_OFF) return
        _state.update { it.copy(status = ConnectionStatus.IDLE) }
        if (resumeManualScan) startScan()
    }

    /**
     * Bluetooth has been turned off. The library forgets about the device at that point, and
     * it can no longer be asked to disconnect — it throws an exception. So the reference to the
     * scale is let go right here.
     */
    private fun onBluetoothOff() {
        Log.d(TAG, "Bluetooth turned off")
        reconnectJob?.cancel()
        heartbeatJob?.cancel()
        tareJob?.cancel()
        resumeManualScan = resumeManualScan || (scanTimeoutJob != null && !scanIsAutomatic)
        stopScan(ConnectionStatus.BLUETOOTH_OFF)
        peripheral = null
        _state.update { ScaleState(status = ConnectionStatus.BLUETOOTH_OFF) }
    }

    /**
     * Debug builds only: pretends a scale is connected and pushes readings from outside.
     *
     * The store screenshots are shot with it. An emulator has no Bluetooth and no scale to pair
     * with, while half the screens of the app are about the weight — and they have to be shot in
     * every language of the listing.
     */
    fun simulate(connected: Boolean, grams: Float = 0f, title: String = "LFSmart Scale") {
        if (!BuildConfig.DEBUG) return
        stopScan()
        _state.update {
            if (!connected) {
                ScaleState()
            } else {
                it.copy(
                    status = ConnectionStatus.CONNECTED,
                    deviceName = title,
                    weightGrams = grams,
                    batteryPercent = 96,
                    hasFreshWeight = true,
                    connectionId = if (it.isConnected) it.connectionId else ++connectionSequence,
                )
            }
        }
    }

    private fun bluetoothEnabled(): Boolean = adapter?.isEnabled == true

    fun keepGrams(enabled: Boolean) {
        keepGrams = enabled
        if (!enabled) return
        val current = peripheral ?: return
        val command = driver.unitCommand(WeightUnit.GRAM) ?: return
        scope.launch { sendCommand(current, command) }
    }

    /**
     * Permissions are asked for by the screen, but a search request can arrive here earlier —
     * from the auto-connect at startup, for instance. Without the check the library throws a
     * SecurityException and brings the app down.
     */
    fun hasPermissions(): Boolean = requiredPermissions().all {
        ContextCompat.checkSelfPermission(appContext, it) == PackageManager.PERMISSION_GRANTED
    }

    fun setAutoConnect(enabled: Boolean) {
        if (autoConnectEnabled == enabled) return
        autoConnectEnabled = enabled
        if (enabled) userDisconnected = false
        updateAutoDiscovery()
    }

    fun setAppForeground(foreground: Boolean) {
        appForeground = foreground
        updateAutoDiscovery()
    }

    private fun updateAutoDiscovery() {
        if (!appForeground || !autoConnectEnabled) {
            autoDiscoveryJob?.cancel()
            autoDiscoveryJob = null
            if (scanIsAutomatic) stopScan()
            return
        }
        if (autoDiscoveryJob?.isActive == true) return
        autoDiscoveryJob = connectionScope.launch {
            while (isActive) {
                if (!userDisconnected && !diagnosticScan) {
                    if (_state.value.needsFreshScan(SystemClock.elapsedRealtime() - linkAttemptStartedAt)) {
                        Log.d(TAG, "Restarting discovery after an incomplete scale connection")
                        releaseConnection()
                    } else {
                        scan(automatic = true)
                    }
                }
                delay(AUTO_DISCOVERY_INTERVAL_MS)
            }
        }
    }

    fun startScan() {
        userDisconnected = false
        when (_state.value.status) {
            ConnectionStatus.SCANNING -> stopScan()
            ConnectionStatus.CONNECTING, ConnectionStatus.RECONNECTING -> releaseConnection()
            else -> Unit
        }
        scan(automatic = false)
    }

    @SuppressLint("MissingPermission")
    private fun scan(automatic: Boolean) {
        if (releaseJob?.isActive == true) {
            if (!automatic) manualScanPending = true
            return
        }
        if (_state.value.isConnected || _state.value.isBusy || !hasPermissions()) return
        if (!bluetoothEnabled()) {
            if (!automatic) resumeManualScan = true
            _state.update { it.copy(status = ConnectionStatus.BLUETOOTH_OFF) }
            return
        }
        resumeManualScan = false
        if (diagnosticScan) {
            diagnosticScan = false
            runCatching { central.stopScan() }
        }
        observeConnectionStateOnce()
        _state.update { it.copy(status = ConnectionStatus.SCANNING) }
        scanIsAutomatic = automatic
        Log.d(TAG, if (automatic) "Starting automatic scale search" else "Starting manual scale search")
        val timeout = connectionScope.launch {
            delay(if (autoConnectEnabled && appForeground) AUTO_SCAN_WINDOW_MS else SCAN_TIMEOUT_MS)
            Log.d(TAG, "No scale found, stopping the search")
            stopScan()
        }
        scanTimeoutJob = timeout
        runCatching {
            // We look over the whole air and match the names ourselves: the library compares
            // case-sensitively, and a scale advertised as "TIMEMORE_Dot" did not fall under a
            // lowercase "timemore".
            central.scanForPeripherals(
                { found, scanResult ->
                    connectionScope.launch {
                        if (scanTimeoutJob !== timeout) return@launch
                        val advertised = found.advertisedName(scanResult)
                        val advertisedDriver = ScaleDrivers.forName(advertised)
                        val name = if (advertisedDriver != null) advertised else found.name
                        val matched = advertisedDriver ?: ScaleDrivers.forName(name) ?: return@launch
                        val mark = if (matched.experimental) ", support is in beta" else ""
                        Log.d(TAG, "Found a scale $name (${matched.title}$mark), RSSI ${scanResult.rssi}")
                        stopScan(ConnectionStatus.CONNECTING)
                        linkAttemptStartedAt = SystemClock.elapsedRealtime()
                        peripheral = found
                        driver = matched
                        _state.update { it.copy(deviceName = name) }
                        connect(found)
                    }
                },
                { failure ->
                    connectionScope.launch {
                        if (scanTimeoutJob !== timeout) return@launch
                        Log.d(TAG, "The search failed: $failure")
                        stopScan()
                    }
                },
            )
        }.onFailure { error ->
            Log.d(TAG, "Could not start the search: $error")
            stopScan()
        }
    }

    @SuppressLint("MissingPermission")
    private fun stopScan(nextStatus: ConnectionStatus = ConnectionStatus.IDLE) {
        val timeout = scanTimeoutJob ?: return
        scanTimeoutJob = null
        scanIsAutomatic = false
        timeout.cancel()
        runCatching { central.stopScan() }
        _state.update { it.copy(status = nextStatus) }
    }

    @SuppressLint("MissingPermission")
    fun disconnect() {
        userDisconnected = true
        manualScanPending = false
        resumeManualScan = false
        releaseConnection()
    }

    @SuppressLint("MissingPermission")
    private fun releaseConnection() {
        reconnectJob?.cancel()
        heartbeatJob?.cancel()
        tareJob?.cancel()
        stopScan()
        // The library may have forgotten the device already — that happens after the adapter is
        // turned off. It then throws an exception when asked to disconnect.
        val device = peripheral
        peripheral = null
        _state.update { ScaleState() }
        if (device != null) {
            val released = CompletableDeferred<Unit>()
            requestLinkChange({ central.cancelConnection(device) }) { released.complete(Unit) }
            releaseJob = connectionScope.launch {
                // Сканирование при ещё открытом GATT получает от Blessed «already connecting».
                // При выключении Bluetooth библиотека может не вызвать callback отмены.
                withTimeoutOrNull(RELEASE_TIMEOUT_MS) { released.await() }
                releaseJob = null
                if (manualScanPending && !userDisconnected) {
                    manualScanPending = false
                    scan(automatic = false)
                }
            }
        }
    }

    /**
     * Zeroing the scale.
     *
     * The command goes out without acknowledgement: whether the scale heard it or not, there
     * will be no answer. So we watch the readings. The weight has gone to zero — the tare went
     * through. The weight is unchanged — the command was not heard, send it again. The weight
     * has moved — something was put on the scale or taken off, and repeating is no longer
     * allowed: we would zero out something other than what the person wanted.
     */
    fun tare() {
        diagnostics?.event("\"Tare\" pressed")
        val current = peripheral ?: run {
            diagnostics?.event("the tare did not go out: the scale is not connected")
            return
        }
        val command = driver.tareCommand() ?: run {
            diagnostics?.event("the tare did not go out: ${driver.title} cannot zero itself")
            return
        }
        tareJob?.cancel()
        tareJob = scope.launch {
            val before = _state.value.weightGrams
            repeat(TARE_ATTEMPTS) { attempt ->
                if (!_state.value.isConnected) return@launch
                if (attempt > 0) diagnostics?.event("the tare did not work, sending again")
                sendCommand(current, command)
                delay(TARE_CHECK_MS)
                val now = _state.value.weightGrams
                if (abs(now) <= TARE_TOLERANCE_GRAMS) return@launch
                if (abs(now - before) > TARE_TOLERANCE_GRAMS) return@launch
            }
            diagnostics?.event("the tare never worked")
        }
    }

    /**
     * Starts recording the scale protocol.
     *
     * If the scale is connected, it lays out its services and subscribes to everything that can
     * notify: a model that will not work usually sends the data somewhere other than where the
     * driver waits for it. If there is no connection, it looks over the air: the name in the
     * advertisement shows whether the app recognises this scale at all.
     */
    @SuppressLint("MissingPermission")
    fun startDiagnostics(header: List<String>) {
        val log = ScaleDiagnostics(header)
        diagnostics = log
        _diagnosticsPackets.value = 0

        val device = peripheral
        if (_state.value.isConnected && device != null) {
            log.note("Driver: ${driver.title}")
            dumpServices(device, log)
            observeEverything(device, log)
        } else {
            log.note("The scale is not connected — looking at what is on the air")
            log.note("")
            scanForDiagnostics(log)
        }
    }

    /** Stops the recording and hands over the log. */
    @SuppressLint("MissingPermission")
    fun stopDiagnostics(): String? {
        val log = diagnostics ?: return null
        diagnostics = null
        if (diagnosticScan) {
            diagnosticScan = false
            runCatching { central.stopScan() }
        }
        return log.text()
    }

    private fun dumpServices(device: BluetoothPeripheral, log: ScaleDiagnostics) {
        log.note("")
        log.note("Services of the device:")
        device.services.forEach { service ->
            log.note("  ${service.uuid}")
            service.characteristics.forEach { characteristic ->
                log.note("    ${characteristic.uuid}  ${characteristic.propertyNames()}")
            }
        }
        log.note("")
        log.note("The driver waits for the weight in ${driver.weightCharacteristic}")
        log.note("")
        log.note("time    characteristic  bytes → parse")
    }

    /**
     * Subscribing to every notifying characteristic. Blessed does not allow unsubscribing, so
     * the extra subscriptions live until the connection breaks — they stop writing together with
     * the end of the log.
     */
    private fun observeEverything(device: BluetoothPeripheral, log: ScaleDiagnostics) {
        scope.launch {
            device.services.forEach { service ->
                service.characteristics.forEach { characteristic ->
                    if (!characteristic.notifies()) return@forEach
                    if (characteristic.uuid == driver.weightCharacteristic) return@forEach
                    runCatching {
                        device.observe(characteristic) { value ->
                            val current = diagnostics ?: return@observe
                            current.packet(characteristic.uuid.toString(), value, "not a weight")
                            _diagnosticsPackets.value = current.packetCount
                        }
                    }.onFailure {
                        log.event("could not subscribe to ${characteristic.uuid}: $it")
                    }
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun scanForDiagnostics(log: ScaleDiagnostics) {
        if (!hasPermissions()) {
            log.note("No Bluetooth permission — could not look over the air")
            return
        }
        stopScan()
        diagnosticScan = true
        val seen = mutableSetOf<String>()
        runCatching {
            central.scanForPeripherals(
                { found, result ->
                    // The address is only needed so as not to repeat a device in the log.
                    if (!seen.add(found.address)) return@scanForPeripherals
                    val advertised = found.advertisedName(result)
                    val name = advertised.ifBlank { "(no name)" }
                    val services = result.scanRecord?.serviceUuids
                        ?.joinToString(", ") { it.uuid.toString() }
                        ?: "not advertised"
                    val known = ScaleDrivers.forName(advertised)?.title ?: "not known to the app"
                    log.event("on the air: \"$name\", RSSI ${result.rssi}, services: $services → $known")
                },
                { failure -> log.event("the search failed: $failure") },
            )
        }.onFailure { log.event("the search did not start: $it") }
    }

    private fun connect(target: BluetoothPeripheral) {
        requestLinkChange({ central.connectPeripheral(target) }) { result ->
            result.onFailure {
                Log.d(TAG, "Could not connect: $it")
                if (peripheral === target && _state.value.status == ConnectionStatus.CONNECTING) {
                    peripheral = null
                    _state.update { state -> state.copy(status = ConnectionStatus.IDLE) }
                }
            }
        }
    }

    // У Blessed один callback на попытку соединения и её отмену. После отмены первая
    // операция может не вернуться: не оставляем её дочерней задачей репозитория.
    private fun requestLinkChange(request: suspend () -> Unit, done: (Result<Unit>) -> Unit) {
        request.startCoroutine(Continuation(Dispatchers.Main.immediate, done))
    }

    private fun observeConnectionStateOnce() {
        if (connectionObserverStarted) return
        connectionObserverStarted = true
        central.observeConnectionState { device, state ->
            connectionScope.launch {
                if (peripheral !== device || userDisconnected) return@launch
                Log.d(TAG, "Scale ${device.name}: $state")
                when (state) {
                    ConnectionState.CONNECTING, ConnectionState.DISCONNECTING -> Unit

                    ConnectionState.CONNECTED -> {
                        val connectionId = ++connectionSequence
                        linkAttemptStartedAt = SystemClock.elapsedRealtime()
                        _state.update {
                            it.copy(status = ConnectionStatus.CONNECTED,
                                hasFreshWeight = false, connectionId = connectionId)
                        }
                        startObserving(device, connectionId)
                    }

                    ConnectionState.DISCONNECTED -> {
                        val reconnect = _state.value.status != ConnectionStatus.CONNECTING
                        heartbeatJob?.cancel()
                        _state.update {
                            it.copy(
                                status = if (reconnect) ConnectionStatus.RECONNECTING else ConnectionStatus.IDLE,
                                // Keep the last weight, but clear live flow and battery readings.
                                flowRate = null,
                                batteryPercent = null,
                                hasFreshWeight = false,
                            )
                        }
                        if (reconnect) scheduleReconnect(device) else peripheral = null
                    }
                }
            }
        }
    }

    /**
     * Brings the link back: several tries with a pause between them, not a single shot. One
     * try missed a scale switched off and on again, and when the library had not yet taken
     * the disconnect in, the status hung on "reconnecting" with nobody working on it.
     *
     * A loop already running is left alone: every failed attempt echoes back through the
     * connection observer, and restarting the loop from there would make it endless.
     */
    private fun scheduleReconnect(device: BluetoothPeripheral) {
        if (reconnectJob?.isActive == true) return
        reconnectJob = connectionScope.launch {
            repeat(RECONNECT_ATTEMPTS) {
                delay(RECONNECT_DELAY_MS)
                if (userDisconnected || _state.value.isConnected) return@launch
                // A device the library knows nothing about it refuses to hand over — with an
                // exception rather than with a null.
                val known = runCatching { central.getPeripheral(device.address) }.getOrNull()
                if (known?.getState() == ConnectionState.DISCONNECTED) {
                    peripheral = known
                    connect(known)
                }
            }
            delay(RECONNECT_DELAY_MS)
            // The scale stayed silent through every try: it is off, stop pretending otherwise.
            if (_state.value.status == ConnectionStatus.RECONNECTING) {
                releaseConnection()
            }
        }
    }

    private fun startObserving(device: BluetoothPeripheral, connectionId: Long) {
        val active = refineDriver(device)
        active.reset()
        connectionScope.launch {
            try {
                val weight = device.getCharacteristic(active.service, active.weightCharacteristic)
                val battery = active.batteryService?.let { service ->
                    active.batteryCharacteristic?.let { device.getCharacteristic(service, it) }
                }

                if (weight != null) {
                    device.observe(weight) { value ->
                        if (!isCurrentConnection(connectionId)) return@observe
                        val reading = active.parseWeight(value) ?: run {
                            // On some scales the battery arrives in a frame of its own into the
                            // same characteristic as the weight.
                            val percent = active.parseBattery(value)
                            if (percent != null) {
                                _state.update { it.copy(batteryPercent = percent) }
                            }
                            logPacket(value, null, percent)
                            return@observe
                        }
                        logPacket(value, reading)
                        // The scale may show ounces: recipes and guidance are in grams, so we
                        // put it back if the model can do that. Packets come ten a second, while
                        // the unit does not switch instantly — otherwise the scale would manage
                        // a full round of "grams to ounces to grams".
                        if (keepGrams && reading.unitOnScale != null &&
                            reading.unitOnScale != WeightUnit.GRAM &&
                            SystemClock.elapsedRealtime() - lastUnitCommandAt > UNIT_COMMAND_PAUSE_MS
                        ) {
                            lastUnitCommandAt = SystemClock.elapsedRealtime()
                            active.unitCommand(WeightUnit.GRAM)?.let { command ->
                                scope.launch { sendCommand(device, command) }
                            }
                        }
                        _state.update { state ->
                            if (!state.isConnected || state.connectionId != connectionId) state else state.copy(
                                weightGrams = reading.grams,
                                hasFreshWeight = true,
                                flowRate = reading.flowRate,
                                batteryPercent = reading.batteryPercent ?: state.batteryPercent,
                            )
                        }
                    }
                }

                // Not everything has a separate battery service: on the rest it arrives in the
                // same packet as the weight.
                if (battery != null) {
                    device.observe(battery) { value ->
                        _state.update { state ->
                            if (state.connectionId != connectionId || !state.isConnected) state
                            else state.copy(batteryPercent = value.asUInt8()?.toInt())
                        }
                    }
                }

                // The connection could have come up after the recording started: the services
                // and the other subscriptions then fall to the log here.
                diagnostics?.let { log ->
                    log.event("connected: ${device.name}, driver ${active.title}")
                    dumpServices(device, log)
                    observeEverything(device, log)
                }

                val startup = buildList {
                    // A scale whose unit only cycles round must not be touched blindly: grams
                    // would turn into ounces.
                    if (keepGrams && !active.unitCommandIsToggle) {
                        active.unitCommand(WeightUnit.GRAM)?.let(::add)
                    }
                    addAll(active.onConnectCommands())
                }
                // On some scales the introduction goes in steps, and it cannot be hurried: they
                // drop commands sent one after another.
                startup.forEachIndexed { index, command ->
                    if (index > 0) delay(COMMAND_GAP_MS)
                    if (!isCurrentConnection(connectionId)) return@launch
                    sendCommand(device, command)
                }
                if (isCurrentConnection(connectionId)) startHeartbeat(device, active)
            } catch (e: Exception) {
                Log.d(TAG, "Could not subscribe to the characteristics: $e")
            }
        }
    }

    private fun isCurrentConnection(id: Long): Boolean =
        _state.value.let { it.isConnected && it.connectionId == id }

    /**
     * Refines the driver by the services of the device. The name shows the model but not the
     * generation: Acaia has one name and two services, and they can only be told apart after
     * connecting.
     */
    @SuppressLint("MissingPermission")
    private fun refineDriver(device: BluetoothPeripheral): ScaleDriver {
        val current = driver
        if (device.getCharacteristic(current.service, current.weightCharacteristic) != null) {
            return current
        }
        val name = _state.value.deviceName ?: device.name
        val better = ScaleDrivers.all.firstOrNull { candidate ->
            candidate !== current &&
                candidate.matches(name) &&
                device.getCharacteristic(candidate.service, candidate.weightCharacteristic) != null
        } ?: return current

        Log.d(TAG, "Driver refined by the services: ${current.title} → ${better.title}")
        diagnostics?.event("driver refined by the services: ${better.title}")
        driver = better
        return better
    }

    /**
     * Reminders to the scale that we are still here. Without them Acaia stops sending the
     * weight after a few seconds, and Decent falls asleep.
     */
    private fun startHeartbeat(device: BluetoothPeripheral, active: ScaleDriver) {
        heartbeatJob?.cancel()
        val interval = active.heartbeatIntervalMs
        if (interval <= 0L || active.heartbeatCommands().isEmpty()) return
        heartbeatJob = scope.launch {
            while (_state.value.isConnected) {
                delay(interval)
                if (!_state.value.isConnected) break
                // The scale may have missed the introduction — then there is no weight at all.
                // We repeat it until the first packet shows up.
                if (!_state.value.hasFreshWeight) {
                    active.onConnectCommands().forEach {
                        sendCommand(device, it, silent = true)
                        delay(COMMAND_GAP_MS)
                    }
                }
                active.heartbeatCommands().forEach { sendCommand(device, it, silent = true) }
            }
        }
    }

    /**
     * Protocol diagnostics: once a second it prints the raw packet and how it was parsed.
     * Needed when checking against a live scale, not built into a release.
     */
    private fun logPacket(value: ByteArray, reading: WeightReading?, battery: Int? = null) {
        // The scale sends the battery in a frame of its own into the same characteristic. It is
        // parsed differently from a weight, but it is parsed: "failed" here would be a lie.
        val parsed = when {
            reading != null -> "%.1f g, unit %s".format(reading.grams, reading.unitOnScale)
            battery != null -> "battery $battery %"
            else -> "could not parse"
        }
        diagnostics?.let { log ->
            log.packet(driver.weightCharacteristic.toString(), value, parsed)
            _diagnosticsPackets.value = log.packetCount
        }
        if (!BuildConfig.DEBUG) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastPacketLogAt < PACKET_LOG_INTERVAL_MS) return
        lastPacketLogAt = now
        val hex = value.joinToString(" ") { "%02x".format(it) }
        Log.d(TAG, "Weight packet [$hex] → $parsed")
    }

    private suspend fun sendCommand(
        device: BluetoothPeripheral,
        command: ByteArray,
        silent: Boolean = false,
    ) {
        val target = driver.commandCharacteristic ?: run {
            diagnostics?.event("the command was not sent: the driver has no command characteristic")
            return
        }
        val characteristic = device.getCharacteristic(driver.service, target) ?: run {
            diagnostics?.event("the command was not sent: the device has no $target characteristic")
            return
        }
        // Some scales take commands only without acknowledgement — on Timemore the command
        // characteristic cannot do it any other way.
        val write = when {
            driver.writeWithoutResponse &&
                characteristic.supports(PROPERTY_WRITE_NO_RESPONSE) -> WriteType.WITHOUT_RESPONSE

            characteristic.supports(BluetoothGattCharacteristic.PROPERTY_WRITE) ->
                WriteType.WITH_RESPONSE

            else -> WriteType.WITHOUT_RESPONSE
        }
        // We write to the log before sending rather than after: a command stuck in the queue
        // would otherwise leave no trace at all.
        if (!silent) diagnostics?.command(target.toString(), command, write.toString())
        try {
            withTimeout(COMMAND_TIMEOUT_MS) {
                repeat(driver.commandRepeats.coerceAtLeast(1)) { attempt ->
                    if (attempt > 0) delay(COMMAND_GAP_MS)
                    device.writeCharacteristic(characteristic, command, write)
                }
            }
        } catch (e: TimeoutCancellationException) {
            Log.d(TAG, "The command got stuck in the queue, bringing the connection up again")
            diagnostics?.event("the command got stuck in the queue, bringing the connection up again")
            recoverStuckLink(device)
        } catch (e: Exception) {
            Log.d(TAG, "The command was not delivered: $e")
            diagnostics?.event("the command did not go out: $e")
        }
    }

    /**
     * The command queue has stalled.
     *
     * The connection library runs commands one at a time and takes the next one only after the
     * system answers for the previous. The answer sometimes never comes — the queue stalls
     * forever, and from that moment not a single command goes out, the tare included. The
     * library only clears the queue together with the connection, so the connection is what we
     * break: [scheduleReconnect] brings it back.
     */
    @SuppressLint("MissingPermission")
    private suspend fun recoverStuckLink(device: BluetoothPeripheral) {
        runCatching { central.cancelConnection(device) }
    }

    private fun BluetoothGattCharacteristic.notifies(): Boolean =
        properties and NOTIFYING_PROPERTIES != 0

    private fun BluetoothGattCharacteristic.supports(property: Int): Boolean =
        properties and property != 0

    /**
     * The name from the advertisement. A device can have none until it has been connected to,
     * while the advertisement itself has one.
     */
    @SuppressLint("MissingPermission")
    private fun BluetoothPeripheral.advertisedName(result: ScanResult): String =
        result.scanRecord?.deviceName?.takeIf { it.isNotBlank() } ?: name

    private fun BluetoothGattCharacteristic.propertyNames(): String = buildList {
        if (properties and BluetoothGattCharacteristic.PROPERTY_READ != 0) add("read")
        if (properties and BluetoothGattCharacteristic.PROPERTY_WRITE != 0) add("write")
        if (properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0) {
            add("write-nr")
        }
        if (properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0) add("notify")
        if (properties and BluetoothGattCharacteristic.PROPERTY_INDICATE != 0) add("indicate")
    }.joinToString(", ").ifEmpty { "—" }

    companion object {
        private const val TAG = "ScaleRepository"
        private const val RECONNECT_DELAY_MS = 10_000L
        private const val RELEASE_TIMEOUT_MS = 8_000L

        /** How many times the link is brought up again before the scale counts as switched off. */
        private const val RECONNECT_ATTEMPTS = 6

        /** A scale on the table shows up in seconds; a minute of silence means there is none. */
        private const val SCAN_TIMEOUT_MS = 60_000L
        /** За 12 секунд принимаем рекламу; следующий цикл открывает новую регистрацию сканирования. */
        private const val AUTO_SCAN_WINDOW_MS = 12_000L

        /** Check for an idle radio between attempts, including after a platform scan failure. */
        private const val AUTO_DISCOVERY_INTERVAL_MS = 8_000L
        private const val PACKET_LOG_INTERVAL_MS = 1_000L

        /** The pause between commands: sent back to back, the scale loses them. */
        private const val COMMAND_GAP_MS = 200L

        /**
         * How long we wait for a send. An ordinary command goes out in milliseconds, so this
         * span means a stalled queue rather than a slow connection.
         */
        private const val COMMAND_TIMEOUT_MS = 5_000L

        /** How many times to repeat the tare if the scale did not hear it. */
        private const val TARE_ATTEMPTS = 3

        /** How long to wait before looking at whether the tare worked. */
        private const val TARE_CHECK_MS = 600L

        /** The zero on a scale is not perfect, and the readings shiver too. */
        private const val TARE_TOLERANCE_GRAMS = 0.5f

        /** How often the scale may be asked to come back to grams. */
        private const val UNIT_COMMAND_PAUSE_MS = 3_000L

        private const val PROPERTY_WRITE_NO_RESPONSE =
            BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE

        private const val NOTIFYING_PROPERTIES =
            BluetoothGattCharacteristic.PROPERTY_NOTIFY or
                BluetoothGattCharacteristic.PROPERTY_INDICATE

        /** The permissions without which a BLE search is impossible. */
        fun requiredPermissions(): Array<String> =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                arrayOf(
                    Manifest.permission.BLUETOOTH_SCAN,
                    Manifest.permission.BLUETOOTH_CONNECT,
                )
            } else {
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
            }
    }
}
