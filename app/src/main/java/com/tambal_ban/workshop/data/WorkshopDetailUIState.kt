package com.tambal_ban.workshop.data

sealed interface WorkshopDetailLoad {
    data object Loading : WorkshopDetailLoad
    data class Content(val uiState: WorkshopDetailUIState) : WorkshopDetailLoad
    data object NotFound : WorkshopDetailLoad
    data object Error : WorkshopDetailLoad
}

data class WorkshopDetailUIState(
    val id: String,
    val name: String,
    val imageUrl: String?,
    val fullAddress: String?,
    val city: String?,
    val province: String?,
    val phoneNumber: String?,
    val openingHours: String?
)
