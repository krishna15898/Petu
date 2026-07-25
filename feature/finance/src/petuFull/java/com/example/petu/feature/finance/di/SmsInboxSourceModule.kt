package com.example.petu.feature.finance.di

import com.example.petu.feature.finance.domain.ingestion.TransactionSource
import com.example.petu.feature.finance.domain.ingestion.sms.SmsInboxSourceImpl
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/**
 * `petuFull`-only: this file (and `SmsInboxSourceImpl`) physically exist only under
 * `src/petuFull/`, so the "play" flavor's compilation never sees this binding at all -
 * simplest possible flavor gating, no empty/stub binding needed on the "play" side
 * (see `TransactionSourceModule`'s `@Multibinds` declaration for why an empty
 * `Set<TransactionSource>` still resolves fine there).
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class SmsInboxSourceModule {
    @Binds
    @IntoSet
    abstract fun bindSmsInboxSource(impl: SmsInboxSourceImpl): TransactionSource
}
