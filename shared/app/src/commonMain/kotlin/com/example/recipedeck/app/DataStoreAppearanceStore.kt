package com.example.recipedeck.app

import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.core.okio.OkioStorage
import co.touchlab.kermit.Logger
import com.example.recipedeck.ui.settings.Appearance
import com.example.recipedeck.ui.settings.AppearanceStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import okio.FileSystem
import okio.IOException
import okio.Path.Companion.toPath

const val APPEARANCE_FILE_NAME = "appearance.json"

class DataStoreAppearanceStore(filePath: String) : AppearanceStore {
    private val dataStore: DataStore<Appearance> = DataStoreFactory.create(
        storage = OkioStorage(FileSystem.SYSTEM, JsonFileSerializer(Appearance.serializer(), Appearance.FOLLOW_DEVICE)) { filePath.toPath() },
        corruptionHandler = ReplaceFileCorruptionHandler { cause ->
            logger.e(cause) { "外観のファイルが壊れていたので、端末に合わせる形に戻した" }
            Appearance.FOLLOW_DEVICE
        },
    )

    override val appearance: Flow<Appearance> = dataStore.data.catch { cause ->
        if (cause !is IOException) throw cause
        logger.e(cause) { "外観を読めなかった" }
        emit(Appearance.FOLLOW_DEVICE)
    }

    override suspend fun save(appearance: Appearance): Boolean = try {
        dataStore.updateData { appearance }
        true
    } catch (cause: IOException) {
        logger.e(cause) { "外観を書けなかった" }
        false
    }

    private companion object {
        val logger = Logger.withTag("DataStoreAppearanceStore")
    }
}
