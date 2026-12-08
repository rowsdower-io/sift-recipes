package com.sift.recipes

import android.app.Application
import com.sift.recipes.data.LanSyncClient
import com.sift.recipes.data.SharedPrefsSyncStore
import com.sift.recipes.data.SharedPrefsThemeStore
import com.sift.recipes.data.SiftRepository
import com.sift.recipes.data.SyncStore
import com.sift.recipes.data.ThemeStore
import com.sift.recipes.data.local.SiftDatabase
import com.sift.recipes.extraction.RecipeFetcher

class SiftApplication : Application() {
    val database: SiftDatabase by lazy { SiftDatabase.getInstance(this) }
    val syncStore: SyncStore by lazy { SharedPrefsSyncStore(this) }
    val repository: SiftRepository by lazy { SiftRepository(database.siftDao(), syncStore) }
    val recipeFetcher: RecipeFetcher by lazy { RecipeFetcher() }
    val themeStore: ThemeStore by lazy { SharedPrefsThemeStore(this) }
    val lanSyncClient: LanSyncClient by lazy { LanSyncClient() }
}
