package com.example.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.model.StatusUpdate
import com.example.data.repository.StatusRepository
import com.example.util.MediaUtils
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

class StatusViewModel(
    private val statusRepository: StatusRepository,
    private val currentUserId: String,
    private val appContext: Context
) : ViewModel() {

    private val inFlightViewedIds = ConcurrentHashMap.newKeySet<String>()

    private val _isPosting = MutableStateFlow(false)
    val isPosting: StateFlow<Boolean> = _isPosting.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 12)
    val events = _events.asSharedFlow()

    val statusesState: StateFlow<UiState<List<StatusUpdate>>> = statusRepository
        .observeActiveStatuses(currentUserId)
        .map<List<StatusUpdate>, UiState<List<StatusUpdate>>> { UiState.Success(it) }
        .catch { error ->
            val fsErr = unwrapFirestoreException(error)
            if (fsErr == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing statuses", fsErr ?: error)
            emit(UiState.Error(fsErr?.localizedMessage ?: error.localizedMessage ?: "Unable to load status updates"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    fun postTextStatus(
        userName: String,
        userAvatarData: String,
        userPhotoUrl: String,
        text: String,
        backgroundColorHex: String,
        onPosted: () -> Unit = {}
    ) {
        if (_isPosting.value) return
        viewModelScope.launch {
            _isPosting.value = true
            val result = statusRepository.postTextStatus(
                userName = userName,
                userAvatarData = userAvatarData,
                userPhotoUrl = userPhotoUrl,
                text = text,
                backgroundColorHex = backgroundColorHex
            )
            _isPosting.value = false
            result.fold(
                onSuccess = {
                    _events.tryEmit("Status updated")
                    onPosted()
                },
                onFailure = { err ->
                    _events.tryEmit(err.localizedMessage ?: "Could not post status")
                }
            )
        }
    }

    fun postPhotoStatusFromUri(
        userName: String,
        userAvatarData: String,
        userPhotoUrl: String,
        uri: Uri,
        caption: String,
        onPosted: () -> Unit = {}
    ) {
        if (_isPosting.value) return
        viewModelScope.launch {
            _isPosting.value = true
            val bitmap = MediaUtils.uriToBitmap(appContext, uri, maxDimension = 1200)
            if (bitmap == null) {
                _isPosting.value = false
                _events.tryEmit("Unable to read selected image")
                return@launch
            }
            val result = statusRepository.postImageStatus(
                userName = userName,
                userAvatarData = userAvatarData,
                userPhotoUrl = userPhotoUrl,
                bitmap = bitmap,
                caption = caption
            )
            _isPosting.value = false
            result.fold(
                onSuccess = {
                    _events.tryEmit("Photo status posted")
                    onPosted()
                },
                onFailure = { err ->
                    _events.tryEmit(err.localizedMessage ?: "Could not post photo status")
                }
            )
        }
    }

    fun postPhotoStatusBitmap(
        userName: String,
        userAvatarData: String,
        userPhotoUrl: String,
        bitmap: Bitmap,
        caption: String,
        onPosted: () -> Unit = {}
    ) {
        if (_isPosting.value) return
        viewModelScope.launch {
            _isPosting.value = true
            val result = statusRepository.postImageStatus(
                userName = userName,
                userAvatarData = userAvatarData,
                userPhotoUrl = userPhotoUrl,
                bitmap = bitmap,
                caption = caption
            )
            _isPosting.value = false
            result.fold(
                onSuccess = {
                    _events.tryEmit("Photo status posted")
                    onPosted()
                },
                onFailure = { err ->
                    _events.tryEmit(err.localizedMessage ?: "Could not post photo status")
                }
            )
        }
    }

    fun markStatusViewed(status: StatusUpdate) {
        if (status.id.isBlank() || status.userId == currentUserId) return
        if (status.isViewedBy(currentUserId)) return
        if (!inFlightViewedIds.add(status.id)) return
        viewModelScope.launch {
            try {
                statusRepository.markStatusViewed(status.id)
            } finally {
                inFlightViewedIds.remove(status.id)
            }
        }
    }

    fun deleteStatus(statusId: String, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            val result = statusRepository.deleteStatus(statusId)
            result.fold(
                onSuccess = {
                    _events.tryEmit("Status deleted")
                    onDeleted()
                },
                onFailure = { err ->
                    _events.tryEmit(err.localizedMessage ?: "Could not delete status")
                }
            )
        }
    }

    private fun unwrapFirestoreException(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    companion object {
        private const val TAG = "StatusViewModel"

        fun provideFactory(
            context: Context,
            currentUserId: String
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val appCtx = context.applicationContext
                StatusViewModel(
                    statusRepository = StatusRepository(appCtx),
                    currentUserId = currentUserId,
                    appContext = appCtx
                )
            }
        }
    }
}
