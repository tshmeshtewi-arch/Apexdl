package com.apexdl.app.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Gif
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.apexdl.app.R
import com.apexdl.app.data.DownloadItem
import com.apexdl.app.data.Downloads
import com.apexdl.app.data.MediaKind
import com.apexdl.app.data.Prefs
import com.apexdl.app.data.Status
import com.apexdl.app.ui.theme.ApexColors
import com.apexdl.app.util.FileActions
import com.apexdl.app.util.MediaUtil
import kotlinx.coroutines.launch

@Composable
fun DownloadsScreen(modifier: Modifier = Modifier) {
    val all by Downloads.items.collectAsStateWithLifecycle()
    val items = all.filter { it.vaultPath == null }

    if (items.isEmpty()) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(R.string.empty_downloads),
                color = ApexColors.TextLo,
                fontSize = 15.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(32.dp)
            )
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(items, key = { it.id }) { item ->
            DownloadRow(item)
        }
    }
}

private fun kindIcon(kind: MediaKind): ImageVector = when (kind) {
    MediaKind.VIDEO -> Icons.Rounded.Videocam
    MediaKind.AUDIO -> Icons.Rounded.MusicNote
    MediaKind.IMAGE -> Icons.Rounded.Image
    MediaKind.GIF -> Icons.Rounded.Gif
}

@Composable
private fun DownloadRow(item: DownloadItem) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    Panel {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .width(96.dp)
                        .aspectRatio(16f / 10f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(ApexColors.CardHigh),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        kindIcon(item.kind),
                        contentDescription = null,
                        tint = ApexColors.TextLo.copy(alpha = 0.5f),
                        modifier = Modifier.size(26.dp)
                    )
                    if (item.thumb != null) {
                        AsyncImage(
                            model = item.thumb,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = item.title,
                        color = ApexColors.TextHi,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val meta = listOf(
                        item.label,
                        if (item.status == Status.DONE) MediaUtil.fmtBytes(item.sizeBytes) else ""
                    ).filter { it.isNotBlank() }.joinToString(" · ")
                    if (meta.isNotEmpty()) {
                        Text(meta, color = ApexColors.Sky, fontSize = 12.sp)
                    }
                    StatusLine(item)
                }
            }

            if (item.status == Status.RUNNING) {
                if (item.progress > 0f) {
                    LinearProgressIndicator(
                        progress = { item.progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(50)),
                        color = ApexColors.Sky,
                        trackColor = ApexColors.CardHigh
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(50)),
                        color = ApexColors.Sky,
                        trackColor = ApexColors.CardHigh
                    )
                }
            } else if (item.status == Status.QUEUED) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(50)),
                    color = ApexColors.Blue,
                    trackColor = ApexColors.CardHigh
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                when (item.status) {
                    Status.DONE -> {
                        ActionButton(Icons.Rounded.OpenInNew, R.string.action_open) {
                            FileActions.open(context, item)
                        }
                        ActionButton(Icons.Rounded.Share, R.string.action_share) {
                            FileActions.share(context, item)
                        }
                        ActionButton(Icons.Rounded.Lock, R.string.action_vault) {
                            if (!Prefs.hasPin(context)) {
                                Toast.makeText(context, R.string.vault_need_pin, Toast.LENGTH_LONG).show()
                            } else {
                                scope.launch {
                                    val ok = Downloads.moveToVault(item.id)
                                    val msg = if (ok) R.string.vault_moved_toast else R.string.vault_failed_toast
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                        ActionButton(Icons.Rounded.Delete, R.string.action_delete) {
                            Downloads.remove(item.id, deleteFile = true)
                        }
                    }

                    Status.RUNNING, Status.QUEUED -> {
                        ActionButton(Icons.Rounded.Close, R.string.action_cancel) {
                            Downloads.cancel(item.id)
                        }
                    }

                    Status.FAILED, Status.CANCELED -> {
                        ActionButton(Icons.Rounded.Refresh, R.string.action_retry) {
                            Downloads.retry(item.id)
                        }
                        ActionButton(Icons.Rounded.Delete, R.string.action_delete) {
                            Downloads.remove(item.id, deleteFile = false)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusLine(item: DownloadItem) {
    val text: String
    val color = when (item.status) {
        Status.FAILED -> ApexColors.Danger
        Status.DONE -> ApexColors.Cyan
        else -> ApexColors.TextLo
    }
    text = when (item.status) {
        Status.QUEUED -> stringResource(R.string.status_queued)
        Status.RUNNING -> stringResource(R.string.status_running, (item.progress * 100f).toInt())
        Status.DONE -> stringResource(R.string.status_done)
        Status.CANCELED -> stringResource(R.string.status_canceled)
        Status.FAILED -> {
            val reason = item.error
            if (reason.isNullOrBlank()) stringResource(R.string.status_failed)
            else stringResource(R.string.status_failed) + ": " + reason
        }
    }
    Text(
        text = text,
        color = color,
        fontSize = 12.sp,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun ActionButton(icon: ImageVector, labelRes: Int, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            icon,
            contentDescription = stringResource(labelRes),
            tint = ApexColors.Sky,
            modifier = Modifier.size(22.dp)
        )
    }
}
