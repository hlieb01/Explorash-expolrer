package com.explorash.app.feature.media

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.explorash.app.R
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.explorash.app.core.fs.FileRepository
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.delay
import java.io.File
import java.util.concurrent.ExecutionException

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioPlayerScreen(file: File, repository: FileRepository, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var controller by remember { mutableStateOf<MediaController?>(null) }
    var connectionError by remember { mutableStateOf<String?>(null) }
    var playing by remember { mutableStateOf(false) }
    var duration by remember { mutableLongStateOf(0L) }
    var position by remember { mutableLongStateOf(0L) }
    var userSeeking by remember { mutableStateOf(false) }
    var playableFile by remember(file.absolutePath) { mutableStateOf<File?>(null) }

    LaunchedEffect(file.absolutePath) {
        try {
            val safeName = file.name.replace(Regex("[^A-Za-z0-9._-]"), "_")
            playableFile = repository.materializeForPlayback(file, File(context.cacheDir, "audio-cache/${file.name.hashCode()}-$safeName"))
        } catch (e: Exception) { connectionError = e.message ?: context.getString(R.string.m3d_audio_prepare_error) }
    }

    BackHandler(onBack = onBack)
    DisposableEffect(context, playableFile) {
        val localFile = playableFile ?: return@DisposableEffect onDispose { }
        val token = SessionToken(context, android.content.ComponentName(context, ExplorashMediaSessionService::class.java))
        val future: ListenableFuture<MediaController> = MediaController.Builder(context, token).buildAsync()
        var isActive = true
        future.addListener({
            try {
                val connected = future.get()
                if (isActive) {
                    controller = connected
                    connected.setMediaItem(MediaItem.fromUri(android.net.Uri.fromFile(localFile)))
                    connected.prepare()
                    connected.play()
                    connectionError = null
                }
            } catch (e: ExecutionException) {
                connectionError = e.cause?.message ?: context.getString(R.string.m3d_audio_connect_error)
            } catch (e: Exception) {
                connectionError = e.message ?: context.getString(R.string.m3d_audio_connect_error)
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            isActive = false
            MediaController.releaseFuture(future)
            controller = null
        }
    }

    DisposableEffect(controller) {
        val current = controller
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onPlaybackStateChanged(playbackState: Int) {
                duration = current?.duration?.takeIf { it > 0L } ?: 0L
            }
        }
        current?.addListener(listener)
        onDispose { current?.removeListener(listener) }
    }

    LaunchedEffect(controller) {
        while (true) {
            controller?.let {
                playing = it.isPlaying
                if (!userSeeking) position = it.currentPosition.coerceAtLeast(0L)
                duration = it.duration.takeIf { value -> value > 0L } ?: 0L
            }
            delay(500)
        }
    }

    Scaffold(modifier = modifier, containerColor = MaterialTheme.colorScheme.background, topBar = {
        TopAppBar(title = { Text(file.name, maxLines = 1) }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = stringResource(R.string.m3d_back)) } }, colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background))
    }) { innerPadding ->
    Column(Modifier.fillMaxSize().padding(innerPadding).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (playableFile == null && connectionError == null) CircularProgressIndicator()
        connectionError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Slider(
            value = position.toFloat().coerceIn(0f, duration.toFloat().coerceAtLeast(1f)),
            onValueChange = { position = it.toLong(); userSeeking = true },
            onValueChangeFinished = { controller?.seekTo(position); userSeeking = false },
            valueRange = 0f..duration.toFloat().coerceAtLeast(1f),
            enabled = controller != null,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatPlaybackTime(position)); Text(formatPlaybackTime(duration))
        }
        Button(enabled = controller != null, onClick = {
            controller?.let { if (it.isPlaying) it.pause() else it.play() }
        }) { Text(if (playing) stringResource(R.string.m3d_pause) else stringResource(R.string.m3d_play)) }
    }
    }
}

private fun formatPlaybackTime(milliseconds: Long): String {
    val seconds = (milliseconds.coerceAtLeast(0L) / 1000L)
    return "%d:%02d".format(seconds / 60L, seconds % 60L)
}
