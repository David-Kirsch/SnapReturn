package com.davidkirsch.snapreturn.presentation.ui.viewmodel

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.davidkirsch.snapreturn.data.repository.AuthRepository
import com.davidkirsch.snapreturn.data.repository.BillingRepository
import com.davidkirsch.snapreturn.data.repository.FeedbackRepository
import com.davidkirsch.snapreturn.data.repository.StorageRepository
import com.davidkirsch.snapreturn.domain.model.FeedbackReport
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ReportIssueUiState(
    val category: String = "",
    val description: String = "",
    val imageUri: Uri? = null,
    val isLoading: Boolean = false,
    val isSuccess: Boolean = false,
    val error: String? = null
)

@HiltViewModel
class ReportIssueViewModel @Inject constructor(
    application: Application,
    private val feedbackRepository: FeedbackRepository,
    private val authRepository: AuthRepository,
    private val billingRepository: BillingRepository,
    private val storageRepository: StorageRepository
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(ReportIssueUiState())
    val uiState: StateFlow<ReportIssueUiState> = _uiState.asStateFlow()

    fun onCategoryChange(category: String) {
        _uiState.value = _uiState.value.copy(category = category)
    }

    fun onDescriptionChange(description: String) {
        _uiState.value = _uiState.value.copy(description = description)
    }

    fun onImageSelected(uri: Uri?) {
        _uiState.value = _uiState.value.copy(imageUri = uri)
    }

    fun submitReport() {
        val currentState = _uiState.value
        if (currentState.category.isBlank() || currentState.description.isBlank()) {
            _uiState.value = currentState.copy(error = "Please fill in all fields")
            return
        }

        viewModelScope.launch {
            _uiState.value = currentState.copy(isLoading = true, error = null)
            
            var imageUrl: String? = null
            if (currentState.imageUri != null) {
                val uploadResult = storageRepository.uploadBugReportImage(currentState.imageUri)
                if (uploadResult.isSuccess) {
                    imageUrl = uploadResult.getOrNull()
                } else {
                    _uiState.value = currentState.copy(
                        isLoading = false,
                        error = uploadResult.exceptionOrNull()?.message ?: "Failed to upload screenshot"
                    )
                    return@launch
                }
            }
            
            val report = createReport(currentState.category, currentState.description, imageUrl)
            val result = feedbackRepository.submitFeedback(report)
            
            if (result.isSuccess) {
                _uiState.value = _uiState.value.copy(isLoading = false, isSuccess = true)
            } else {
                _uiState.value = _uiState.value.copy(
                    isLoading = false, 
                    error = result.exceptionOrNull()?.message ?: "Failed to submit report"
                )
            }
        }
    }

    private fun createReport(category: String, description: String, imageUrl: String?): FeedbackReport {
        val context = getApplication<Application>().applicationContext
        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        
        return FeedbackReport(
            category = category,
            description = description,
            appVersionName = packageInfo.versionName ?: "Unknown",
            appVersionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                packageInfo.longVersionCode
            } else {
                packageInfo.versionCode.toLong()
            },
            osVersion = Build.VERSION.RELEASE,
            sdkInt = Build.VERSION.SDK_INT,
            manufacturer = Build.MANUFACTURER,
            model = Build.MODEL,
            isOnline = isNetworkAvailable(context),
            subscriptionStatus = if (billingRepository.isSubscribed.value) "Premium" else "Free",
            userId = authRepository.currentUser?.uid,
            imageUrl = imageUrl
        )
    }

    private fun isNetworkAvailable(context: Context): Boolean {
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = connectivityManager.activeNetwork ?: return false
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun resetState() {
        _uiState.value = ReportIssueUiState()
    }
}
