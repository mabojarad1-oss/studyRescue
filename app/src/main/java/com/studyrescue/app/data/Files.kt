package com.studyrescue.app.data

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "files", indices = [Index("courseId")], foreignKeys = [ForeignKey(
    entity = Course::class, parentColumns = ["id"], childColumns = ["courseId"], onDelete = ForeignKey.CASCADE)])
data class StudyFile(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val courseId: Long, val name: String, val type: String, val path: String, val status: String
)

@Entity(tableName = "pages", indices = [Index("fileId")], foreignKeys = [ForeignKey(
    entity = StudyFile::class, parentColumns = ["id"], childColumns = ["fileId"], onDelete = ForeignKey.CASCADE)])
data class Page(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fileId: Long, val number: Int, val text: String, val normalized: String
)

data class Hit(val fileId: Long, val number: Int, val text: String)

@Dao
interface FileDao {
    @Query("SELECT * FROM files ORDER BY id DESC") fun observeAll(): Flow<List<StudyFile>>
    @Query("SELECT path FROM files WHERE courseId = :courseId") suspend fun paths(courseId: Long): List<String>
    @Query("SELECT * FROM pages WHERE fileId = :fileId ORDER BY id") suspend fun pages(fileId: Long): List<Page>
    @Query("""SELECT p.fileId, p.number, p.text FROM pages p JOIN files f ON f.id = p.fileId
        WHERE instr(p.normalized, :q) > 0 AND (:courseId IS NULL OR f.courseId = :courseId) LIMIT 50""")
    suspend fun search(q: String, courseId: Long?): List<Hit>
    @Insert suspend fun insert(file: StudyFile): Long
    @Insert suspend fun insertPages(pages: List<Page>)
    @Delete suspend fun delete(file: StudyFile)
}

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `files` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `courseId` INTEGER NOT NULL, `name` TEXT NOT NULL, `type` TEXT NOT NULL, `path` TEXT NOT NULL, `status` TEXT NOT NULL, FOREIGN KEY(`courseId`) REFERENCES `courses`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_files_courseId` ON `files` (`courseId`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `pages` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `fileId` INTEGER NOT NULL, `number` INTEGER NOT NULL, `text` TEXT NOT NULL, `normalized` TEXT NOT NULL, FOREIGN KEY(`fileId`) REFERENCES `files`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_pages_fileId` ON `pages` (`fileId`)")
    }
}
