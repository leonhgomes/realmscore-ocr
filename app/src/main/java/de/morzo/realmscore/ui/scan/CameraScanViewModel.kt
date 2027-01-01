package de.morzo.realmscore.ui.scan

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import de.morzo.realmscore.data.ocr.CardScanner
import de.morzo.realmscore.data.ocr.LiveCard
import de.morzo.realmscore.data.ocr.LiveCardTracker
import de.morzo.realmscore.data.ocr.LiveItem
import de.morzo.realmscore.data.ocr.LiveTitle
import de.morzo.realmscore.data.ocr.ScanResult
import de.morzo.realmscore.domain.model.CardDefinition
import de.morzo.realmscore.domain.model.CursedItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

data class CameraScanUiState(
    val isRecognizing: Boolean = false,
    /** Non-null once a photo has been recognised; consumed by the screen to hand cards back. */
    val result: ScanResult? = null,
    /** A photo produced nothing usable; the user can retake or switch to manual. */
    val recognitionFailed: Boolean = false,
    /** Cards and cursed items the running camera reads right now, steadied over several frames. */
    val liveTitles: List<LiveTitle> = emptyList(),
) {
    val liveCards: List<CardDefinition> get() = liveTitles.mapNotNull { (it as? LiveCard)?.card }
    val liveItems: List<CursedItem> get() = liveTitles.mapNotNull { (it as? LiveItem)?.item }
}

/**
 * Holds the recognition state for the camera scan (Phase 26). Camera binding/capture lives in the
 * composable; this VM only runs OCR off the main thread and surfaces the outcome.
 */
class CameraScanViewModel(
    private val scanner: CardScanner,
    private val maxCards: Int,
    private val newSuits: Boolean,
    private val excludedKeys: Set<String>,
    /** Whether cursed items in the picture count; otherwise they are left out. */
    private val withItems: Boolean,
) : ViewModel() {

    private val _uiState = MutableStateFlow(CameraScanUiState())
    val uiState: StateFlow<CameraScanUiState> = _uiState.asStateFlow()

    private val tracker = LiveCardTracker()
    private val readingFrame = AtomicBoolean(false)

    /** False while a frame is being read or a photo is under way; frames arriving then are dropped. */
    fun wantsFrame(): Boolean =
        !readingFrame.get() && !_uiState.value.isRecognizing && _uiState.value.result == null

    /** Reads one upright camera frame, already cut to what the preview shows. Called off the main thread. */
    fun onFrame(frame: Bitmap) {
        if (!readingFrame.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                val read = scanner.recognizeFrame(frame, maxCards, newSuits, excludedKeys)
                val titles = tracker.add(if (withItems) read else read.filter { it is LiveCard })
                _uiState.update {
                    it.copy(liveTitles = titles, recognitionFailed = it.recognitionFailed && titles.isEmpty())
                }
            } finally {
                readingFrame.set(false)
            }
        }
    }

    /** Takes the names shown over the camera image as the result, without a photo. */
    fun acceptLive() {
        _uiState.update {
            if (it.isRecognizing || it.liveTitles.isEmpty()) it
            else it.copy(result = ScanResult(it.liveCards, items = it.liveItems))
        }
    }

    fun recognize(bitmap: Bitmap, rotationDegrees: Int) {
        if (_uiState.value.isRecognizing) return
        _uiState.update { it.copy(isRecognizing = true, recognitionFailed = false) }
        viewModelScope.launch {
            val result = scanner.recognizeMultiple(bitmap, rotationDegrees, maxCards, newSuits, excludedKeys)
                .let { if (withItems) it else it.copy(items = emptyList()) }
            _uiState.update {
                if (result.isEmpty) {
                    it.copy(isRecognizing = false, recognitionFailed = true)
                } else {
                    it.copy(isRecognizing = false, result = result)
                }
            }
        }
    }

    fun dismissFailure() {
        _uiState.update { it.copy(recognitionFailed = false) }
    }

    class Factory(
        private val scanner: CardScanner,
        private val maxCards: Int,
        private val newSuits: Boolean,
        private val excludedKeys: Set<String>,
        private val withItems: Boolean,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            CameraScanViewModel(scanner, maxCards, newSuits, excludedKeys, withItems) as T
    }
}
