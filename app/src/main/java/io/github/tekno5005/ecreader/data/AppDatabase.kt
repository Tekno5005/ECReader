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

@Database(
    entities = [FolderEntity::class, BookEntity::class, ReadingPositionEntity::class, VocabularyEntity::class, AnnotationEntity::class],
    version = 3,
    exportSchema = true,
    autoMigrations = [
        // v2: reading_positions tablosu eklendi.
        AutoMigration(from = 1, to = 2),
        // v3: vocabulary (kelime defteri) ve annotations (yer imleri, notlar) tabloları eklendi.
        AutoMigration(from = 2, to = 3),
    ],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun libraryDao(): LibraryDao
    abstract fun vocabularyDao(): VocabularyDao
    abstract fun annotationDao(): AnnotationDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "ecreader.db").build()
    }
}
