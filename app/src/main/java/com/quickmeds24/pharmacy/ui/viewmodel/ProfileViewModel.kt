package com.quickmeds24.pharmacy.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.quickmeds24.pharmacy.data.model.PharmacyProfile
import com.quickmeds24.pharmacy.data.model.SoftwareVendor
import com.quickmeds24.pharmacy.data.repository.PharmacyRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class ProfileViewModel(
    private val repository: PharmacyRepository = PharmacyRepository.instance
) : ViewModel() {

    val profile: StateFlow<PharmacyProfile?> = repository.profile
    val isLoading: StateFlow<Boolean> = repository.isLoading

    private val _isEditingUpi = MutableStateFlow(false)
    val isEditingUpi: StateFlow<Boolean> = _isEditingUpi.asStateFlow()

    private val _successMessage = MutableStateFlow<String?>(null)
    val successMessage: StateFlow<String?> = _successMessage.asStateFlow()

    init {
        viewModelScope.launch {
            repository.refreshAll()
        }
    }

    fun setEditingUpi(editing: Boolean) {
        _isEditingUpi.value = editing
    }

    fun saveUpiId(newUpi: String, holderName: String) {
        viewModelScope.launch {
            repository.updateUpiId(newUpi, holderName)
            _isEditingUpi.value = false
            _successMessage.value = "UPI Settlement ID updated successfully!"
        }
    }

    fun selectSoftwareVendor(vendor: SoftwareVendor) {
        viewModelScope.launch {
            repository.updateSoftwareVendor(vendor, null)
            _successMessage.value = "Connected to ${vendor.displayName}"
        }
    }

    fun toggleOnlineStatus(isOnline: Boolean) {
        viewModelScope.launch {
            repository.toggleOnlineStatus(isOnline)
        }
    }

    fun clearMessage() {
        _successMessage.value = null
    }

    fun refresh() {
        viewModelScope.launch {
            repository.refreshAll()
        }
    }
}

