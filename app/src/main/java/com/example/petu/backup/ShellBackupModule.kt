package com.example.petu.backup

import com.example.petu.core.miniapp.BackupContributor
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
abstract class ShellBackupModule {

    @Binds
    @IntoSet
    abstract fun bindShellBackupContributor(impl: ShellBackupContributor): BackupContributor
}
