package com.example.petu.feature.finance.di

import com.example.petu.feature.finance.domain.ingestion.TransactionSource
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.Multibinds

/**
 * Declares `Set<TransactionSource>` as a valid multibinding even when nothing
 * contributes to it - the "play" flavor has zero `@IntoSet` bindings (`SmsInboxSource`'s
 * binding module only exists in the `petuFull` source set), and without this, Dagger
 * can't satisfy an injected `Set<TransactionSource>` with no contributions anywhere in
 * that flavor's module graph. Coexists fine with `petuFull`'s real `@IntoSet` binding -
 * `@Multibinds` just guarantees the binding exists, empty or not.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class TransactionSourceModule {
    @Multibinds
    abstract fun transactionSources(): Set<TransactionSource>
}
