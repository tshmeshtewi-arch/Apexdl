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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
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

/** Private vault: protected by a PIN, files live in app storage and are invisible to the gallery. */
@Composable
fun VaultScreen(onClose: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var hasPin by remember { mutableStateOf(Prefs.hasPin(context)) }
    var unlocked by remember { mutableStateOf(false) }

    Column(modifier.fillMaxSize().background(ApexColors.Bg)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = ApexColors.TextHi)
            }
            Text(
                text = stringResource(R.string.vault_title),
                color = ApexColors.TextHi,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
        }

        when {
            !hasPin -> PinForm(creating = true) { pin ->
                Prefs.setPin(context, pin)
                hasPin = true
                unlocked = true
            }

            !unlocked -> PinForm(creating = false) { unlocked = true }

            else -> VaultList()
        }
    }
}

@Composable
private fun PinForm(creating: Boolean, onDone: (String) -> Unit) {
    val context = LocalContext.current
    var pin by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var errorRes by remember { mutableStateOf<Int?>(null) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = ApexColors.Sky,
        unfocusedBorderColor = ApexColors.Border,
        focusedTextColor = ApexColors.TextHi,
        unfocusedTextColor = ApexColors.TextHi,
        focusedLabelColor = ApexColors.Sky,
        unfocusedLabelColor = ApexColors.TextLo,
        cursorColor = ApexColors.Sky
    )

    fun submit() {
        if (creating) {
            when {
                pin.length < 4 -> errorRes = R.string.vault_short
                pin != again -> errorRes = R.string.vault_mismatch
                else -> onDone(pin)
            }
        } else {
            if (Prefs.checkPin(context, pin)) onDone(pin) else errorRes = R.string.vault_wrong
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(if (creating) R.string.vault_create_title else R.string.vault_enter_title),
            color = ApexColors.TextHi,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )
        if (creating) {
            Text(
                text = stringResource(R.string.vault_create_desc),
                color = ApexColors.TextLo,
                fontSize = 14.sp,
                textAlign = TextAlign.Center
            )
        }
        OutlinedTextField(
            value = pin,
            onValueChange = { v ->
                pin = v.filter { it.isDigit() }.take(8)
                errorRes = null
            },
            label = { Text(stringResource(R.string.vault_pin_hint)) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth()
        )
        if (creating) {
            OutlinedTextField(
                value = again,
                onValueChange = { v ->
                    again = v.filter { it.isDigit() }.take(8)
                    errorRes = null
                },
                label = { Text(stringResource(R.string.vault_confirm_hint)) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
        }
        errorRes?.let { Text(stringResource(it), color = ApexColors.Danger, fontSize = 13.sp) }
        GradientButton(
            text = stringResource(if (creating) R.string.vault_continue else R.string.vault_unlock),
            onClick = { submit() },
            enabled = pin.length >= 4,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun VaultList() {
    val all by Downloads.items.collectAsStateWithLifecycle()
    val items = all.filter { it.vaultPath != null && it.status == Status.DONE }

    if (items.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(R.string.vault_empty),
                color = ApexColors.TextLo,
                fontSize = 15.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(32.dp)
            )
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(items, key = { it.id }) { item -> VaultRow(item) }
    }
}

private fun iconFor(kind: MediaKind): ImageVector = when (kind) {
    MediaKind.AUDIO -> Icons.Rounded.MusicNote
    MediaKind.VIDEO -> Icons.Rounded.Videocam
    else -> Icons.Rounded.Image
}

@Composable
private fun VaultRow(item: DownloadItem) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    Panel {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .width(88.dp)
                        .aspectRatio(16f / 10f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(ApexColors.CardHigh),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        iconFor(item.kind),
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
                    val meta = listOf(item.label, MediaUtil.fmtBytes(item.sizeBytes))
                        .filter { it.isNotBlank() }.joinToString(" · ")
                    if (meta.isNotEmpty()) Text(meta, color = ApexColors.Sky, fontSize = 12.sp)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                VaultAction(Icons.Rounded.OpenInNew, R.string.action_open) { FileActions.open(context, item) }
                VaultAction(Icons.Rounded.Share, R.string.action_share) { FileActions.share(context, item) }
                VaultAction(Icons.Rounded.LockOpen, R.string.vault_restore) {
                    scope.launch {
                        val ok = Downloads.restoreFromVault(item.id)
                        val msg = if (ok) R.string.vault_restored_toast else R.string.vault_failed_toast
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                }
                VaultAction(Icons.Rounded.Delete, R.string.action_delete) {
                    Downloads.remove(item.id, deleteFile = true)
                }
            }
        }
    }
}

@Composable
private fun VaultAction(icon: ImageVector, labelRes: Int, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            icon,
            contentDescription = stringResource(labelRes),
            tint = ApexColors.Sky,
            modifier = Modifier.size(22.dp)
        )
    }
}
