package com.apexdl.app.ui

import android.app.Activity
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.apexdl.app.R
import com.apexdl.app.data.Prefs
import com.apexdl.app.engine.Engine
import com.apexdl.app.ui.theme.ApexColors
import com.apexdl.app.util.FileActions
import com.apexdl.app.util.MediaUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val LINK_INSTAGRAM = "https://www.instagram.com/abdo_eshtewi_1?lqvp=MTByOXNjeXc4dHM1NA=="
private const val LINK_TIKTOK = "https://www.tiktok.com/@7b9_m?_r=1&_t=ZS-9ByvOwFBhpe"
private const val LINK_DISCORD_SERVER = "https://discord.gg/xN44jZx84"
private const val LINK_DISCORD_DEV = "https://discord.gg/3kUEZP9R"
private const val LINK_WHATSAPP = "https://wa.me/218926974294"

@Composable
fun SettingsScreen(onOpenVault: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ytdlpVersion by Engine.version.collectAsStateWithLifecycle()

    var folder by remember { mutableStateOf(Prefs.folderUri(context)) }
    var showLanguage by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    val free = remember { MediaUtil.fmtBytes(MediaUtil.freeBytes(context)) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            Prefs.setFolderUri(context, uri.toString())
            folder = uri.toString()
        }
    }

    val folderName = folder?.let { MediaUtil.folderLabel(it) } ?: stringResource(R.string.set_folder_default)
    val folderSub = if (free.isNotEmpty()) {
        folderName + " · " + stringResource(R.string.set_folder_free, free)
    } else {
        folderName
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = stringResource(R.string.settings_title),
            color = ApexColors.TextHi,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(vertical = 6.dp)
        )

        Panel {
            SettingsRow(
                icon = Icons.Rounded.Folder,
                title = stringResource(R.string.set_folder),
                subtitle = folderSub,
                onClick = { picker.launch(null) }
            )
            if (folder != null) {
                TextButton(
                    onClick = {
                        Prefs.setFolderUri(context, null)
                        folder = null
                    },
                    modifier = Modifier.padding(start = 8.dp)
                ) {
                    Text(stringResource(R.string.set_folder_reset), color = ApexColors.Sky, fontSize = 13.sp)
                }
            }
        }

        Panel {
            SettingsRow(
                icon = Icons.Rounded.Lock,
                title = stringResource(R.string.set_vault),
                subtitle = stringResource(R.string.set_vault_desc),
                onClick = onOpenVault
            )
        }

        Panel {
            SettingsRow(
                icon = Icons.Rounded.Language,
                title = stringResource(R.string.set_language),
                subtitle = languageName(Prefs.language(context)),
                onClick = { showLanguage = true }
            )
        }

        Panel {
            SettingsRow(
                icon = Icons.Rounded.Share,
                title = stringResource(R.string.set_share),
                subtitle = stringResource(R.string.set_share_desc),
                onClick = {
                    scope.launch {
                        val uri = runCatching { withContext(Dispatchers.IO) { FileActions.prepareApk(context) } }
                            .getOrNull()
                        if (uri != null) {
                            FileActions.shareApk(context, uri)
                        } else {
                            Toast.makeText(context, R.string.cant_open, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            )
        }

        SectionTitle(stringResource(R.string.support_title), Modifier.padding(top = 6.dp, start = 4.dp))
        Panel {
            SettingsRow(
                icon = Icons.Rounded.CameraAlt,
                title = stringResource(R.string.support_instagram),
                subtitle = "@abdo_eshtewi_1",
                onClick = { FileActions.openLink(context, LINK_INSTAGRAM) }
            )
            SettingsRow(
                icon = Icons.Rounded.MusicNote,
                title = stringResource(R.string.support_tiktok),
                subtitle = "@7b9_m",
                onClick = { FileActions.openLink(context, LINK_TIKTOK) }
            )
            SettingsRow(
                icon = Icons.Rounded.Forum,
                title = stringResource(R.string.support_discord),
                subtitle = "discord.gg/xN44jZx84",
                onClick = { FileActions.openLink(context, LINK_DISCORD_SERVER) }
            )
            SettingsRow(
                icon = Icons.Rounded.Person,
                title = stringResource(R.string.support_dev),
                subtitle = "discord.gg/3kUEZP9R",
                onClick = { FileActions.openLink(context, LINK_DISCORD_DEV) }
            )
            SettingsRow(
                icon = Icons.Rounded.Phone,
                title = stringResource(R.string.support_whatsapp),
                subtitle = "0926974294",
                onClick = { FileActions.openLink(context, LINK_WHATSAPP) }
            )
        }

        Panel {
            SettingsRow(
                icon = Icons.Rounded.Info,
                title = stringResource(R.string.set_about),
                subtitle = stringResource(R.string.about_version, appVersion(context)),
                onClick = { showAbout = true }
            )
        }
        Spacer(Modifier.height(8.dp))
    }

    if (showLanguage) {
        val current = Prefs.language(context)
        AlertDialog(
            onDismissRequest = { showLanguage = false },
            containerColor = ApexColors.Card,
            title = { Text(stringResource(R.string.set_language), color = ApexColors.TextHi) },
            text = {
                Column {
                    listOf("system", "en", "ar").forEach { code ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showLanguage = false
                                    if (code != current) {
                                        Prefs.setLanguage(context, code)
                                        (context as? Activity)?.recreate()
                                    }
                                }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (code == current) Icons.Rounded.RadioButtonChecked else Icons.Rounded.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (code == current) ApexColors.Sky else ApexColors.TextLo,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(languageName(code), color = ApexColors.TextHi, fontSize = 16.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguage = false }) {
                    Text(stringResource(R.string.cancel), color = ApexColors.Sky)
                }
            }
        )
    }

    if (showAbout) {
        AlertDialog(
            onDismissRequest = { showAbout = false },
            containerColor = ApexColors.Card,
            title = { Text(stringResource(R.string.app_name), color = ApexColors.TextHi) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.about_version, appVersion(context)), color = ApexColors.Sky, fontSize = 14.sp)
                    ytdlpVersion?.let {
                        Text(stringResource(R.string.about_engine, it), color = ApexColors.TextLo, fontSize = 13.sp)
                    }
                    Text(stringResource(R.string.about_text), color = ApexColors.TextLo, fontSize = 13.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = { showAbout = false }) {
                    Text(stringResource(R.string.ok), color = ApexColors.Sky)
                }
            }
        )
    }
}

@Composable
private fun languageName(code: String): String = when (code) {
    "en" -> stringResource(R.string.lang_en)
    "ar" -> stringResource(R.string.lang_ar)
    else -> stringResource(R.string.lang_system)
}

private fun appVersion(context: android.content.Context): String =
    runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
        .getOrNull().orEmpty().ifBlank { "1.0" }

@Composable
private fun SettingsRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(icon, contentDescription = null, tint = ApexColors.Sky, modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = ApexColors.TextHi, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(
                subtitle,
                color = ApexColors.TextLo,
                fontSize = 13.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
