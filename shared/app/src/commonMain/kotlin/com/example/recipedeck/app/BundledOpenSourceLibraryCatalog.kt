package com.example.recipedeck.app

import com.example.recipedeck.app.resources.Res
import com.example.recipedeck.ui.settings.OpenSourceLibrary
import com.example.recipedeck.ui.settings.OpenSourceLibraryCatalog
import com.example.recipedeck.ui.settings.OpenSourceLicense
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 一覧はビルドのときに依存関係から作られ、両 OS の分が1つのファイルに入る。
 * iOS だけに入るライブラリを見分ける名前は書かれず、共通のコードから見えるものとして `metadata` が付く。
 */
class BundledOpenSourceLibraryCatalog(private val target: String) : OpenSourceLibraryCatalog {
    override suspend fun libraries(): List<OpenSourceLibrary> = withContext(Dispatchers.Default) {
        val bundled = json.decodeFromString<BundledLibraries>(Res.readBytes("files/open_source_libraries.json").decodeToString())
        bundled.libraries.filter { target in it.targets }.map { it.toOpenSourceLibrary(bundled.licenses) }
    }

    companion object {
        const val ANDROID = "android"
        const val IOS = "metadata"

        private val json = Json { ignoreUnknownKeys = true }
    }
}

@Serializable
private data class BundledLibraries(val libraries: List<BundledLibrary>, val licenses: Map<String, BundledLicense>)

@Serializable
private data class BundledLibrary(
    val uniqueId: String,
    val name: String,
    val artifactVersion: String? = null,
    val licenses: List<String>,
    val targets: List<String>,
)

@Serializable
private data class BundledLicense(val name: String, val content: String)

private fun BundledLibrary.toOpenSourceLibrary(bundledLicenses: Map<String, BundledLicense>) = OpenSourceLibrary(
    id = uniqueId,
    name = name,
    version = artifactVersion,
    licenses = licenses.map { bundledLicenses.getValue(it) }.map { OpenSourceLicense(it.name, it.content) }.toImmutableList(),
)
