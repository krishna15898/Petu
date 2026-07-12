package com.example.petu.core.ai.di

import com.example.petu.core.ai.provider.ProviderId
import dagger.MapKey

@MapKey
annotation class LlmProviderKey(val value: ProviderId)
