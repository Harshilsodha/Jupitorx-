package com.example

import android.app.Application
import android.content.ComponentCallbacks2
import com.example.data.local.JupitorxDatabase
import com.example.data.pdf.PdfThumbnailRenderer
import com.example.data.reader.MemoryTrimRegistry
import com.example.data.repository.DocumentRepository
import com.example.data.repository.PreferencesRepository
import com.example.data.saf.SafHelper

class AppContainer(application: Application) {
    val database: JupitorxDatabase by lazy { JupitorxDatabase.getInstance(application) }
    val safHelper: SafHelper by lazy { SafHelper(application) }
    val preferencesRepository: PreferencesRepository by lazy { PreferencesRepository(application) }
    val documentRepository: DocumentRepository by lazy {
        DocumentRepository(
            dao = database.documentDao(),
            safHelper = safHelper,
            preferencesRepository = preferencesRepository
        )
    }
}

class JupitorxApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        CrashReporter.install(this)
        container = AppContainer(this)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        ) {
            PdfThumbnailRenderer.clearCache()
            MemoryTrimRegistry.dispatchTrim(level)
        }
    }
}
