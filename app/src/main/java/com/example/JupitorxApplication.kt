package com.example

import android.app.Application
import com.example.data.local.JupitorxDatabase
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
        container = AppContainer(this)
    }
}
