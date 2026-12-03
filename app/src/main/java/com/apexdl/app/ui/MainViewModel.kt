package com.apexdl.app.ui

import android.app.Application
import android.content.Context
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.apexdl.app.data.DownloadItem
import com.apexdl.app.data.Downloads
import com.apexdl.app.data.MediaInfo
import com.apexdl.app.data.MediaKind
import com.apexdl.app.data.Status
import com.apexdl.app.engine.Engine
import com.apexdl.app.engine.EngineNotReadyException
import com.apexdl.app.util.MediaUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

enum class Tab { VIDEO, AUDIO, IMAGES, GIFS }

enum class UiError { INVALID, NO_MEDIA, GENERIC, ENGINE }

data class HomeState(
    val url: String = "",
    val loading: Boolean = false,
    val info: MediaInfo? = null,
    val error: UiError? = null,
    val errorDetail: String? = null,
    val showSheet: Boolean = false,
    val tab: Tab = Tab.VIDEO,
    val height: Int = 0,
    val selectedImages: Set<String> = emptySet(),
    val selectedGifs: Set<String> = emptySet()
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val _state = MutableStateFlow(HomeState())
    val state: StateFlow<HomeState> = _state.asStateFlow()

    private val _added = Channel<Int>(Channel.BUFFERED)
    /** Emits the number of items just added to the download queue (UI shows a toast). */
    val added: Flow<Int> = _added.receiveAsFlow()

    private var fetchJob: Job? = null
    private var lastClipUrl: String? = null
    private var sharedAt = 0L
    private val urlRegex = Regex("https?://[^\\s]+", RegexOption.IGNORE_CASE)

    fun onUrlChange(value: String) {
        _state.update { it.copy(url = value) }
    }

    fun clearUrl() {
        fetchJob?.cancel()
        _state.value = HomeState()
    }

    /** A link shared from another app: analyse it and open the sheet; ignore the clipboard check that follows. */
    fun onShared(text: String) {
        sharedAt = SystemClock.elapsedRealtime()
        analyze(text, openSheet = true)
    }

    fun openSheet() {
        if (_state.value.info != null) _state.update { it.copy(showSheet = true) }
    }

    fun closeSheet() {
        _state.update { it.copy(showSheet = false) }
    }

    /**
     * Called when the app comes to the front. A new link in the clipboard is analysed at once and the
     * download sheet opens by itself as soon as the result is ready.
     */
    fun checkClipboard(context: Context) {
        if (SystemClock.elapsedRealtime() - sharedAt < 3_000L) return
        val text = MediaUtil.readClipboard(context) ?: return
        val url = extractUrl(text) ?: return
        if (url == lastClipUrl) return
        lastClipUrl = url
        analyze(url, openSheet = true)
    }

    private fun extractUrl(text: String): String? =
        urlRegex.find(text)?.value?.trimEnd('.', ',', ')', '"', '\'')

    /** Analyses [text] (a link, or a message that contains a link). */
    fun analyze(text: String = _state.value.url, openSheet: Boolean = false) {
        if (text.isBlank()) return
        val url = extractUrl(text)
        if (url == null) {
            _state.update {
                it.copy(url = text, loading = false, info = null, error = UiError.INVALID, errorDetail = null)
            }
            return
        }

        fetchJob?.cancel()
        _state.update {
            it.copy(url = url, loading = true, info = null, error = null, errorDetail = null, showSheet = false)
        }
        fetchJob = viewModelScope.launch {
            try {
                val info = Engine.fetchInfo(url)
                if (!info.hasAnything) {
                    _state.update { it.copy(loading = false, error = UiError.NO_MEDIA, errorDetail = null) }
                } else {
                    _state.update {
                        it.copy(
                            loading = false,
                            info = info,
                            error = null,
                            errorDetail = null,
                            showSheet = openSheet,
                            tab = defaultTab(info),
                            height = defaultHeight(info),
                            selectedImages = info.images.map { o -> o.id }.toSet(),
                            selectedGifs = info.gifs.map { o -> o.id }.toSet()
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: EngineNotReadyException) {
                _state.update { it.copy(loading = false, error = UiError.ENGINE, errorDetail = null) }
            } catch (t: Throwable) {
                _state.update {
                    it.copy(loading = false, error = UiError.GENERIC, errorDetail = MediaUtil.errorText(t))
                }
            }
        }
    }

    /** 1080p when available (a good balance between quality and size), otherwise the best one below it. */
    private fun defaultHeight(info: MediaInfo): Int {
        val heights = info.qualities.map { it.height }
        return heights.firstOrNull { it in 1..1080 } ?: heights.firstOrNull() ?: 0
    }

    private fun defaultTab(info: MediaInfo): Tab = when {
        info.hasVideo -> Tab.VIDEO
        info.images.isNotEmpty() -> Tab.IMAGES
        info.gifs.isNotEmpty() -> Tab.GIFS
        else -> Tab.AUDIO
    }

    fun selectTab(tab: Tab) {
        _state.update { it.copy(tab = tab) }
    }

    fun selectHeight(height: Int) {
        _state.update { it.copy(height = height) }
    }

    fun toggleImage(id: String) {
        _state.update {
            val next = if (id in it.selectedImages) it.selectedImages - id else it.selectedImages + id
            it.copy(selectedImages = next)
        }
    }

    fun toggleGif(id: String) {
        _state.update {
            val next = if (id in it.selectedGifs) it.selectedGifs - id else it.selectedGifs + id
            it.copy(selectedGifs = next)
        }
    }

    fun setAllImages(selected: Boolean) {
        _state.update { s ->
            s.copy(selectedImages = if (selected) s.info?.images?.map { it.id }?.toSet().orEmpty() else emptySet())
        }
    }

    fun setAllGifs(selected: Boolean) {
        _state.update { s ->
            s.copy(selectedGifs = if (selected) s.info?.gifs?.map { it.id }?.toSet().orEmpty() else emptySet())
        }
    }

    /** Number of items that the "Download" button will add for the current selection. */
    fun selectionCount(s: HomeState): Int = when (s.tab) {
        Tab.VIDEO, Tab.AUDIO -> 1
        Tab.IMAGES -> s.selectedImages.size
        Tab.GIFS -> s.selectedGifs.size
    }

    fun download() {
        val s = _state.value
        val info = s.info ?: return
        val now = System.currentTimeMillis()

        fun newItem(kind: MediaKind, label: String, title: String): DownloadItem = DownloadItem(
            id = UUID.randomUUID().toString(),
            title = title,
            kind = kind,
            label = label,
            thumb = info.thumbnail,
            sourceUrl = info.sourceUrl,
            height = 0,
            directUrl = null,
            ext = null,
            headers = emptyMap(),
            status = Status.QUEUED,
            progress = 0f,
            etaSec = 0L,
            fileUri = null,
            mime = null,
            sizeBytes = 0L,
            error = null,
            createdAt = now
        )

        val items = ArrayList<DownloadItem>()
        when (s.tab) {
            Tab.VIDEO -> {
                val label = if (s.height > 0) MediaUtil.heightLabel(s.height) else ""
                items.add(newItem(MediaKind.VIDEO, label, info.title).copy(height = s.height))
            }
            Tab.AUDIO -> {
                items.add(newItem(MediaKind.AUDIO, "MP3", info.title))
            }
            Tab.IMAGES -> {
                val chosen = info.images.filter { it.id in s.selectedImages }
                chosen.forEachIndexed { index, o ->
                    val title = if (chosen.size > 1) "${info.title} (${index + 1})" else info.title
                    items.add(
                        newItem(MediaKind.IMAGE, o.ext.uppercase(), title).copy(
                            thumb = o.thumb ?: info.thumbnail,
                            directUrl = o.url,
                            ext = o.ext,
                            headers = o.headers
                        )
                    )
                }
            }
            Tab.GIFS -> {
                val chosen = info.gifs.filter { it.id in s.selectedGifs }
                chosen.forEachIndexed { index, o ->
                    val title = if (chosen.size > 1) "${info.title} (${index + 1})" else info.title
                    items.add(
                        newItem(MediaKind.GIF, "GIF", title).copy(
                            thumb = o.thumb ?: info.thumbnail,
                            directUrl = o.url,
                            ext = o.ext,
                            headers = o.headers
                        )
                    )
                }
            }
        }
        if (items.isEmpty()) return

        Downloads.enqueue(items)
        _state.update { it.copy(showSheet = false) }
        _added.trySend(items.size)
    }
}
