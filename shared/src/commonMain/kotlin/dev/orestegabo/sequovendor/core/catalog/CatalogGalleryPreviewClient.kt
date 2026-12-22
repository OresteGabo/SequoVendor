package dev.orestegabo.sequovendor.core.catalog

import dev.orestegabo.sequovendor.core.network.NetworkConfig
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.accept
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.contentType
import io.ktor.utils.io.readRemaining
import kotlinx.io.readByteArray

/** Serves the exact public previews approved by the catalog, without a workspace bearer token. */
internal class CatalogGalleryPreviewClient(
    engine: HttpClientEngine? = null,
    private val catalogOrigin: String = NetworkConfig.BaseUrl,
) {
    private val configure: io.ktor.client.HttpClientConfig<*>.() -> Unit = {
        expectSuccess = true
        followRedirects = false
        install(HttpTimeout) {
            requestTimeoutMillis = 15_000
            connectTimeoutMillis = 8_000
        }
    }
    private val client = if (engine == null) HttpClient(configure) else HttpClient(engine, configure)

    suspend fun load(publicUrl: String): ByteArray? {
        val isCatalogPath = CatalogImagePath.matches(publicUrl)
        if (publicUrl.startsWith('/') && !isCatalogPath) return null
        val url = runCatching { Url(if (isCatalogPath) catalogOrigin.trimEnd('/') + publicUrl else publicUrl) }.getOrNull()
            ?: return null
        val isLocalCatalogImage = isCatalogPath && NetworkConfig.Environment == "LOCAL_FIXTURE" &&
            url.protocol == URLProtocol.HTTP && url.host in LocalCatalogHosts
        if ((url.protocol != URLProtocol.HTTPS && !isLocalCatalogImage) || url.host.isBlank() ||
            url.user != null || url.password != null
        ) return null
        return client.prepareGet(url) { accept(ContentType.Image.Any) }.execute { response ->
            val type = response.contentType()?.withoutParameters()
            if (type != ContentType.Image.JPEG && type != ContentType.Image.PNG && type != Webp) return@execute null
            val bytes = response.bodyAsChannel().readRemaining(MaxCatalogCameraPhotoBytes.toLong() + 1).readByteArray()
            bytes.takeIf { it.size in 1..MaxCatalogCameraPhotoBytes }
        }
    }

    fun close() = client.close()

    private companion object {
        val Webp = ContentType("image", "webp")
        val LocalCatalogHosts = setOf("localhost", "127.0.0.1", "10.0.2.2")
        const val CatalogId = "[A-Za-z0-9][A-Za-z0-9._:-]{0,127}"
        val CatalogImagePath = Regex(
            "/api/catalog/(products/$CatalogId/image|merchant-images/$CatalogId/(logo|cover)/$CatalogId|packaged-items/$CatalogId/images/$CatalogId)",
        )
    }
}
