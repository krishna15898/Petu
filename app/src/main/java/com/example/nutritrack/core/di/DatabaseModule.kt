package com.example.nutritrack.core.di

// import android.content.Context
// import androidx.room.Room
// import com.example.nutritrack.data.local.db.AppDatabase
// import com.example.nutritrack.data.local.db.LoggedMealDao
// import dagger.Module
// import dagger.Provides
// import dagger.hilt.InstallIn
// import dagger.hilt.android.qualifiers.ApplicationContext
// import dagger.hilt.components.SingletonComponent
// import javax.inject.Singleton

// @Module
// @InstallIn(SingletonComponent::class)
object DatabaseModule {

    // @Provides
    // @Singleton
    // fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase {
    //     return Room.databaseBuilder(
    //         context,
    //         AppDatabase::class.java,
    //         "nutritrack_database"
    //     ).build()
    // }

    // @Provides
    // fun provideLoggedMealDao(appDatabase: AppDatabase): LoggedMealDao {
    //     return appDatabase.loggedMealDao()
    // }
}
