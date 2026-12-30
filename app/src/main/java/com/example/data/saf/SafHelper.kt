package com.example.data.saf

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.example.data.model.DocumentType
import java.io.File
import java.io.InputStream
import java.security.MessageDigest

sealed class CopyResult {
    data class Success(val uri: Uri, val sizeBytes: Long) : CopyResult()
    data object TooLarge : CopyResult()
    data object Unreadable : CopyResult()
}

data class SafFileMetadata(
    val uri: Uri,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val fileType: DocumentType
)

class SafHelper(private val context: Context) {

    fun takePersistableReadPermission(uri: Uri): Boolean {
        return runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(uri, flags)
            true
        }.getOrDefault(false)
    }

    fun hasPersistedReadPermission(uri: Uri): Boolean {
        if (uri.scheme.equals("file", ignoreCase = true)) return true
        return runCatching {
            context.contentResolver.persistedUriPermissions.any {
                it.uri == uri && it.isReadPermission
            }
        }.getOrDefault(false)
    }

    fun isLocalFileReadable(uriString: String): Boolean {
        val uri = Uri.parse(uriString)
        if (!uri.scheme.equals("file", ignoreCase = true)) return false
        val path = uri.path ?: return false
        return runCatching {
            val file = File(path)
            file.exists() && file.canRead() && file.length() > 0L
        }.getOrDefault(false)
    }

    fun isUriReadable(uri: Uri): Boolean {
        if (uri.scheme.equals("file", ignoreCase = true)) {
            val path = uri.path ?: return false
            return runCatching {
                val f = File(path)
                f.exists() && f.canRead() && f.length() > 0L
            }.getOrDefault(false)
        }
        return runCatching {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { true }
                ?: context.contentResolver.openInputStream(uri)?.use { true }
                ?: false
        }.getOrDefault(false)
    }

    fun isUriDurableAndReadable(uriString: String): Boolean {
        if (uriString.isBlank()) return false
        val uri = Uri.parse(uriString)
        return when {
            uri.scheme.equals("file", ignoreCase = true) -> isLocalFileReadable(uriString)
            uri.scheme.equals("content", ignoreCase = true) ->
                hasPersistedReadPermission(uri) && isUriReadable(uri)
            else -> false
        }
    }

    private fun openStreamWithFallback(uri: Uri): InputStream? {
        runCatching { context.contentResolver.openInputStream(uri) }
            .getOrNull()
            ?.let { return it }
        return runCatching {
            val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return@runCatching null
            ParcelFileDescriptor.AutoCloseInputStream(pfd)
        }.getOrNull()
    }

    private fun ensureExtension(safeName: String, mimeType: String?): String {
        val existingExt = safeName.substringAfterLast('.', "")
        if (existingExt.isNotBlank() && existingExt.length in 2..6 && existingExt != safeName) {
            return safeName
        }
        val guessedExt = when (mimeType?.lowercase()) {
            "application/pdf" -> "pdf"
            "application/msword" -> "doc"
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document" -> "docx"
            "application/vnd.ms-excel" -> "xls"
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" -> "xlsx"
            "application/vnd.ms-powerpoint" -> "ppt"
            "application/vnd.openxmlformats-officedocument.presentationml.presentation" -> "pptx"
            "application/rtf", "text/rtf" -> "rtf"
            "text/markdown", "text/x-markdown" -> "md"
            "text/csv" -> "csv"
            "text/tab-separated-values" -> "tsv"
            "application/vnd.oasis.opendocument.text" -> "odt"
            "application/vnd.oasis.opendocument.spreadsheet" -> "ods"
            "application/vnd.oasis.opendocument.presentation" -> "odp"
            "image/png" -> "png"
            "image/jpeg" -> "jpg"
            "image/webp" -> "webp"
            "image/gif" -> "gif"
            "text/plain" -> "txt"
            else -> ""
        }
        return if (guessedExt.isNotEmpty()) "$safeName.$guessedExt" else safeName
    }

    /**
     * Copies a temporary content URI (e.g., from WhatsApp/Gmail ACTION_VIEW where persistable
     * grants are not allowed) into app-private storage so Recent and Favourite files still open
     * after restarting the app.
     */
    fun copyToPrivateStorageDetailed(
        uri: Uri,
        displayName: String,
        mimeType: String? = null,
        maxBytes: Long = 100L * 1024L * 1024L
    ): CopyResult {
        val dir = runCatching {
            File(context.filesDir, "imported_docs").apply { mkdirs() }
        }.getOrNull() ?: return CopyResult.Unreadable

        val cleaned = displayName
            .replace(Regex("[^a-zA-Z0-9._\\-\\u0A80-\\u0AFF\\u0900-\\u097F]"), "_")
            .trim('.', '_', ' ')
            .takeLast(80)
            .ifBlank { "document" }
        val safeName = ensureExtension(cleaned, mimeType)

        val tmp = runCatching {
            File.createTempFile("imp_", ".tmp", dir)
        }.getOrNull() ?: return CopyResult.Unreadable

        return try {
            var total = 0L
            val digest = MessageDigest.getInstance("SHA-256")
            val input = openStreamWithFallback(uri) ?: run {
                tmp.delete()
                return CopyResult.Unreadable
            }
            input.use { stream ->
                tmp.outputStream().use { output ->
                    val buf = ByteArray(32 * 1024)
                    while (true) {
                        val n = stream.read(buf)
                        if (n <= 0) break
                        total += n
                        if (total > maxBytes) {
                            tmp.delete()
                            return CopyResult.TooLarge
                        }
                        digest.update(buf, 0, n)
                        output.write(buf, 0, n)
                    }
                }
            }
            if (total <= 0L) {
                tmp.delete()
                return CopyResult.Unreadable
            }

            val contentHash = digest.digest()
                .take(8)
                .joinToString("") { "%02x".format(it) }
            val target = File(dir, "${contentHash}_$safeName")

            if (target.exists() && target.length() == total) {
                tmp.delete()
                return CopyResult.Success(Uri.fromFile(target), target.length())
            }

            val existingByHash = dir.listFiles()?.firstOrNull { f ->
                f.isFile &&
                    !f.name.endsWith(".tmp") &&
                    f.name.startsWith("${contentHash}_") &&
                    f.length() == total
            }
            if (existingByHash != null) {
                tmp.delete()
                return CopyResult.Success(Uri.fromFile(existingByHash), existingByHash.length())
            }

            // Also check for identical legacy URI-hashed copies of the exact same size and content.
            val fullHashHex = contentHash
            val legacyMatch = dir.listFiles()?.firstOrNull { f ->
                f.isFile &&
                    !f.name.endsWith(".tmp") &&
                    f != tmp &&
                    f.length() == total &&
                    sha256Prefix8(f) == fullHashHex
            }
            if (legacyMatch != null) {
                tmp.delete()
                return CopyResult.Success(Uri.fromFile(legacyMatch), legacyMatch.length())
            }

            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            CopyResult.Success(Uri.fromFile(target), total)
        } catch (_: Throwable) {
            tmp.delete()
            CopyResult.Unreadable
        }
    }

    private fun sha256Prefix8(file: File): String? {
        return runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buf = ByteArray(32 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    digest.update(buf, 0, n)
                }
            }
            digest.digest().take(8).joinToString("") { "%02x".format(it) }
        }.getOrNull()
    }

    private fun sha256Full(file: File): String? {
        return runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buf = ByteArray(32 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    digest.update(buf, 0, n)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }.getOrNull()
    }

    fun copyToPrivateStorage(uri: Uri, displayName: String, maxBytes: Long = 100L * 1024L * 1024L): Uri? {
        return (copyToPrivateStorageDetailed(uri, displayName, maxBytes = maxBytes) as? CopyResult.Success)?.uri
    }

    fun releasePersistableReadPermission(uriString: String) {
        runCatching {
            val uri = Uri.parse(uriString)
            if (uri.scheme.equals("content", ignoreCase = true)) {
                context.contentResolver.releasePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
    }

    fun deletePrivateCopyIfOwned(uriString: String) {
        runCatching {
            val uri = Uri.parse(uriString)
            if (uri.scheme.equals("file", ignoreCase = true)) {
                val path = uri.path ?: return
                val ownedDir = File(context.filesDir, "imported_docs").canonicalFile
                val target = File(path).canonicalFile
                if (target.path.startsWith(ownedDir.path + File.separator) && target.exists()) {
                    target.delete()
                }
            }
        }
    }

    data class StorageUsageStats(
        val privateCopiesBytes: Long,
        val privateCopiesCount: Int,
        val tempCacheBytes: Long
    )

    data class DuplicatePrivateCopy(
        val duplicateUriStrings: List<String>,
        val duplicateFile: File,
        val keeperUriString: String
    )

    private fun dirSizeBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    private val tempCacheDirNames = listOf(
        "viewer_docs",
        "pdf_cache",
        "pdf_tools_tmp",
        "pdf_thumb_tmp",
        "pdf_search_tmp",
        "doc_cache",
        "thumbs"
    )

    fun getStorageUsageStats(): StorageUsageStats {
        val importedDir = File(context.filesDir, "imported_docs")
        val importedFiles = importedDir.listFiles()
            ?.filter { it.isFile && !it.name.endsWith(".tmp") }
            .orEmpty()
        val leftoverTmpBytes = importedDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".tmp") }
            ?.sumOf { it.length() } ?: 0L
        val cacheBytes = tempCacheDirNames.sumOf { dirSizeBytes(File(context.cacheDir, it)) } +
            leftoverTmpBytes
        return StorageUsageStats(
            privateCopiesBytes = importedFiles.sumOf { it.length() },
            privateCopiesCount = importedFiles.size,
            tempCacheBytes = cacheBytes
        )
    }

    fun clearTempViewerCache(): Long {
        var freed = 0L
        tempCacheDirNames.forEach { name ->
            val dir = File(context.cacheDir, name)
            if (dir.exists()) {
                dir.walkBottomUp().forEach { f ->
                    if (f != dir && f.isFile) {
                        val len = f.length()
                        if (f.delete()) freed += len
                    } else if (f != dir && f.isDirectory) {
                        f.delete()
                    }
                }
            }
        }
        val staleCutoff = System.currentTimeMillis() - 5L * 60L * 1000L
        File(context.filesDir, "imported_docs").listFiles()?.forEach { f ->
            if (f.isFile && f.name.endsWith(".tmp") && f.lastModified() < staleCutoff) {
                val len = f.length()
                if (f.delete()) freed += len
            }
        }
        return freed
    }

    fun cleanOrphanedPrivateCopies(referencedUriStrings: Set<String>): Int {
        val ownedDir = File(context.filesDir, "imported_docs")
        if (!ownedDir.exists()) return 0
        val staleCutoff = System.currentTimeMillis() - 5L * 60L * 1000L
        val referencedPaths = referencedUriStrings.mapNotNull { str ->
            val u = Uri.parse(str)
            if (u.scheme.equals("file", ignoreCase = true)) {
                u.path?.let { runCatching { File(it).canonicalPath }.getOrNull() }
            } else {
                null
            }
        }.toSet()
        var removed = 0
        ownedDir.listFiles()?.forEach { f ->
            if (!f.isFile) return@forEach
            val isStaleTmp = f.name.endsWith(".tmp") && f.lastModified() < staleCutoff
            val isOrphan = !f.name.endsWith(".tmp") &&
                runCatching { f.canonicalPath }.getOrNull() !in referencedPaths
            if ((isStaleTmp || isOrphan) && f.delete()) {
                removed++
            }
        }
        return removed
    }

    /**
     * Groups referenced app-private copies by exact byte length and SHA-256 content hash so
     * legacy URI-hashed duplicates can be safely merged without losing any document record.
     */
    fun findDuplicatePrivateCopies(referencedUriStrings: Set<String>): List<DuplicatePrivateCopy> {
        val ownedDir = File(context.filesDir, "imported_docs")
        if (!ownedDir.exists()) return emptyList()
        val ownedDirCanonical = runCatching { ownedDir.canonicalPath }.getOrNull() ?: return emptyList()

        val urisByCanonicalPath = mutableMapOf<String, MutableList<String>>()
        for (str in referencedUriStrings) {
            val u = Uri.parse(str)
            if (!u.scheme.equals("file", ignoreCase = true)) continue
            val path = u.path ?: continue
            val canonical = runCatching { File(path).canonicalPath }.getOrNull() ?: continue
            if (canonical.startsWith(ownedDirCanonical + File.separator)) {
                urisByCanonicalPath.getOrPut(canonical) { mutableListOf() }.add(str)
            }
        }

        val activeFiles = ownedDir.listFiles()
            ?.filter { f ->
                f.isFile &&
                    !f.name.endsWith(".tmp") &&
                    (runCatching { f.canonicalPath }.getOrNull() in urisByCanonicalPath)
            }
            .orEmpty()

        val duplicates = mutableListOf<DuplicatePrivateCopy>()
        activeFiles.groupBy { it.length() }.values.forEach { sameSizeGroup ->
            if (sameSizeGroup.size < 2) return@forEach
            val byHash = sameSizeGroup.mapNotNull { file ->
                sha256Full(file)?.let { hash -> hash to file }
            }.groupBy({ it.first }, { it.second })

            byHash.forEach { (fullHash, identicalFiles) ->
                if (identicalFiles.size < 2) return@forEach
                val prefix16 = fullHash.take(16)
                val keeper = identicalFiles.sortedWith(
                    compareByDescending<File> { it.name.startsWith("${prefix16}_") }
                        .thenBy { it.lastModified() }
                        .thenBy { it.name }
                ).first()
                val keeperPath = runCatching { keeper.canonicalPath }.getOrNull() ?: return@forEach
                val keeperUri = urisByCanonicalPath[keeperPath]?.firstOrNull() ?: Uri.fromFile(keeper).toString()

                identicalFiles.forEach { candidate ->
                    if (candidate == keeper) return@forEach
                    val dupPath = runCatching { candidate.canonicalPath }.getOrNull() ?: return@forEach
                    val dupUris = urisByCanonicalPath[dupPath].orEmpty()
                    duplicates.add(
                        DuplicatePrivateCopy(
                            duplicateUriStrings = dupUris,
                            duplicateFile = candidate,
                            keeperUriString = keeperUri
                        )
                    )
                }
            }
        }
        return duplicates
    }

    private fun resolveExternalUri(uriString: String): Uri? {
        val raw = Uri.parse(uriString)
        return if (raw.scheme.equals("file", ignoreCase = true)) {
            val file = raw.path?.let(::File) ?: return null
            if (!file.exists()) return null
            runCatching {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }.getOrNull()
        } else {
            raw
        }
    }

    fun readFileMetadata(uri: Uri): SafFileMetadata? {
        val resolver = context.contentResolver
        var name = uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "Untitled document"
        var size = 0L

        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                            cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { name = it }
                        }
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            size = cursor.getLong(sizeIdx).coerceAtLeast(0L)
                        }
                    }
                }
        }

        if (size <= 0L) {
            size = runCatching {
                resolver.openFileDescriptor(uri, "r")?.use { it.statSize.coerceAtLeast(0L) } ?: 0L
            }.getOrDefault(0L)
        }

        val mime = runCatching { resolver.getType(uri) }.getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: guessMimeFromName(name)

        return SafFileMetadata(
            uri = uri,
            displayName = name,
            mimeType = mime,
            sizeBytes = size,
            fileType = DocumentType.fromMimeOrName(mime, name)
        )
    }

    fun readFolderName(treeUri: Uri): String {
        return runCatching {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            context.contentResolver.query(
                docUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    if (idx >= 0 && !cursor.isNull(idx)) {
                        return@runCatching cursor.getString(idx)
                    }
                }
            }
            docId.substringAfterLast(':').substringAfterLast('/').ifBlank { "Folder" }
        }.getOrDefault("Folder")
    }

    fun listSupportedFilesInFolder(treeUri: Uri, maxDepth: Int = 2): List<SafFileMetadata> {
        val results = mutableListOf<SafFileMetadata>()
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return emptyList()
        scanFolderRecursive(treeUri, rootDocId, 0, maxDepth, results)
        return results
    }

    private fun scanFolderRecursive(
        treeUri: Uri,
        parentDocId: String,
        depth: Int,
        maxDepth: Int,
        out: MutableList<SafFileMetadata>
    ) {
        if (depth > maxDepth || out.size >= 200) return
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE
        )

        runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)

                while (cursor.moveToNext() && out.size < 200) {
                    val docId = if (idIdx >= 0) cursor.getString(idIdx) else continue
                    val name = if (nameIdx >= 0 && !cursor.isNull(nameIdx)) cursor.getString(nameIdx) else "Untitled"
                    val mime = if (mimeIdx >= 0 && !cursor.isNull(mimeIdx)) cursor.getString(mimeIdx) else ""
                    val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L

                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        scanFolderRecursive(treeUri, docId, depth + 1, maxDepth, out)
                    } else if (isSupportedDocument(mime, name)) {
                        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                        out.add(
                            SafFileMetadata(
                                uri = docUri,
                                displayName = name,
                                mimeType = mime.ifBlank { guessMimeFromName(name) },
                                sizeBytes = size,
                                fileType = DocumentType.fromMimeOrName(mime, name)
                            )
                        )
                    }
                }
            }
        }
    }

    fun isSupportedDocument(mimeType: String?, fileName: String): Boolean {
        val mime = mimeType?.lowercase().orEmpty()
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val supportedExts = setOf(
            "pdf", "doc", "docx", "docm", "dot",
            "xls", "xlsx", "xlsm", "xlt", "csv", "tsv",
            "ppt", "pptx", "pptm", "pps", "ppsx",
            "txt", "md", "log", "json", "xml", "rtf",
            "odt", "ott", "ods", "ots", "odp", "otp",
            "jpg", "jpeg", "png", "webp", "bmp", "gif", "heic", "heif", "svg", "tiff", "tif"
        )
        return mime == "application/pdf" ||
            mime.contains("word") ||
            mime.contains("msword") ||
            mime.contains("spreadsheet") ||
            mime.contains("excel") ||
            mime.contains("presentation") ||
            mime.contains("powerpoint") ||
            mime.contains("opendocument") ||
            mime.contains("rtf") ||
            mime.startsWith("text/") ||
            mime.startsWith("image/") ||
            ext in supportedExts
    }

    fun shareDocument(uriString: String, displayName: String, mimeType: String) {
        val shareUri = resolveExternalUri(uriString) ?: return
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType.ifBlank { guessMimeFromName(displayName) }
            putExtra(Intent.EXTRA_STREAM, shareUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Share $displayName").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(chooser) }
    }

    fun openWithAnotherApp(uriString: String, displayName: String, mimeType: String): Boolean {
        val targetUri = resolveExternalUri(uriString) ?: return false
        val resolvedMime = mimeType.takeIf { it.isNotBlank() && it != "application/octet-stream" }
            ?: guessMimeFromName(displayName)
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(targetUri, resolvedMime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(viewIntent, "Open $displayName with").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return try {
            context.startActivity(chooser)
            true
        } catch (_: android.content.ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    private fun guessMimeFromName(name: String): String {
        return when (name.substringAfterLast('.', "").lowercase()) {
            "pdf" -> "application/pdf"
            "doc", "dot" -> "application/msword"
            "docx", "docm" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "xls", "xlt" -> "application/vnd.ms-excel"
            "xlsx", "xlsm" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            "ppt", "pps" -> "application/vnd.ms-powerpoint"
            "pptx", "pptm", "ppsx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            "rtf" -> "application/rtf"
            "md", "markdown" -> "text/markdown"
            "csv" -> "text/csv"
            "tsv" -> "text/tab-separated-values"
            "odt", "ott" -> "application/vnd.oasis.opendocument.text"
            "ods", "ots" -> "application/vnd.oasis.opendocument.spreadsheet"
            "odp", "otp" -> "application/vnd.oasis.opendocument.presentation"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "bmp" -> "image/bmp"
            "heic", "heif" -> "image/heic"
            "svg" -> "image/svg+xml"
            else -> "text/plain"
        }
    }

    companion object {
        val SUPPORTED_PICKER_MIME_TYPES = arrayOf(
            "application/pdf",
            "application/msword",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.ms-excel",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/vnd.ms-powerpoint",
            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            "application/rtf",
            "text/rtf",
            "text/plain",
            "text/markdown",
            "text/x-markdown",
            "text/csv",
            "text/tab-separated-values",
            "application/vnd.oasis.opendocument.text",
            "application/vnd.oasis.opendocument.spreadsheet",
            "application/vnd.oasis.opendocument.presentation",
            "image/*",
            "application/octet-stream"
        )
    }
}
