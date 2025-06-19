package com.example.petu.core.di

import javax.inject.Qualifier

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class GeminiAnalyzer

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class LocalAnalyzer

// Add a new qualifier for the text-based analyzer
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class TextAnalyzer