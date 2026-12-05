package com.apexdl.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.apexdl.app.R
import com.apexdl.app.engine.Engine
import com.apexdl.app.ui.theme.ApexColors
import com.apexdl.app.util.MediaUtil

private val SITES = listOf(
    "YouTube" to "https://m.youtube.com",
    "TikTok" to "https://www.tiktok.com",
    "Instagram" to "https://www.instagram.com",
    "Facebook" to "https://m.facebook.com",
    "X" to "https://x.com"
)

@Composable
fun HomeScreen(vm: MainViewModel, onBrowse: (String) -> Unit, modifier: Modifier = Modifier) {
    val s by vm.state.collectAsStateWithLifecycle()
    val ready by Engine.ready.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val focus = LocalFocusManager.current

    // A link is analysed here; a bare address or a few words open the in-app browser.
    val search = {
        focus.clearFocus()
        val text = s.url.trim()
        when {
            text.isEmpty() -> Unit
            text.contains("http://", ignoreCase = true) || text.contains("https://", ignoreCase = true) ->
                vm.analyze()
            !text.contains(' ') && text.contains('.') -> vm.analyze("https://$text")
            else -> onBrowse("https://www.google.com/search?q=" + android.net.Uri.encode(text))
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        // ---------------------------------------------------------------- hero
        Box(
            Modifier
                .fillMaxWidth()
                .height(280.dp)
        ) {
            Image(
                painter = painterResource(R.drawable.bg_hero),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, ApexColors.Bg.copy(alpha = 0.55f), ApexColors.Bg)
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Image(
                    painter = painterResource(R.drawable.logo_apex),
                    contentDescription = null,
                    modifier = Modifier
                        .size(60.dp)
                        .clip(RoundedCornerShape(16.dp))
                )
                Text(
                    text = stringResource(R.string.hero_title),
                    color = ApexColors.TextHi,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stringResource(R.string.hero_sub),
                    color = ApexColors.TextLo,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
            }
        }

        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // ------------------------------------------------------------ search pill
            Row(verticalAlignment = Alignment.CenterVertically) {
                val pill = RoundedCornerShape(50)
                TextField(
                    value = s.url,
                    onValueChange = vm::onUrlChange,
                    modifier = Modifier
                        .weight(1f)
                        .clip(pill)
                        .border(BorderStroke(1.dp, ApexColors.Border), pill),
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.url_hint), color = ApexColors.TextLo) },
                    trailingIcon = {
                        if (s.url.isEmpty()) {
                            IconButton(onClick = {
                                MediaUtil.readClipboard(context)?.let { clip -> vm.onUrlChange(clip.trim()) }
                            }) {
                                Icon(
                                    Icons.Rounded.ContentPaste,
                                    contentDescription = stringResource(R.string.paste),
                                    tint = ApexColors.Sky
                                )
                            }
                        } else {
                            IconButton(onClick = { vm.clearUrl() }) {
                                Icon(Icons.Rounded.Close, contentDescription = null, tint = ApexColors.TextLo)
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { search() }),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = ApexColors.CardHigh,
                        unfocusedContainerColor = ApexColors.CardHigh,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        focusedTextColor = ApexColors.TextHi,
                        unfocusedTextColor = ApexColors.TextHi,
                        cursorColor = ApexColors.Sky
                    )
                )
                Spacer(Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(Brush.horizontalGradient(listOf(ApexColors.Blue, ApexColors.Cyan)))
                        .clickable { search() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Search,
                        contentDescription = stringResource(R.string.search),
                        tint = Color.White
                    )
                }
            }

            // ------------------------------------------------------------ sites
            SectionTitle(stringResource(R.string.browse_title))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SITES.forEach { (name, url) ->
                    ApexChip(label = name, selected = false, onClick = { onBrowse(url) })
                }
            }

            // ------------------------------------------------------------ engine status
            if (ready == null) {
                StatusRow(stringResource(R.string.engine_starting), showSpinner = true)
            } else if (ready == false) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.engine_failed), color = ApexColors.Danger, fontSize = 14.sp)
                    OutlineButton(
                        text = stringResource(R.string.engine_retry),
                        onClick = { Engine.retryInit() },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // ------------------------------------------------------------ result
            when {
                s.loading -> StatusRow(stringResource(R.string.analyzing), showSpinner = true)

                s.error != null -> {
                    val message = when (s.error) {
                        UiError.INVALID -> stringResource(R.string.err_invalid)
                        UiError.NO_MEDIA -> stringResource(R.string.err_no_media)
                        UiError.ENGINE -> stringResource(R.string.err_engine)
                        else -> stringResource(R.string.err_generic)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(message, color = ApexColors.Danger, fontSize = 14.sp)
                        val detail = s.errorDetail
                        if (!detail.isNullOrBlank()) {
                            Text(
                                detail,
                                color = ApexColors.TextLo,
                                fontSize = 12.sp,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                s.info != null -> PreviewCard(s, onDownload = { vm.openSheet() })
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun StatusRow(text: String, showSpinner: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (showSpinner) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = ApexColors.Sky
            )
        }
        Text(text, color = ApexColors.TextLo, fontSize = 13.sp)
    }
}

@Composable
private fun PreviewCard(s: HomeState, onDownload: () -> Unit) {
    val info = s.info ?: return
    Panel {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(ApexColors.CardHigh)
        ) {
            if (info.thumbnail != null) {
                AsyncImage(
                    model = info.thumbnail,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            val duration = info.durationSec
            if (duration != null && duration > 0) {
                Text(
                    text = MediaUtil.fmtDuration(duration),
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = info.title,
                color = ApexColors.TextHi,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            val meta = listOfNotNull(info.uploader, MediaUtil.hostOf(info.sourceUrl)).distinct().joinToString(" · ")
            Text(meta, color = ApexColors.TextLo, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            GradientButton(
                text = stringResource(R.string.download),
                onClick = onDownload,
                icon = Icons.Rounded.Download,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
