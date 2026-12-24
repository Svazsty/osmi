package pl.svasty.luma

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room

val Context.preferences by preferencesDataStore("luma")

class OsmiApp : Application() {
    val database by lazy { Room.databaseBuilder(this, OsmiDb::class.java, "luma.db").build() }
    val reminders by lazy { Reminders(this, database.entries()) }
}
