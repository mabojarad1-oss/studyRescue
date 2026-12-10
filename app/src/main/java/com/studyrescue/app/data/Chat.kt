package com.studyrescue.app.data

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "messages")
data class Msg(@PrimaryKey(autoGenerate = true) val id: Long = 0, val fromUser: Boolean, val text: String,
    @ColumnInfo(defaultValue = "'local'") val provider: String = "local")

@Dao
interface ChatDao {
    @Query("SELECT * FROM messages ORDER BY id") fun all(): Flow<List<Msg>>
    @Insert suspend fun add(m: Msg)
    @Query("DELETE FROM messages") suspend fun clear()
}

val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `messages` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `fromUser` INTEGER NOT NULL, `text` TEXT NOT NULL)")
    }
}

val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `messages` ADD COLUMN `provider` TEXT NOT NULL DEFAULT 'local'")
    }
}
