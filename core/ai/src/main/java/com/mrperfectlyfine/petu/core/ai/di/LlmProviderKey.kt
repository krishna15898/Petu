package com.mrperfectlyfine.petu.core.ai.di

import com.mrperfectlyfine.petu.core.ai.provider.ProviderId
import dagger.MapKey

@MapKey
annotation class LlmProviderKey(val value: ProviderId)
