package com.seve.app.di

import android.content.Context
import androidx.room.Room
import com.seve.app.data.database.EraseLogDao
import com.seve.app.data.database.SeveDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    
    @Provides
    @Singleton
    fun provideSeveDatabase(@ApplicationContext context: Context): SeveDatabase {
        return Room.databaseBuilder(
            context,
            SeveDatabase::class.java,
            "seve_database"
        ).build()
    }
    
    @Provides
    @Singleton
    fun provideEraseLogDao(database: SeveDatabase): EraseLogDao {
        return database.eraseLogDao()
    }
}
