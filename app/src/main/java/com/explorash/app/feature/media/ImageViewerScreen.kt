package com.explorash.app.feature.media

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.explorash.app.core.fs.FileRepository
import java.io.File
import kotlin.math.max

@Composable
fun ImageViewerScreen(file: File, repository: FileRepository, onBack: () -> Unit) {
    val context = LocalContext.current
    var scale by remember(file.absolutePath) { mutableFloatStateOf(1f) }
    var offset by remember(file.absolutePath) { mutableStateOf(Offset.Zero) }
    var imageSource by remember(file.absolutePath) { mutableStateOf<File?>(null) }
    var loadError by remember(file.absolutePath) { mutableStateOf<String?>(null) }
    LaunchedEffect(file.absolutePath) {
        try {
            imageSource = if (file.isFile && file.canRead()) file else {
                val safeName = file.name.replace(Regex("[^A-Za-z0-9._-]"), "_")
                repository.materializeForPlayback(file, File(context.cacheDir, "image-cache/${file.name.hashCode()}-$safeName"))
            }
        } catch (error: Exception) { loadError = error.message ?: "Unable to load image" }
    }
    BackHandler(onBack = onBack)

    Box(Modifier.fillMaxSize().clipToBounds()) {
        when {
            imageSource != null -> AsyncImage(
                model = imageSource,
                contentDescription = file.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
                    .pointerInput(file.absolutePath) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val nextScale = (scale * zoom).coerceIn(1f, 8f)
                            scale = nextScale
                            offset = if (nextScale <= 1f) Offset.Zero else offset + pan
                        }
                    }
                    .pointerInput(file.absolutePath) {
                        detectTapGestures(onDoubleTap = {
                            if (scale > 1f) { scale = 1f; offset = Offset.Zero } else scale = 2.5f
                        })
                    }
                    .graphicsZoom(scale, offset),
            )
            loadError != null -> Text(loadError.orEmpty(), modifier = Modifier.align(Alignment.Center), color = MaterialTheme.colorScheme.error)
            else -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
        }
        IconButton(onClick = onBack, modifier = Modifier.align(Alignment.TopStart).padding(8.dp)) {
            Text("‹", style = MaterialTheme.typography.headlineMedium)
        }
        Text(file.name, modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp), color = MaterialTheme.colorScheme.onSurface)
    }
}

private fun Modifier.graphicsZoom(scale: Float, offset: Offset): Modifier = graphicsLayer {
    scaleX = scale
    scaleY = scale
    translationX = offset.x * max(1f, scale)
    translationY = offset.y * max(1f, scale)
}
