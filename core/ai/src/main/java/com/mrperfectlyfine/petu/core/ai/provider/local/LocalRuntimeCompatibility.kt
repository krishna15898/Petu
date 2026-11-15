package com.mrperfectlyfine.petu.core.ai.provider.local

import android.os.Process
import javax.inject.Inject

/** LiteRT-LM ships arm64-v8a/x86_64 libraries, never a 32-bit runtime. */
class LocalRuntimeCompatibility @Inject constructor() {
    // Check the running process: advertising a 64-bit ABI alone is insufficient.
    val isSupported: Boolean get() = Process.is64Bit()
}
