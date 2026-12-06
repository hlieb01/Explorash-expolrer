package com.explorash.app.feature.media

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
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
import androidx.compose.ui.res.stringResource
import com.explorash.app.R
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.explorash.app.core.fs.FileRepository
import java.io.File
import kotlin.math.max

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImageViewerScreen(file: File, repository: FileRepository, onBack: () -> Unit, modifier: Modifier = Modifier) {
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
        } catch (error: Exception) { loadError = error.message ?: context.getString(R.string.m3d_image_load_error) }
    }
    BackHandler(onBack = onBack)

    Scaffold(modifier = modifier, containerColor = MaterialTheme.colorScheme.background, topBar = {
        TopAppBar(title = { Text(file.name, maxLines = 1) }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = stringResource(R.string.m3d_back)) } }, colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background))
    }) { innerPadding ->
    Box(Modifier.fillMaxSize().padding(innerPadding).clipToBounds()) {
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
    }
    }
}

private fun Modifier.graphicsZoom(scale: Float, offset: Offset): Modifier = graphicsLayer {
    scaleX = scale
    scaleY = scale
    translationX = offset.x * max(1f, scale)
    translationY = offset.y * max(1f, scale)
}
