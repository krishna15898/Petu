package com.mrperfectlyfine.petu.core.ai.provider

sealed interface LlmPart {
    data class Text(val text: String) : LlmPart
    data class Image(val jpegBytes: ByteArray) : LlmPart
}
