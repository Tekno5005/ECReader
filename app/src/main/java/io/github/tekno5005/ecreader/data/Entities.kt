/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.data

import androidx.annotation.StringRes
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string

/** Kullanıcının SAF ile seçtiği, kalıcı okuma izni alınmış bir klasör. */
@Entity(tableName = "folders", indices = [Index(value = ["treeUri"], unique = true)])
data class FolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val treeUri: String,
    val displayName: String,
    val addedAt: Long,
)

object CoverState {
    const val PENDING = 0
    const val DONE = 1
    const val FAILED = 2
}

@Entity(
    tableName = "books",
    foreignKeys = [
        ForeignKey(
            entity = FolderEntity::class,
            parentColumns = ["id"],
            childColumns = ["folderId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("folderId"),
        Index(value = ["documentUri"], unique = true),
        Index("fingerprint"),
    ],
)
data class BookEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val folderId: Long,
    val documentUri: String,
    val fileName: String,
    val title: String,
    val author: String? = null,
    /** EPUB'daki seri adı ve kitabın serideki sırası. */
    val series: String? = null,
    val seriesIndex: Double? = null,
    val format: BookFormat,
    val sizeBytes: Long,
    val lastModified: Long,
    /**
     * Boyut + ilk 64 KB'ın SHA-256'sı. Dosya taşınsa da okuma konumunu bulmak için.
     * null = henüz hesaplanmadı; dosya okunabildiğinde yeniden denenir ("" eski sürümden kalan aynı durum).
     */
    val fingerprint: String? = null,
    val coverPath: String? = null,
    val coverState: Int = CoverState.PENDING,
    /** 0..1 arası okuma ilerlemesi; okuyucular (3./4. aşama) günceller. */
    val progress: Float = 0f,
    /** Okunan sayfa (1'den başlar) ve toplam; null = kitap açılmadı ya da bilinmiyor (bkz. [PageProgress]). */
    val page: Int? = null,
    val pageCount: Int? = null,
    val addedAt: Long,
    val lastOpenedAt: Long? = null,
)

/** Taramada karşılaştırma için hafif satır. */
data class BookSnapshot(
    val id: Long,
    val documentUri: String,
    val sizeBytes: Long,
    val lastModified: Long,
    val coverPath: String?,
    val fingerprint: String?,
)

data class FingerprintTodo(
    val id: Long,
    val documentUri: String,
    val sizeBytes: Long,
)

/**
 * Okuma konumu. Anahtar, kitabın parmak izi: dosya taşınsa veya klasör yeniden
 * eklense de konum korunur. Parmak izi hesaplanamazsa "uri:<documentUri>".
 *
 * locator biçimi formata göre değişir:
 *  - PDF:  "pdf:<sayfa>:<sayfa içi oran 0..1>"
 *  - EPUB: Readium Locator JSON'u (4. aşama)
 */
@Entity(tableName = "reading_positions")
data class ReadingPositionEntity(
    @PrimaryKey val key: String,
    val locator: String,
    val progress: Float,
    val updatedAt: Long,
    val page: Int? = null,
    val pageCount: Int? = null,
)

/** Kullanıcının kelime defteri. Kitap silinse de kelime kalır (bookId yabancı anahtar değil). */
@Entity(
    tableName = "vocabulary",
    indices = [Index("normalized"), Index(value = ["uid"], unique = true)],
)
data class VocabularyEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Cihazlar arası eşitleme kimliği (UUID). */
    val uid: String,
    /** Kitapta seçildiği hâli. */
    val word: String,
    val normalized: String,
    /** Sözlükte eşleşen madde (running → run); bulunamadıysa null. */
    val headword: String?,
    /** Eklenirken bulunan anlamlar, " | " ile ayrılmış. */
    val translation: String?,
    val sentence: String,
    val bookId: Long?,
    val bookTitle: String?,
    val location: String?,
    val createdAt: Long,
    /** Son değişiklik; eşitlemede yenisi kazanır. */
    val updatedAt: Long,
    /** Silinen kelime eşitleme için işaretli tutulur. */
    val deleted: Boolean = false,
)

