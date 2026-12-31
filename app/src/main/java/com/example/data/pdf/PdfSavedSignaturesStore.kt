package com.example.data.pdf

import android.content.Context
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Durable offline storage for user signatures created via Draw or Gallery import.
 * Saves transparent PNGs inside `filesDir/saved_signatures` so Android never purges them
 * when clearing cache, and orders them newest-first automatically without an external index.
 */
object PdfSavedSignaturesStore {

    private const val DIR_NAME = "saved_signatures"
    private const val MAX_SAVED_SIGNATURES = 24

    private fun storeDir(context: Context): File =
        File(context.filesDir, DIR_NAME).apply { mkdirs() }

    /**
     * Copies a newly created signature PNG into durable app storage if it isn't already there,
     * keeping the in-memory bitmap cache warm for instant reuse across PDFs and pages.
     */
    suspend fun persistSignature(
        context: Context,
        asset: SignatureAsset,
        sourceTag: String = "sig"
    ): SignatureAsset = withContext(Dispatchers.IO) {
        val dir = storeDir(context)
        val src = asset.pngFile
        if (!src.exists()) return@withContext asset

        val alreadyStored = runCatching {
            src.canonicalPath.startsWith(dir.canonicalPath)
        }.getOrDefault(false)
        if (alreadyStored) return@withContext asset

        val safeTag = sourceTag.lowercase().filter { it.isLetterOrDigit() }.ifBlank { "sig" }
        val destFile = File(dir, "saved_${safeTag}_${System.currentTimeMillis()}_${(100..999).random()}.png")
        val copied = runCatching {
            src.copyTo(destFile, overwrite = true)
            destFile
        }.getOrElse {
            return@withContext asset
        }

        // Warm cache under the durable file path so opening the signature never re-decodes immediately
        PdfSignBitmapHelper.getCachedBitmap(src.absolutePath)?.let { bmp ->
            PdfSignBitmapHelper.putCachedBitmap(copied.absolutePath, bmp)
        }

        pruneOldSignatures(dir)

        SignatureAsset(
            id = copied.nameWithoutExtension,
            pngFile = copied,
            widthPx = asset.widthPx,
            heightPx = asset.heightPx
        )
    }

    /**
     * Loads all saved signature assets newest-first using bounds-only header reads.
     */
    suspend fun loadSavedSignatures(context: Context): List<SignatureAsset> = withContext(Dispatchers.IO) {
        val dir = storeDir(context)
        val files = dir.listFiles { file ->
            file.isFile && file.name.endsWith(".png", ignoreCase = true) && file.length() > 0L
        }?.sortedByDescending { it.lastModified() }.orEmpty()

        val result = ArrayList<SignatureAsset>(files.size)
        for (file in files) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                result.add(
                    SignatureAsset(
                        id = file.nameWithoutExtension,
                        pngFile = file,
                        widthPx = bounds.outWidth,
                        heightPx = bounds.outHeight
                    )
                )
            }
        }
        result
    }

    /**
     * Permanently deletes a saved signature PNG from durable storage and evicts it from RAM cache.
     */
    suspend fun deleteSignature(asset: SignatureAsset): Boolean = withContext(Dispatchers.IO) {
        val deleted = runCatching { asset.pngFile.delete() }.getOrDefault(false)
        PdfSignBitmapHelper.removeCachedBitmap(asset.pngFile.absolutePath)
        deleted
    }

    private fun pruneOldSignatures(dir: File) {
        val files = dir.listFiles { file ->
            file.isFile && file.name.endsWith(".png", ignoreCase = true)
        }?.sortedByDescending { it.lastModified() }.orEmpty()
        if (files.size > MAX_SAVED_SIGNATURES) {
            files.drop(MAX_SAVED_SIGNATURES).forEach { old ->
                PdfSignBitmapHelper.removeCachedBitmap(old.absolutePath)
                runCatching { old.delete() }
            }
        }
    }
}
