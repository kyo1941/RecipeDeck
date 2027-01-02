package com.example.recipedeck.app

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.okio.OkioSerializer
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okio.BufferedSink
import okio.BufferedSource

internal class JsonFileSerializer<T>(private val serializer: KSerializer<T>, override val defaultValue: T) : OkioSerializer<T> {
    override suspend fun readFrom(source: BufferedSource): T = try {
        Json.decodeFromString(serializer, source.readUtf8())
    } catch (cause: SerializationException) {
        throw CorruptionException("ファイルの JSON を読み解けない", cause)
    }

    override suspend fun writeTo(t: T, sink: BufferedSink) {
        sink.writeUtf8(Json.encodeToString(serializer, t))
    }
}
