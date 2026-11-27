package com.tambal_ban.workshop.ui

internal enum class WorkshopListRecovery { RETRY, CLEAR_SEARCH }

internal enum class WorkshopListContent(val recovery: WorkshopListRecovery? = null) {
    LOADING,
    RESULTS,
    EMPTY(WorkshopListRecovery.RETRY),
    SEARCH_EMPTY(WorkshopListRecovery.CLEAR_SEARCH),
    ERROR(WorkshopListRecovery.RETRY)
}

internal fun workshopListContent(
    isLoading: Boolean,
    hasItems: Boolean,
    hasError: Boolean,
    query: String
): WorkshopListContent = when {
    isLoading -> WorkshopListContent.LOADING
    hasItems -> WorkshopListContent.RESULTS
    hasError -> WorkshopListContent.ERROR
    query.isNotEmpty() -> WorkshopListContent.SEARCH_EMPTY
    else -> WorkshopListContent.EMPTY
}

internal fun discoveryMotionEnabled(durationScale: Float): Boolean =
    durationScale.isFinite() && durationScale > 0f

internal fun shouldRevealDiscovery(
    previous: WorkshopListContent?,
    next: WorkshopListContent,
    durationScale: Float,
    isResumed: Boolean
): Boolean = previous == WorkshopListContent.LOADING &&
    next != WorkshopListContent.LOADING && isResumed && discoveryMotionEnabled(durationScale)
