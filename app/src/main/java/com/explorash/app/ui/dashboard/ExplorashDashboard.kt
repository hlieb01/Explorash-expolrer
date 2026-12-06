package com.explorash.app.ui.dashboard

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.explorash.app.R
import com.explorash.app.core.fs.StorageUsage
import kotlin.math.roundToInt

private val ExplorashBlue = Color(0xFF087FC4)
private val ExplorashSky = Color(0xFF42C8E8)

@Composable
fun StorageRing(
    usedBytes: Long,
    totalBytes: Long,
    modifier: Modifier = Modifier,
) {
    val ratio = if (totalBytes > 0L) (usedBytes.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f
    Box(modifier.size(158.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 10.dp.toPx()
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(Color.White.copy(alpha = .23f), -90f, 360f, false,
                Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            drawArc(Color.White, -90f, 360f * ratio, false,
                Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.m3c_storage_percent_format, (ratio * 100).roundToInt()), color = Color.White,
                style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.m3c_storage_used_label), color = Color.White.copy(alpha = .86f),
                style = MaterialTheme.typography.labelMedium)
            Text(stringResource(R.string.m3c_storage_capacity_format, decimalGb(usedBytes), decimalGb(totalBytes)), color = Color.White,
                style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExplorashDashboard(
    storageUsage: StorageUsage?,
    onOpenMainStorage: () -> Unit,
    onOpenDownloads: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { TopAppBar(title = { Text(stringResource(R.string.m3c_dashboard_title)) }) },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
        item {
            Box(
                modifier = Modifier.fillMaxWidth().height(296.dp)
                    .background(Brush.verticalGradient(listOf(ExplorashBlue, ExplorashSky))),
            ) {
                Column(Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 20.dp)) {
                    Text("Explorash", color = Color.White,
                        style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.m3c_dashboard_subtitle), color = Color.White.copy(alpha = .9f),
                        style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(18.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        if (storageUsage == null) {
                            Text(stringResource(R.string.m3c_storage_loading), color = Color.White)
                        } else {
                            StorageRing(storageUsage.usedBytes, storageUsage.totalBytes)
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(stringResource(R.string.m3c_storage_free), color = Color.White.copy(alpha = .86f),
                                    style = MaterialTheme.typography.labelMedium)
                                Text(stringResource(R.string.m3c_storage_available_format, decimalGb(storageUsage.availableBytes)), color = Color.White,
                                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
        item {
            Text(stringResource(R.string.m3c_quick_access), modifier = Modifier.padding(horizontal = 18.dp),
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StorageShortcut(
                    title = stringResource(R.string.m3c_main_storage),
                    subtitle = "/storage/emulated/0/",
                    iconLabel = stringResource(R.string.m3c_internal_storage),
                    icon = { Icon(Icons.Filled.Storage, contentDescription = null, tint = ExplorashBlue) },
                    modifier = Modifier.weight(1f),
                    onClick = onOpenMainStorage,
                )
                StorageShortcut(
                    title = stringResource(R.string.m3c_downloads),
                    subtitle = stringResource(R.string.m3c_device_downloads),
                    iconLabel = stringResource(R.string.m3c_downloads),
                    icon = { Icon(Icons.Filled.Download, contentDescription = null, tint = ExplorashBlue) },
                    modifier = Modifier.weight(1f),
                    onClick = onOpenDownloads,
                )
            }
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                    .clickable(onClick = onOpenMainStorage),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                shape = RoundedCornerShape(18.dp),
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Folder, contentDescription = null)
                    Column(Modifier.padding(start = 12.dp)) {
                        Text(stringResource(R.string.m3c_android_shared_storage), fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.m3c_real_files_description),
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
}

@Composable
private fun StorageShortcut(
    title: String,
    subtitle: String,
    iconLabel: String,
    icon: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Card(
        modifier = modifier.height(132.dp).clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                icon()
                Text(iconLabel, modifier = Modifier.padding(start = 8.dp),
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

private fun decimalGb(bytes: Long): Long = bytes.coerceAtLeast(0L) / 1_000_000_000L
