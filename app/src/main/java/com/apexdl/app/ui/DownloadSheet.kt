package com.apexdl.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Gif
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.apexdl.app.R
import com.apexdl.app.data.MediaOption
import com.apexdl.app.ui.theme.ApexColors
import com.apexdl.app.util.MediaUtil

/** The "Music / Video + Download" sheet, shown automatically for a copied link or after tapping Download. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadSheet(vm: MainViewModel, s: HomeState) {
    val info = s.info ?: return
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = { vm.closeSheet() },
        sheetState = sheetState,
        containerColor = ApexColors.Card,
        contentColor = ApexColors.TextHi
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // ------------------------------------------------------------ header
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .width(88.dp)
                        .aspectRatio(16f / 10f)
                        .clip(RoundedCornerShape(10.dp))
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
                }
                Text(
                    text = info.title,
                    color = ApexColors.TextHi,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            // ------------------------------------------------------------ type rows
            if (info.hasAudio) {
                TypeRow(
                    icon = Icons.Rounded.MusicNote,
                    title = stringResource(R.string.sheet_music),
                    badge = "MP3",
                    detail = MediaUtil.fmtBytes(info.mp3SizeBytes),
                    selected = s.tab == Tab.AUDIO,
                    onClick = { vm.selectTab(Tab.AUDIO) }
                )
            }
            if (info.hasVideo) {
                val chosen = info.qualities.firstOrNull { it.height == s.height }
                TypeRow(
                    icon = Icons.Rounded.Videocam,
                    title = stringResource(R.string.sheet_video),
                    badge = "MP4",
                    detail = MediaUtil.fmtBytes(chosen?.sizeBytes ?: 0L),
                    selected = s.tab == Tab.VIDEO,
                    onClick = { vm.selectTab(Tab.VIDEO) }
                )
                if (s.tab == Tab.VIDEO && info.qualities.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.quality_title),
                        color = ApexColors.TextLo,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                    info.qualities.forEach { q ->
                        QualityRow(
                            label = if (q.height > 0) MediaUtil.heightLabel(q.height) else stringResource(R.string.quality_best),
                            size = MediaUtil.fmtBytes(q.sizeBytes),
                            selected = q.height == s.height,
                            onClick = { vm.selectHeight(q.height) }
                        )
                    }
                }
            }
            if (info.images.isNotEmpty()) {
                TypeRow(
                    icon = Icons.Rounded.Image,
                    title = stringResource(R.string.sheet_images),
                    badge = info.images.size.toString(),
                    detail = "",
                    selected = s.tab == Tab.IMAGES,
                    onClick = { vm.selectTab(Tab.IMAGES) }
                )
                if (s.tab == Tab.IMAGES) {
                    PickHeader(
                        title = stringResource(R.string.images_title, s.selectedImages.size, info.images.size),
                        allSelected = s.selectedImages.size == info.images.size,
                        onAll = { vm.setAllImages(it) }
                    )
                    PickGrid(info.images, s.selectedImages) { vm.toggleImage(it) }
                }
            }
            if (info.gifs.isNotEmpty()) {
                TypeRow(
                    icon = Icons.Rounded.Gif,
                    title = stringResource(R.string.sheet_gifs),
                    badge = info.gifs.size.toString(),
                    detail = "",
                    selected = s.tab == Tab.GIFS,
                    onClick = { vm.selectTab(Tab.GIFS) }
                )
                if (s.tab == Tab.GIFS) {
                    PickHeader(
                        title = stringResource(R.string.gifs_title, s.selectedGifs.size, info.gifs.size),
                        allSelected = s.selectedGifs.size == info.gifs.size,
                        onAll = { vm.setAllGifs(it) }
                    )
                    PickGrid(info.gifs, s.selectedGifs) { vm.toggleGif(it) }
                }
            }

            // ------------------------------------------------------------ action
            val count = vm.selectionCount(s)
            val label = if (s.tab == Tab.IMAGES || s.tab == Tab.GIFS) {
                stringResource(R.string.download_n, count)
            } else {
                stringResource(R.string.download)
            }
            GradientButton(
                text = label,
                onClick = { vm.download() },
                enabled = count > 0,
                icon = Icons.Rounded.Download,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun TypeRow(
    icon: ImageVector,
    title: String,
    badge: String,
    detail: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) ApexColors.Blue.copy(alpha = 0.18f) else ApexColors.CardHigh)
            .border(BorderStroke(1.dp, if (selected) ApexColors.BlueLight else ApexColors.Border), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = ApexColors.Sky, modifier = Modifier.size(24.dp))
        Text(
            text = title,
            color = ApexColors.TextHi,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = badge,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(ApexColors.Blue)
                .padding(horizontal = 6.dp, vertical = 2.dp)
        )
        Spacer(Modifier.weight(1f))
        if (detail.isNotEmpty()) {
            Text(text = detail, color = ApexColors.TextLo, fontSize = 13.sp)
        }
        Icon(
            if (selected) Icons.Rounded.RadioButtonChecked else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (selected) ApexColors.Sky else ApexColors.TextLo,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun QualityRow(label: String, size: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) ApexColors.Blue.copy(alpha = 0.18f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            if (selected) Icons.Rounded.RadioButtonChecked else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (selected) ApexColors.Sky else ApexColors.TextLo,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            color = ApexColors.TextHi,
            fontSize = 15.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.weight(1f)
        )
        if (size.isNotEmpty()) {
            Text(text = size, color = ApexColors.TextLo, fontSize = 13.sp)
        }
    }
}

@Composable
private fun PickHeader(title: String, allSelected: Boolean, onAll: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = ApexColors.TextLo,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = { onAll(!allSelected) }) {
            Text(
                text = stringResource(if (allSelected) R.string.select_none else R.string.select_all),
                color = ApexColors.Sky,
                fontSize = 13.sp
            )
        }
    }
}

/** Thumbnails in rows of three; tap to select or unselect. */
@Composable
private fun PickGrid(options: List<MediaOption>, selected: Set<String>, onToggle: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { option ->
                    val isOn = option.id in selected
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(ApexColors.CardHigh)
                            .border(
                                BorderStroke(2.dp, if (isOn) ApexColors.Sky else Color.Transparent),
                                RoundedCornerShape(12.dp)
                            )
                            .clickable { onToggle(option.id) }
                    ) {
                        AsyncImage(
                            model = option.thumb ?: option.url,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (isOn) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = ApexColors.Sky,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .size(22.dp)
                                    .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(50))
                            )
                        }
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
