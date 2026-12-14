package com.reevan.reevzhabitz

import android.app.Application
import android.content.Context
import com.reevan.reevzhabitz.data.HabitDatabase
import com.reevan.reevzhabitz.sync.CloudStore
import com.reevan.reevzhabitz.sync.CloudSync
import com.reevan.reevzhabitz.sync.NeonCloud
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class ReevzHabitzApplication : Application() {

    /** For work that must finish even if the screen that started it goes away — a sync. */
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Cloud backup and sync; idle until signed in, in Settings. */
    val cloud: CloudSync by lazy {
        CloudSync(
            api = NeonCloud(),
            store = CloudStore(getSharedPreferences("cloud", Context.MODE_PRIVATE)),
            dao = HabitDatabase.getInstance(this).syncDao(),
            scope = appScope,
        )
    }
}
