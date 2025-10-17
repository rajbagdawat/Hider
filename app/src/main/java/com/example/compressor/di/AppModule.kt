package com.example.compressor.di

import android.content.Context
import com.example.compressor.data.local.VideoSteganographyDecoder
import com.example.compressor.data.local.VideoSteganographyEncoder
import com.example.compressor.data.repository.SteganographyRepositoryImpl
import com.example.compressor.domain.repository.SteganographyRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton


@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideVideoSteganographyEncoder(@ApplicationContext context: Context): VideoSteganographyEncoder {
        return VideoSteganographyEncoder(context)
    }

    @Provides
    @Singleton
    fun provideVideoSteganographyDecoder(@ApplicationContext context: Context): VideoSteganographyDecoder {
        return VideoSteganographyDecoder(context)
    }

    @Provides
    @Singleton
    fun provideSteganographyRepository(
        encoder: VideoSteganographyEncoder,
        decoder: VideoSteganographyDecoder
    ): SteganographyRepository {
        return SteganographyRepositoryImpl(encoder, decoder)
    }
}