/**
 * Çalışma eklentisinin bir kelime için sakladığı ilerleme (bkz. vocabulary/StudyWords.kt). [VocabularyEntity] satırında
 * durmaz: bir kelimenin birden çok satırı olabilir, ayrıca eski sürümlü cihaz eşitlerken bilmediği sütunu silerdi.
 */
@Entity(tableName = "study_progress")
data class StudyProgressEntity(
    /** Kelimenin anahtarı: studyKey. */
    @PrimaryKey val word: String,
    /** Eklentinin kendi biçimi; ECReader okumaz. */
    val state: String,
    /** Öğrenilen kelimenin kitaplarda altı çizilmez. */
    val learned: Boolean,
    /** Son çalışma; eşitlemede yenisi kazanır. */
    val updatedAt: Long,
)

/**
 * Dosyası bu cihazdan silinen ya da klasörü kaldırılan kitap. Diğer cihazdaki kopyası silinmez, ama eşitleme onu
 * kendiliğinden geri getirmez.
 */
@Entity(tableName = "removed_books")
data class RemovedBookEntity(@PrimaryKey val bookKey: String)

/**
 * İçeriği bu cihazda değişen dosyanın eski ve yeni anahtarı (ör. yeni bölümleri inen roman). Diğer cihaz eski
 * kopyasını yenisiyle değiştirir; bu cihaz da eski kopyayı geri almaz.
 */
@Entity(tableName = "replaced_books")
data class ReplacedBookEntity(
    @PrimaryKey val oldKey: String,
    /** Her zaman en son içeriğin anahtarı. */
    val newKey: String,
)

/** Eşitleme için: parmak izine göre son açılma zamanı. */
data class OpenedBook(val fingerprint: String, val lastOpenedAt: Long)

/**
 * Yer imi, not veya vurgu. [bookKey] okuma konumuyla aynı anahtardır (parmak izi), böylece
 * dosya taşınsa ve başka cihazda açılsa da kitaba bağlı kalır.
 */
@Entity(
    tableName = "annotations",
    indices = [Index("bookKey"), Index(value = ["uid"], unique = true)],
)
data class AnnotationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uid: String,
    val bookKey: String,
    /** [AnnotationKind] sabitleri; vurguda rengi de söyler ([HighlightColor.kind]). */
    val kind: Int,
    /**
     * Okuma konumuyla aynı biçim: PDF "pdf:sayfa:oran", EPUB Readium Locator JSON. PDF'te metin seçilerek konan
     * notta ve vurguda oran, [quote]'un sayfa metninin neresinde başladığıdır.
     */
    val locator: String,
    /** 0..1; listede sıralama için. */
    val progress: Float,
    /** "Sayfa 12" veya bölüm adı. */
    val label: String?,
    /** Not ya da vurgu için seçilen metin (varsa). */
    val quote: String?,
    /** Kullanıcının notu (yer iminde null). */
    val note: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val deleted: Boolean = false,
    /** Kitap kütüphaneden çıkınca kaydın hangi kitaptan kaldığı bilinsin diye. */
    val bookTitle: String? = null,
)

object AnnotationKind {
    const val BOOKMARK = 0
    const val NOTE = 1
}

/**
 * Vurgu renkleri. Renk ayrı bir sütunda değil, kaydın türündedir: vurguyu bilmeyen eski sürüm (0.1.3 ve öncesi)
 * eşitlemede türü olduğu gibi geri yollar, renk kaybolmaz. Mavi yok; sesli okunan cümle mavidir.
 */
enum class HighlightColor(val kind: Int, @param:StringRes private val labelId: Int, val argb: Int) {
    YELLOW(2, R.string.highlight_yellow, 0xFFFFD54F.toInt()),
    GREEN(3, R.string.highlight_green, 0xFF81C784.toInt()),
    PINK(4, R.string.highlight_pink, 0xFFF06292.toInt()),
    PURPLE(5, R.string.highlight_purple, 0xFFBA68C8.toInt()),
    ;

    val label: String get() = string(labelId)
}

/** Vurguysa rengi; yer imi ve notta null. */
val AnnotationEntity.highlight: HighlightColor? get() = HighlightColor.entries.firstOrNull { it.kind == kind }

/** Metnin arkasındaki renk (ARGB); yer iminde null. */
val AnnotationEntity.tint: Int? get() = if (kind == AnnotationKind.NOTE) HighlightColor.YELLOW.argb else highlight?.argb
