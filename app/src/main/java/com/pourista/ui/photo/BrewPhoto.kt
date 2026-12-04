package com.pourista.ui.photo

import android.Manifest
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.pourista.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class BrewPhotoPreview(val bitmap: Bitmap?, val loading: Boolean)

/** Загружаем превью независимо от прокрутки карточки. */
@Composable
internal fun rememberBrewPhotoPreview(photoRef: String?): BrewPhotoPreview {
    val context = LocalContext.current.applicationContext
    var preview by remember(photoRef) { mutableStateOf(BrewPhotoPreview(null, photoRef != null)) }
    LaunchedEffect(photoRef) {
        val photo = photoRef?.let { ref ->
            withContext(Dispatchers.IO) { BrewPhotoStorage.load(context, ref, maxSide = 1000) }
        }
        preview = BrewPhotoPreview(photo, loading = false)
    }
    return preview
}

/** Фото к конкретной записи. URI из камеры переживает поворот экрана и пересоздание Activity. */
@Composable
internal fun BrewPhoto(
    preview: BrewPhotoPreview,
    onPhotoChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    takeOnOpen: Boolean = false,
) {
    val context = LocalContext.current
    val reportError = {
        Toast.makeText(context, R.string.brew_photo_error, Toast.LENGTH_SHORT).show()
    }
    val latestOnPhotoChange by rememberUpdatedState(onPhotoChange)
    var openHandled by rememberSaveable { mutableStateOf(false) }
    var showFormatDialog by rememberSaveable { mutableStateOf(false) }
    var showPermissionHelp by rememberSaveable { mutableStateOf(false) }
    var shape by rememberSaveable { mutableStateOf(BrewPhotoShape.SQUARE) }
    var capture by rememberSaveable { mutableStateOf<String?>(null) }
    var completedCapture by rememberSaveable { mutableStateOf<String?>(null) }

    fun finishCapture(success: Boolean) {
        capture?.let { name ->
            if (success) completedCapture = name else BrewPhotoStorage.discardCapture(context, name)
        }
        capture = null
    }

    val launcher = rememberLauncherForActivityResult(remember { BrewCameraContract() }, ::finishCapture)

    fun choosePhotoFormat() {
        if (showFormatDialog || capture != null || completedCapture != null) return
        shape = BrewPhotoShape.SQUARE
        showFormatDialog = true
    }

    fun startCapture() {
        try {
            val name = BrewPhotoStorage.createCapture(context)
            capture = name
            if (shape == BrewPhotoShape.ORIGINAL) {
                launcher.launch(BrewPhotoStorage.captureUri(context, name))
            }
        } catch (_: Exception) {
            capture?.let { BrewPhotoStorage.discardCapture(context, it) }
            capture = null
            reportError()
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (allowed) startCapture() else showPermissionHelp = true
    }

    fun openCamera() {
        if (!showFormatDialog) return
        showFormatDialog = false
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCapture()
        } else {
            permission.launch(Manifest.permission.CAMERA)
        }
    }

    LaunchedEffect(takeOnOpen) {
        if (takeOnOpen && !openHandled) {
            openHandled = true
            choosePhotoFormat()
        }
    }

    LaunchedEffect(completedCapture) {
        val name = completedCapture ?: return@LaunchedEffect
        val selectedShape = shape
        val photo = withContext(Dispatchers.IO) { BrewPhotoStorage.saveCapture(context, name, selectedShape) }
        BrewPhotoStorage.discardCapture(context, name)
        completedCapture = null
        if (photo != null) latestOnPhotoChange(photo) else reportError()
    }

    if (showFormatDialog) {
        AlertDialog(
            onDismissRequest = { showFormatDialog = false },
            title = { Text(stringResource(R.string.brew_photo_format)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
                    for (option in BrewPhotoShape.entries) {
                        val label = when (option) {
                            BrewPhotoShape.SQUARE -> R.string.brew_photo_square
                            BrewPhotoShape.ORIGINAL -> R.string.brew_photo_original
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = shape == option,
                                    role = Role.RadioButton,
                                    onClick = { shape = option },
                                )
                                .heightIn(min = 48.dp)
                                .padding(horizontal = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = shape == option, onClick = null)
                            Text(stringResource(label))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = ::openCamera) { Text(stringResource(R.string.brew_take_photo)) }
            },
            dismissButton = {
                TextButton(onClick = { showFormatDialog = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    if (showPermissionHelp) {
        AlertDialog(
            onDismissRequest = { showPermissionHelp = false },
            text = { Text(stringResource(R.string.brew_photo_camera_permission)) },
            confirmButton = {
                TextButton(onClick = {
                    showPermissionHelp = false
                    val appUri = "package:${context.packageName}".toUri()
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, appUri))
                }) { Text(stringResource(R.string.tab_settings)) }
            },
            dismissButton = {
                TextButton(onClick = { showPermissionHelp = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    if (shape == BrewPhotoShape.SQUARE) {
        capture?.let { name ->
            SquareBrewCamera(
                output = checkNotNull(BrewPhotoStorage.cameraFile(context, name)),
                onCaptured = { finishCapture(true) },
                onCancel = { finishCapture(false) },
                onError = {
                    finishCapture(false)
                    reportError()
                },
            )
        }
    }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        preview.bitmap?.let { image ->
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = stringResource(R.string.brew_photo_label),
                modifier = Modifier.align(Alignment.CenterHorizontally)
                    .heightIn(max = 220.dp)
                    .aspectRatio(image.width.toFloat() / image.height)
                    .clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow),
                contentScale = ContentScale.Fit,
            )
        }
        OutlinedButton(
            onClick = ::choosePhotoFormat,
            enabled = !preview.loading && !showFormatDialog && capture == null && completedCapture == null,
        ) {
            Icon(Icons.Rounded.PhotoCamera, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(if (preview.bitmap == null) R.string.brew_take_photo else R.string.brew_replace_photo))
        }
    }
}

private class BrewCameraContract : ActivityResultContracts.TakePicture() {
    override fun createIntent(context: Context, input: Uri): Intent =
        super.createIntent(context, input).apply {
            clipData = ClipData.newRawUri("brew photo", input)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
}
