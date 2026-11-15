package com.mrperfectlyfine.petu.core.ai.provider.local

sealed interface ModelDownloadState {
    data object NotDownloaded : ModelDownloadState
    data class Downloading(val progressPercent: Int, val isQueued: Boolean = false) : ModelDownloadState
    data object Downloaded : ModelDownloadState
    data class Failed(val message: String) : ModelDownloadState
}
