package com.example.nutritrack.core.di

// import dagger.Module
// import dagger.Provides
// import dagger.hilt.InstallIn
// import dagger.hilt.components.SingletonComponent
// import javax.inject.Singleton
// import okhttp3.OkHttpClient
// import retrofit2.Retrofit
// import retrofit2.converter.gson.GsonConverterFactory

// @Module
// @InstallIn(SingletonComponent::class)
object NetworkModule {

    // @Provides
    // @Singleton
    // fun provideOkHttpClient(): OkHttpClient {
    //     return OkHttpClient.Builder()
    //         // Add interceptors, timeouts, etc.
    //         .build()
    // }

    // @Provides
    // @Singleton
    // fun provideRetrofit(okHttpClient: OkHttpClient): Retrofit {
    //     return Retrofit.Builder()
    //         .baseUrl("YOUR_BASE_API_URL_HERE") // Replace with actual base URL
    //         .client(okHttpClient)
    //         .addConverterFactory(GsonConverterFactory.create())
    //         .build()
    // }

    // Example for providing an API service (e.g., for RemoteLlmAnalyzer)
    // @Provides
    // @Singleton
    // fun provideApiService(retrofit: Retrofit): YourApiService {
    //     return retrofit.create(YourApiService::class.java)
    // }
}
