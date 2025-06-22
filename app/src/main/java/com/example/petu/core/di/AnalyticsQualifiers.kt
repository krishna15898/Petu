package com.example.petu.core.di

import javax.inject.Qualifier

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class GeminiAnalyzer

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class LocalAnalyzer

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class OpenAiAnalyzer
