package com.explorash.app.feature.media

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.explorash.app.R
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.explorash.app.core.fs.FileRepository
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoPlayerScreen(file: File, repository: FileRepository, active: Boolean, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var playableFile by remember(file.absolutePath) { mutableStateOf<File?>(null) }
    var loadError by remember(file.absolutePath) { mutableStateOf<String?>(null) }
    var player by remember(file.absolutePath) { mutableStateOf<ExoPlayer?>(null) }
    var playerView by remember(file.absolutePath) { mutableStateOf<PlayerView?>(null) }

    LaunchedEffect(file.absolutePath, repository) {
        playableFile = null
        loadError = null
        try {
            val safeName = file.name.replace(Regex("[^A-Za-z0-9._-]"), "_")
            playableFile = repository.materializeForPlayback(
                file,
                File(context.cacheDir, "video-cache/${file.name.hashCode()}-$safeName"),
            )
        } catch (error: Exception) {
            loadError = error.message ?: context.getString(R.string.m3d_video_prepare_error)
        }
    }

    BackHandler(onBack = onBack)

    DisposableEffect(playableFile) {
        val localFile = playableFile
        if (localFile == null) {
            player = null
            onDispose { }
        } else {
            val exoPlayer = ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(Uri.fromFile(localFile)))
                prepare()
                playWhenReady = active
            }
            player = exoPlayer
            onDispose {
                playerView?.player = null
                playerView = null
                exoPlayer.release()
                if (player === exoPlayer) player = null
            }
        }
    }

    LaunchedEffect(player, active) {
        if (active) player?.play() else player?.pause()
    }

    Scaffold(modifier = modifier, containerColor = MaterialTheme.colorScheme.background, topBar = {
        TopAppBar(title = { Text(file.name, maxLines = 1) }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = stringResource(R.string.m3d_back)) } }, colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background))
    }) { innerPadding ->
    Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
        when {
            player != null -> AndroidView(
                modifier = Modifier.fillMaxSize().aspectRatio(16f / 9f),
                factory = { viewContext ->
                    PlayerView(viewContext).also { view ->
                        view.useController = true
                        view.player = player
                        playerView = view
                    }
                },
                update = { view ->
                    view.player = player
                    playerView = view
                },
                onRelease = { view ->
                    view.player = null
                    if (playerView === view) playerView = null
                },
            )
            loadError != null -> Text(
                text = loadError.orEmpty(),
                color = MaterialTheme.colorScheme.error,
            )
            else -> CircularProgressIndicator()
        }
    }
    }
}
