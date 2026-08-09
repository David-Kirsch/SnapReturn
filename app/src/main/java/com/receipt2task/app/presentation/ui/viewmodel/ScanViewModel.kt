package com.receipt2task.app.presentation.ui.viewmodel

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.receipt2task.app.domain.model.Receipt
import com.receipt2task.app.domain.usecase.ScanReceiptUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

sealed class ScanState {
    object Idle : ScanState()
    object CameraReady : ScanState()
    object ProcessingImage : ScanState()
    object ExtractingText : ScanState()
    object ParsingReceipt : ScanState()
    data class ScanSuccess(val receipt: Receipt) : ScanState()
    data class ScanError(val message: String) : ScanState()
}

/**
 * ScanViewModel - Manages the receipt scanning state machine
 * Coordinates CameraX capture, ML Kit OCR, and Gemini parsing
 */
class ScanViewModel(
    private val scanReceiptUseCase: ScanReceiptUseCase
) : ViewModel() {

    private val _scanState = MutableStateFlow<ScanState>(ScanState.Idle)
    val scanState: StateFlow<ScanState> = _scanState

    private val _scannedBitmap = MutableStateFlow<Bitmap?>(null)
    val scannedBitmap: StateFlow<Bitmap?> = _scannedBitmap

    /**
     * Process captured image through OCR and Gemini pipeline
     * @param bitmap Image from CameraX
     */
    fun processImage(bitmap: Bitmap) {
        _scannedBitmap.value = bitmap
        _scanState.value = ScanState.ProcessingImage

        viewModelScope.launch {
            try {
                _scanState.value = ScanState.ExtractingText

                val result = scanReceiptUseCase.execute(bitmap)

                if (result.isSuccess) {
                    val receipt = result.getOrNull()!!
                    _scanState.value = ScanState.ScanSuccess(receipt)
                } else {
                    val error = result.exceptionOrNull()?.message ?: "Unknown error"
                    _scanState.value = ScanState.ScanError(error)
                }
            } catch (e: Exception) {
                _scanState.value = ScanState.ScanError(e.message ?: "Failed to process image")
            }
        }
    }

    /**
     * Reset scanner to idle state for another scan
     */
    fun reset() {
        _scanState.value = ScanState.Idle
        _scannedBitmap.value = null
    }

    /**
     * Dismiss error and return to idle
     */
    fun dismissError() {
        if (_scanState.value is ScanState.ScanError) {
            _scanState.value = ScanState.Idle
        }
    }

    /**
     * Mark camera as ready for capture
     */
    fun onCameraReady() {
        if (_scanState.value == ScanState.Idle) {
            _scanState.value = ScanState.CameraReady
        }
    }
}
