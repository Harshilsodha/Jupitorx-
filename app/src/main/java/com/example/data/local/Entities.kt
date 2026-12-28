package com.example.data.local

import androidx.compose.runtime.Immutable
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.model.DocumentType

@Immutable
@Entity(
    tableName = "documents",
    indices = [Index(value = ["uriString"], unique = true)]
)
data class DocumentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val uriString: String,
    val displayName: String,
    val mimeType: String,
    val fileType: String, // DocumentType.name
    val sizeBytes: Long,
    val dateAdded: Long,
    val lastOpenedAt: Long = 0L,
    val lastPage: Int = 1,
    val totalPages: Int = 1,
    val isFavourite: Boolean = false,
    val isRecent: Boolean = true,
    val isSample: Boolean = false,
    val folderId: Long? = null,
    val folderName: String? = null
) {
    val documentType: DocumentType
        get() = runCatching { DocumentType.valueOf(fileType) }.getOrDefault(DocumentType.TEXT)

    val progressFraction: Float
        get() = if (totalPages <= 1) {
            if (lastOpenedAt > 0L) 1f else 0f
        } else {
            (lastPage.toFloat() / totalPages.toFloat()).coerceIn(0f, 1f)
        }
}

@Immutable
@Entity(
    tableName = "added_folders",
    indices = [Index(value = ["uriString"], unique = true)]
)
data class FolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val uriString: String,
    val displayName: String,
    val dateAdded: Long,
    val fileCount: Int = 0,
    val lastSyncedAt: Long = 0L
)

@Immutable
@Entity(tableName = "recent_searches")
data class SearchHistoryEntity(
    @PrimaryKey val query: String,
    val timestamp: Long
)

@Immutable
@Entity(
    tableName = "bookmarks",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["documentId", "pageNumber"])]
)
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val documentId: Long,
    val pageNumber: Int,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Immutable
@Entity(
    tableName = "collections",
    indices = [Index(value = ["name"], unique = true)]
)
data class CollectionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val accentHex: String = "#2563EB",
    val dateCreated: Long = System.currentTimeMillis()
)

@Immutable
@Entity(
    tableName = "document_collections",
    primaryKeys = ["documentId", "collectionId"],
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = CollectionEntity::class,
            parentColumns = ["id"],
            childColumns = ["collectionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["collectionId"])]
)
data class DocumentCollectionCrossRef(
    val documentId: Long,
    val collectionId: Long
)
