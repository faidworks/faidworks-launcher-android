package com.faidworks.launcher.layout

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction

@Dao
abstract class HomeItemDao {
    @Query("SELECT * FROM home_items")
    abstract suspend fun all(): List<HomeItem>

    /** A layout is small, so rewriting it whole is simpler than tracking what changed. */
    @Transaction
    open suspend fun replaceAll(items: List<HomeItem>) {
        clear()
        insert(items)
    }

    @Query("DELETE FROM home_items")
    protected abstract suspend fun clear()

    @Insert
    protected abstract suspend fun insert(items: List<HomeItem>)
}

@Database(
    entities = [HomeItem::class],
    version = 3,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3)],
)
abstract class LauncherDatabase : RoomDatabase() {
    abstract fun homeItems(): HomeItemDao

    companion object {
        fun open(context: Context): LauncherDatabase =
            Room.databaseBuilder(context, LauncherDatabase::class.java, "launcher.db").build()
    }
}
