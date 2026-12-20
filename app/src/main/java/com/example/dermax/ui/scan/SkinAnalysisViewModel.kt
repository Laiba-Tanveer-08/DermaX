package com.example.dermax.ui.scan

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.dermax.ai.skin.SkinAnalysisEngine
import com.example.dermax.ai.skin.SkinImageLoader
import com.example.dermax.data.repository.SkinAnalysisRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Runs the analysis so the Fragment does not have to, and keeps running when the phone is rotated. */
class SkinAnalysisViewModel(app: Application) : AndroidViewModel(app) {

    sealed interface UiState {
        object Idle : UiState
        object Analyzing : UiState
        data class Rejected(val message: String) : UiState
        data class Saved(val scanId: Long) : UiState
    }

    private val engine = SkinAnalysisEngine()
    private val repository = SkinAnalysisRepository(app)

    private val _state = MutableStateFlow<UiState>(UiState.Idle)
    val state: StateFlow<UiState> = _state

    private var job: Job? = null

    /** [source] is SkinAnalysisRepository.SOURCE_CAMERA or SOURCE_GALLERY. */
    fun analyze(uri: Uri, source: String) {
        job?.cancel()
        _state.value = UiState.Analyzing
        job = viewModelScope.launch {
            try {
                val bitmap = withContext(Dispatchers.IO) { SkinImageLoader.load(getApplication<Application>(), uri) }
                if (bitmap == null) {
                    _state.value = UiState.Rejected("The photo could not be opened. Please try another photo.")
                    return@launch
                }
                when (val outcome = engine.analyze(bitmap)) {
                    is SkinAnalysisEngine.Outcome.Rejected -> {
                        _state.value = UiState.Rejected(outcome.reason.message)
                    }
                    is SkinAnalysisEngine.Outcome.Success -> {
                        val user = repository.currentUser()
                        if (user == null) {
                            _state.value = UiState.Rejected("No profile was found. Please create your profile first.")
                        } else {
                            val id = repository.saveScan(user, bitmap, source, outcome.result)
                            _state.value = UiState.Saved(id)
                        }
                    }
                }
                bitmap.recycle()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = UiState.Rejected("Something went wrong while analysing the photo. Please try again.")
            }
        }
    }

    /** Back to the start (after showing a result, or when the user taps reset). */
    fun reset() {
        job?.cancel()
        _state.value = UiState.Idle
    }

    override fun onCleared() {
        engine.close()
        super.onCleared()
    }
}
