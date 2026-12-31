package com.mrperfectlyfine.petu.core.integrations.googlehealth

import android.content.Context
import android.content.Intent
import javax.inject.Inject

class GoogleHealthConnectLauncher @Inject constructor() {
    fun launch(context: Context) {
        if (!GoogleHealthConfig.ENABLED) return
        context.startActivity(Intent(context, GoogleHealthAuthActivity::class.java).apply {
            if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }
}
