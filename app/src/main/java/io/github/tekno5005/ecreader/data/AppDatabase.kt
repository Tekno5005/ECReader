/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.AutoMigrationSpec
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        FolderEntity::class, BookEntity::class, ReadingPositionEntity::class, VocabularyEntity::class,
        AnnotationEntity::class, BookMarksEntity::class, ShelfEntity::class, ShelfBookEntity::class,
        ReadingDayEntity::class, SeriesBookEntity::class, StudyProgressEntity::class, RemovedBookEntity::class,
        ReplacedBookEntity::class,
    ],
    version = 12,
    exportSchema = true,
    autoMigrations = [
        // v2: reading_positions tablosu eklendi.
        AutoMigration(from = 1, to = 2),
        // v3: vocabulary (kelime defteri) tablosu eklendi.
        AutoMigration(from = 2, to = 3),
        // v5: book_marks, shelves ve shelf_books tabloları eklendi (3->4 elle, aşağıda).
        AutoMigration(from = 4, to = 5),
        // v6: books ve reading_positions tablolarına page ve pageCount eklendi.
        AutoMigration(from = 5, to = 6),
        // v7: books tablosuna seri; book_marks tablosuna sıra, kapak gizleme ve raf kararı eklendi.
        AutoMigration(from = 6, to = 7, spec = AppDatabase.SeriesMigration::class),
        // v8: reading_days (günlük okuma süresi) tablosu eklendi.
        AutoMigration(from = 7, to = 8),
        // v9: series_books (seri olarak paketlenen kitaplar) tablosu eklendi.
        AutoMigration(from = 8, to = 9),
        // v10: annotations tablosuna bookTitle eklendi.
        AutoMigration(from = 9, to = 10),
        // v11: study_progress (kelime çalışma ilerlemesi) tablosu eklendi.
        AutoMigration(from = 10, to = 11),
    ],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun libraryDao(): LibraryDao
    abstract fun vocabularyDao(): VocabularyDao
    abstract fun annotationDao(): AnnotationDao
    abstract fun bookMarksDao(): BookMarksDao
    abstract fun readingDaysDao(): ReadingDaysDao
    abstract fun seriesDao(): SeriesDao

    /** Elle rafa konmuş kitaplar yerinde kalır; serileri bulunsun diye EPUB'lar bir kez yeniden okunur. */
    class SeriesMigration : AutoMigrationSpec {
        override fun onPostMigrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "INSERT OR IGNORE INTO `book_marks` (`bookKey`, `favorite`, `toRead`, `finished`, `hidden`, `updatedAt`) " +
                    "SELECT DISTINCT `bookKey`, 0, 0, 0, 0, 0 FROM `shelf_books`",
            )
            db.execSQL("UPDATE `book_marks` SET `shelfDecided` = 1 WHERE `bookKey` IN (SELECT `bookKey` FROM `shelf_books`)")
            db.execSQL("UPDATE `books` SET `coverState` = 0 WHERE `format` = 'EPUB'")
        }
    }

    companion object {
        /**
         * v4: kelimelere eşitleme sütunları (uid, updatedAt, deleted) ve annotations tablosu.
         * Var olan her kelimeye benzersiz uid üretmek gerektiğinden AutoMigration kullanılamaz.
         */
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `vocabulary` ADD COLUMN `uid` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `vocabulary` ADD COLUMN `updatedAt` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `vocabulary` ADD COLUMN `deleted` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE `vocabulary` SET `uid` = lower(hex(randomblob(16))), `updatedAt` = `createdAt`")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_vocabulary_uid` ON `vocabulary` (`uid`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `annotations` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`uid` TEXT NOT NULL, `bookKey` TEXT NOT NULL, `kind` INTEGER NOT NULL, " +
                        "`locator` TEXT NOT NULL, `progress` REAL NOT NULL, `label` TEXT, `quote` TEXT, `note` TEXT, " +
                        "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `deleted` INTEGER NOT NULL)",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_annotations_bookKey` ON `annotations` (`bookKey`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_annotations_uid` ON `annotations` (`uid`)")
            }
        }

        /**
         * v12: eşitleme için işaretlere ve raflara değişiklik zamanı, silinenlere kayıt, okuma günlerine cihaz;
         * removed_books ve replaced_books tabloları. reading_days'in birincil anahtarı değiştiğinden tablo yeniden kurulur.
         */
        private val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                for (column in listOf("favoriteAt", "toReadAt", "finishedAt")) {
                    db.execSQL("ALTER TABLE `book_marks` ADD COLUMN `$column` INTEGER NOT NULL DEFAULT 0")
                }
                db.execSQL("ALTER TABLE `shelves` ADD COLUMN `updatedAt` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `shelves` ADD COLUMN `deleted` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `shelf_books` ADD COLUMN `updatedAt` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `shelf_books` ADD COLUMN `removed` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `reading_days` RENAME TO `reading_days_old`")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `reading_days` (`device` TEXT NOT NULL DEFAULT '', `day` INTEGER NOT NULL, " +
                        "`millis` INTEGER NOT NULL, PRIMARY KEY(`device`, `day`))",
                )
                db.execSQL("INSERT INTO `reading_days` (`device`, `day`, `millis`) SELECT '', `day`, `millis` FROM `reading_days_old`")
                db.execSQL("DROP TABLE `reading_days_old`")
                db.execSQL("CREATE TABLE IF NOT EXISTS `removed_books` (`bookKey` TEXT NOT NULL, PRIMARY KEY(`bookKey`))")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `replaced_books` (`oldKey` TEXT NOT NULL, `newKey` TEXT NOT NULL, PRIMARY KEY(`oldKey`))",
                )
            }
        }

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "ecreader.db")
                .addMigrations(MIGRATION_3_4, MIGRATION_11_12)
                .build()
    }
}
