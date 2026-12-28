package com.example.data.model

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.FileExcelColor
import com.example.ui.theme.FileImageColor
import com.example.ui.theme.FilePdfColor
import com.example.ui.theme.FileSlidesColor
import com.example.ui.theme.FileTextColor
import com.example.ui.theme.FileWordColor
import com.example.ui.theme.SkyDayBottom
import com.example.ui.theme.SkyDayTop
import com.example.ui.theme.SkyEveningBottom
import com.example.ui.theme.SkyEveningTop
import com.example.ui.theme.SkyMorningBottom
import com.example.ui.theme.SkyMorningTop
import com.example.ui.theme.SkyNightBottom
import com.example.ui.theme.SkyNightTop
import java.time.LocalTime
import java.util.Locale

enum class DocumentType(
    val displayName: String,
    val badgeLabel: String,
    val accentColor: Color,
    val mimeTypes: Array<String>,
    val extensions: Set<String>
) {
    PDF(
        displayName = "PDF",
        badgeLabel = "PDF",
        accentColor = FilePdfColor,
        mimeTypes = arrayOf("application/pdf"),
        extensions = setOf("pdf")
    ),
    WORD(
        displayName = "Word",
        badgeLabel = "DOC",
        accentColor = FileWordColor,
        mimeTypes = arrayOf(
            "application/msword",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        ),
        extensions = setOf("doc", "docx", "docm", "dot", "rtf", "odt", "ott")
    ),
    EXCEL(
        displayName = "Excel",
        badgeLabel = "XLS",
        accentColor = FileExcelColor,
        mimeTypes = arrayOf(
            "application/vnd.ms-excel",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "text/csv"
        ),
        extensions = setOf("xls", "xlsx", "xlsm", "xlt", "csv", "tsv", "ods", "ots")
    ),
    SLIDES(
        displayName = "Slides",
        badgeLabel = "PPT",
        accentColor = FileSlidesColor,
        mimeTypes = arrayOf(
            "application/vnd.ms-powerpoint",
            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            "application/vnd.oasis.opendocument.presentation"
        ),
        extensions = setOf("ppt", "pptx", "pptm", "pps", "ppsx", "odp", "otp")
    ),
    IMAGE(
        displayName = "Images",
        badgeLabel = "IMG",
        accentColor = FileImageColor,
        mimeTypes = arrayOf("image/*"),
        extensions = setOf("jpg", "jpeg", "png", "webp", "bmp", "gif", "heic", "heif", "svg", "tiff", "tif")
    ),
    TEXT(
        displayName = "Text",
        badgeLabel = "TXT",
        accentColor = FileTextColor,
        mimeTypes = arrayOf("text/plain", "text/markdown"),
        extensions = setOf("txt", "md", "log", "json", "xml", "yaml", "yml")
    );

    companion object {
        fun fromMimeOrName(mimeType: String?, fileName: String): DocumentType {
            val mime = mimeType?.lowercase(Locale.ROOT).orEmpty()
            val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
            return when {
                mime == "application/pdf" || ext == "pdf" -> PDF
                mime.contains("presentation") || mime.contains("powerpoint") ||
                    ext in setOf("ppt", "pptx", "pptm", "pps", "ppsx", "odp", "otp") -> SLIDES
                mime.contains("word") || mime.contains("msword") ||
                    mime.contains("opendocument.text") || mime.contains("rtf") ||
                    ext in setOf("doc", "docx", "docm", "dot", "rtf", "odt", "ott") -> WORD
                mime.contains("spreadsheet") || mime.contains("excel") ||
                    mime == "text/csv" || mime == "text/tab-separated-values" ||
                    ext in setOf("xls", "xlsx", "xlsm", "xlt", "csv", "tsv", "ods", "ots") -> EXCEL
                mime.startsWith("image/") ||
                    ext in setOf("jpg", "jpeg", "png", "webp", "bmp", "gif", "heic", "heif", "svg", "tiff", "tif") -> IMAGE
                else -> TEXT
            }
        }
    }
}

enum class SortOption(val label: String) {
    DATE("Date"),
    NAME("Name"),
    SIZE("Size")
}

enum class SortDirection(val label: String) {
    DESC("Descending"),
    ASC("Ascending")
}

enum class ViewMode {
    LIST,
    GRID
}

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class ReaderPaperMode(val label: String) {
    MATCH_APP("Auto"),
    LIGHT("Light"),
    SEPIA("Sepia"),
    DARK("Dark"),
    OLED("OLED")
}

enum class GlassMode(val label: String) {
    FROSTED("Frosted"),
    CLEAR("Clear")
}

enum class MainTab(val route: String, val label: String) {
    HOME("home", "Home"),
    FILES("files", "Files"),
    FAVOURITES("favourites", "Favourites")
}

enum class SkyPeriod(
    val topColor: Color,
    val bottomColor: Color,
    val greeting: String,
    val showStars: Boolean
) {
    MORNING(SkyMorningTop, SkyMorningBottom, "Good morning", false),
    DAY(SkyDayTop, SkyDayBottom, "Good afternoon", false),
    EVENING(SkyEveningTop, SkyEveningBottom, "Good evening", false),
    NIGHT(SkyNightTop, SkyNightBottom, "Good night", true);

    companion object {
        fun current(hour: Int = LocalTime.now().hour): SkyPeriod = when (hour) {
            in 5..11 -> MORNING
            in 12..16 -> DAY
            in 17..20 -> EVENING
            else -> NIGHT
        }
    }
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "—"
    val kb = 1024.0
    val mb = kb * 1024.0
    val gb = mb * 1024.0
    return when {
        bytes < 1024L -> "$bytes B"
        bytes < (1024L * 1024L) -> String.format(Locale.US, "%.0f KB", bytes / kb)
        bytes < (1024L * 1024L * 1024L) -> String.format(Locale.US, "%.1f MB", bytes / mb)
        else -> String.format(Locale.US, "%.2f GB", bytes / gb)
    }
}

fun formatRelativeTime(timestampMs: Long, nowMs: Long = System.currentTimeMillis()): String {
    if (timestampMs <= 0L) return "Not opened yet"
    val diffMinutes = ((nowMs - timestampMs) / 60_000L).coerceAtLeast(0L)
    return when {
        diffMinutes < 1L -> "Just now"
        diffMinutes < 60L -> "${diffMinutes}m ago"
        diffMinutes < 60L * 24L -> "${diffMinutes / 60L}h ago"
        diffMinutes < 60L * 24L * 2L -> "Yesterday"
        diffMinutes < 60L * 24L * 7L -> "${diffMinutes / (60L * 24L)}d ago"
        else -> {
            val days = diffMinutes / (60L * 24L)
            if (days < 30L) "${days / 7L}w ago" else "${days / 30L}mo ago"
        }
    }
}
