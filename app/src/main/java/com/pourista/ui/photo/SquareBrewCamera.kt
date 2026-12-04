package com.pourista.ui.photo

import android.view.ViewOutlineProvider
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.pourista.R
import java.io.File

@Composable
internal fun SquareBrewCamera(output: File, onCaptured: () -> Unit, onCancel: () -> Unit, onError: () -> Unit) {
    val captured by rememberUpdatedState(onCaptured)
    val failed by rememberUpdatedState(onError)
    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val context = LocalContext.current
        val owner = LocalLifecycleOwner.current
        val executor = remember(context) { ContextCompat.getMainExecutor(context) }
        val camera = remember(context) {
            LifecycleCameraController(context).apply { setEnabledUseCases(CameraController.IMAGE_CAPTURE) }
        }
        val preview = remember(context) {
            PreviewView(context).apply {
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                scaleType = PreviewView.ScaleType.FILL_CENTER
                // CameraX scales a TextureView past the short edge to fill the square.
                outlineProvider = ViewOutlineProvider.BOUNDS
                clipToOutline = true
            }
        }
        var streaming by remember { mutableStateOf(false) }
        var takingPhoto by remember { mutableStateOf(false) }
        var active by remember { mutableStateOf(false) }

        DisposableEffect(camera, owner) {
            active = true
            val streamObserver = Observer<PreviewView.StreamState> { streaming = it == PreviewView.StreamState.STREAMING }
            val cameraObserver = Observer<CameraState> {
                if (active && it.error?.type == CameraState.ErrorType.CRITICAL) failed()
            }
            preview.previewStreamState.observe(owner, streamObserver)
            val ready = camera.initializationFuture
            ready.addListener({
                if (active) {
                    try {
                        ready.get()
                        if (!camera.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) {
                            camera.cameraSelector = CameraSelector.Builder().build()
                        }
                        // The controller uses these exact preview bounds as the still capture's viewport.
                        preview.controller = camera
                        camera.bindToLifecycle(owner)
                        camera.cameraInfo?.cameraState?.observe(owner, cameraObserver)
                    } catch (_: Exception) {
                        failed()
                    }
                }
            }, executor)
            onDispose {
                active = false
                preview.previewStreamState.removeObserver(streamObserver)
                camera.cameraInfo?.cameraState?.removeObserver(cameraObserver)
                preview.controller = null
                camera.unbind()
            }
        }

        Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                val squareLabel = stringResource(R.string.brew_photo_square)
                AndroidView(
                    factory = { preview },
                    modifier = Modifier.aspectRatio(1f).clipToBounds().semantics { contentDescription = squareLabel },
                )
            }
            Row(
                Modifier.align(Alignment.CenterHorizontally).padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel), color = Color.White) }
                Button(
                    enabled = streaming && !takingPhoto,
                    onClick = {
                        takingPhoto = true
                        val options = ImageCapture.OutputFileOptions.Builder(output).build()
                        camera.takePicture(options, executor, object : ImageCapture.OnImageSavedCallback {
                            override fun onImageSaved(result: ImageCapture.OutputFileResults) {
                                if (active) captured()
                            }
                            override fun onError(exception: ImageCaptureException) {
                                if (active) failed()
                            }
                        })
                    },
                ) { Text(stringResource(R.string.brew_take_photo)) }
            }
        }
    }
}
