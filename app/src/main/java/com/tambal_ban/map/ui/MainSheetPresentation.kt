package com.tambal_ban.map.ui

internal enum class MainSheetState {
    COLLAPSED,
    HIDDEN
}

internal fun mainSheetTargetState(
    previous: MainSheetState,
    isLoading: Boolean,
    hasError: Boolean,
    workshopCount: Int,
    isSearching: Boolean
): MainSheetState = MainSheetState.COLLAPSED
