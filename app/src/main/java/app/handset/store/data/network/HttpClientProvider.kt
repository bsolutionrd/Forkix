package app.handset.store.data.network

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.readRawBytes
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Resolves system DNS first; if an ISP or DNS blocker returns a sinkhole (0.0.0.0 / 127.0.0.1)
 * or fails (e.g., raw.githubusercontent.com throttling), resolves via Cloudflare/Google DoH JSON.
 */
object FallbackDns : Dns {
    private val cache = ConcurrentHashMap<String, Pair<Long, List<InetAddress>>>()

    fun clearCache() {
        cache.clear()
    }
    private val dohClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    override fun lookup(hostname: String): List<InetAddress> {
        val cached = cache[hostname]
        if (cached != null && System.currentTimeMillis() - cached.first < 60_000L) {
            return cached.second
        }

        val sys = runCatching { Dns.SYSTEM.lookup(hostname) }
            .getOrNull()
            ?.filterNot { it.isAnyLocalAddress || it.isLoopbackAddress }
        if (!sys.isNullOrEmpty()) {
            cache[hostname] = System.currentTimeMillis() to sys
            return sys
        }

        val endpoints = listOf(
            "https://1.1.1.1/dns-query?name=$hostname&type=A",
            "https://dns.google/resolve?name=$hostname&type=A",
        )
        for (url in endpoints) {
            val resolved = runCatching { queryDoh(url) }.getOrNull()
            if (!resolved.isNullOrEmpty()) {
                cache[hostname] = System.currentTimeMillis() to resolved
                return resolved
            }
        }
        throw UnknownHostException(hostname)
    }

    private fun queryDoh(url: String): List<InetAddress> {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/dns-json")
            .build()
        dohClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val body = resp.body?.string().orEmpty()
            val obj = HttpClientProvider.json.decodeFromString<kotlinx.serialization.json.JsonObject>(body)
            val answers = obj["Answer"]?.jsonArray ?: return emptyList()
            return answers.mapNotNull { el ->
                val o = el.jsonObject
                if (o["type"]?.jsonPrimitive?.content?.toIntOrNull() != 1) return@mapNotNull null
                val ip = o["data"]?.jsonPrimitive?.content ?: return@mapNotNull null
                runCatching { InetAddress.getByName(ip) }.getOrNull()
            }.filterNot { it.isAnyLocalAddress || it.isLoopbackAddress }
        }
    }
}

object HttpClientProvider {
    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    val imageOkHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(FallbackDns)
            .dispatcher(Dispatcher().apply {
                maxRequests = 64
                maxRequestsPerHost = 16
            })
            .connectionPool(ConnectionPool(16, 5, TimeUnit.MINUTES))
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    val client: HttpClient by lazy {
        HttpClient(OkHttp) {
            engine {
                config {
                    dns(FallbackDns)
                    dispatcher(Dispatcher().apply {
                        maxRequests = 48
                        maxRequestsPerHost = 12
                    })
                    connectionPool(ConnectionPool(12, 5, TimeUnit.MINUTES))
                    connectTimeout(10, TimeUnit.SECONDS)
                    readTimeout(25, TimeUnit.SECONDS)
                    retryOnConnectionFailure(true)
                    followRedirects(true)
                }
            }
            install(HttpTimeout) {
                requestTimeoutMillis = 30_000L
                connectTimeoutMillis = 10_000L
                socketTimeoutMillis = 25_000L
            }
        }
    }

    /**
     * Dedicated high-throughput OkHttp client for binary APK downloads:
     * supports concurrent range segments, long timeouts, and connection pooling.
     */
    val downloadOkHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(FallbackDns)
            .dispatcher(Dispatcher().apply {
                maxRequests = 24
                maxRequestsPerHost = 8
            })
            .connectionPool(ConnectionPool(12, 5, TimeUnit.MINUTES))
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .callTimeout(0, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    /**
     * Dedicated streaming client for APK binaries: no total wall-clock request cap so large
     * downloads over slower mobile/VPN links finish cleanly; stalls still time out after 60s of zero bytes.
     */
    val downloadClient: HttpClient by lazy {
        HttpClient(OkHttp) {
            engine {
                preconfigured = downloadOkHttpClient
            }
            install(HttpTimeout) {
                connectTimeoutMillis = 15_000L
                socketTimeoutMillis = 45_000L
            }
        }
    }

    /** Owned catalog first, upstream fallback second (see [CatalogSource]). */
    val DATA_MIRRORS: List<String> = CatalogSource.dataMirrors

    val MAIN_MIRRORS: List<String> = CatalogSource.mainMirrors

    suspend fun fetchWithFailover(mirrors: List<String>, relativePath: String): ByteArray {
        var lastError: Throwable? = null
        val clean = relativePath.trimStart('/')
        for (base in mirrors) {
            try {
                val resp = client.get(base + clean)
                if (resp.status.isSuccess()) {
                    return resp.readRawBytes()
                }
            } catch (t: Throwable) {
                lastError = t
            }
        }
        throw lastError ?: IllegalStateException("All mirrors failed for $relativePath")
    }

    suspend fun fetchAbsoluteText(url: String): String {
        val resp = client.get(url)
        if (!resp.status.isSuccess()) {
            error("HTTP ${resp.status.value} for $url")
        }
        return resp.readRawBytes().decodeToString()
    }

    suspend fun postJson(
        url: String,
        bodyJson: String,
        headers: Map<String, String> = emptyMap(),
    ) {
        val resp = client.post(url) {
            contentType(ContentType.Application.Json)
            headers.forEach { (k, v) ->
                if (v.isNotBlank()) header(k, v)
            }
            setBody(bodyJson)
        }
        if (!resp.status.isSuccess()) {
            error("HTTP ${resp.status.value}")
        }
    }
}
