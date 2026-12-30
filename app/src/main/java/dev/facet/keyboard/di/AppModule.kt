package dev.facet.keyboard.di

import dev.facet.keyboard.data.*
import dev.facet.keyboard.domain.*
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

val appModule = module {
    single<WordRepository> { DataStoreWordRepository(androidContext()) }
    single<SnippetRepository> { DataStoreSnippetRepository(androidContext()) }
    single<ClipboardRepository> { DataStoreClipboardRepository(androidContext()) }
    single<PrefsRepository> { DataStorePrefsRepository(androidContext()) }
    single<LayoutRepository> { DataStoreLayoutRepository(androidContext()) }
    single<ThemeRepository> { DataStoreThemeRepository(androidContext()) }
}
