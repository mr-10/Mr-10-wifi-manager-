package com.example.network

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.CookieManager
import com.example.data.AuthType
import com.example.data.CapturedSession
import com.example.data.ControlButtonConfig
import com.example.data.HttpExecutionResult
import com.example.data.HttpMethod
import com.example.data.RouterProfile
import com.example.data.SavedCredentials
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * Executes all router API calls exclusively via OkHttp, reusing WebView CookieManager cookies
 * and captured session tokens without WebView JavaScript or browser CORS limitations.
 */
class RouterHttpClient {

    @SuppressLint("CustomX509TrustManager", "TrustAllX509TrustManager")
    private val localTrustManager = object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }

    private fun buildClient(timeoutSeconds: Int, allowLocalSelfSigned: Boolean, host: String): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(timeoutSeconds.toLong(), TimeUnit.SECONDS)
            .readTimeout(timeoutSeconds.toLong(), TimeUnit.SECONDS)
            .writeTimeout(timeoutSeconds.toLong(), TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)

        if (allowLocalSelfSigned && LocalNetworkPolicy.isLocalRouterHost(host)) {
            runCatching {
                val sslContext = SSLContext.getInstance("TLS")
                sslContext.init(null, arrayOf<TrustManager>(localTrustManager), SecureRandom())
                builder.sslSocketFactory(sslContext.socketFactory, localTrustManager)
                builder.hostnameVerifier(HostnameVerifier { hostname, _ ->
                    LocalNetworkPolicy.isLocalRouterHost(hostname)
                })
            }
        }
        return builder.build()
    }

    suspend fun executeButton(
        button: ControlButtonConfig,
        profile: RouterProfile,
        detectedGatewayBaseUrl: String?,
        session: CapturedSession,
        credentials: SavedCredentials
    ): HttpExecutionResult = withContext(Dispatchers.IO) {
        val resolvedUrl = LocalNetworkPolicy.resolveEndpointUrl(
            rawEndpoint = button.endpoint,
            profileBaseUrl = profile.baseUrl,
            detectedGatewayBaseUrl = detectedGatewayBaseUrl,
            bindDetectedGateway = profile.bindDetectedGateway,
            sessionToken = session.token.ifBlank { profile.sessionToken }
        )

        val uri = runCatching { Uri.parse(resolvedUrl) }.getOrNull()
        val host = uri?.host.orEmpty()

        if (!LocalNetworkPolicy.isUrlAllowedForRouterTraffic(resolvedUrl)) {
            return@withContext HttpExecutionResult(
                success = false,
                statusCode = 0,
                durationMs = 0,
                endpointUsed = resolvedUrl,
                responseBody = "",
                errorMessage = "Blocked non-local host '$host'. Only localhost, mwlogin.net, 10.*, 172.16-31.*, and 192.168.* are allowed."
            )
        }

        val startMs = System.currentTimeMillis()
        val client = buildClient(
            timeoutSeconds = button.timeoutSeconds.coerceIn(2, 60),
            allowLocalSelfSigned = profile.allowSelfSignedLocalHttps,
            host = host
        )

        val requestBuilder = Request.Builder().url(resolvedUrl)
        button.headers.forEach { (k, v) ->
            if (k.isNotBlank()) {
                requestBuilder.header(k.trim(), v)
            }
        }

        // Attach Auth
        when (button.authType) {
            AuthType.NONE -> Unit
            AuthType.COOKIE -> {
                val cookieHeader = collectMergedCookies(resolvedUrl, session.cookiesHeader)
                if (cookieHeader.isNotBlank()) {
                    requestBuilder.header("Cookie", cookieHeader)
                }
            }
            AuthType.BASIC -> {
                if (credentials.username.isNotBlank() || credentials.password.isNotBlank()) {
                    requestBuilder.header(
                        "Authorization",
                        Credentials.basic(credentials.username, credentials.password)
                    )
                }
            }
            AuthType.TOKEN -> {
                val token = session.token.ifBlank { profile.sessionToken }
                if (token.isNotBlank()) {
                    requestBuilder.header("Authorization", "Bearer $token")
                }
                val cookieHeader = collectMergedCookies(resolvedUrl, session.cookiesHeader)
                if (cookieHeader.isNotBlank()) {
                    requestBuilder.header("Cookie", cookieHeader)
                }
            }
        }

        // Attach Method & Body
        val mediaType = (button.headers["Content-Type"] ?: "application/json; charset=utf-8").toMediaType()
        val bodyBytes = button.body.toRequestBody(mediaType)
        when (button.method) {
            HttpMethod.GET -> requestBuilder.get()
            HttpMethod.POST -> requestBuilder.post(bodyBytes)
            HttpMethod.PUT -> requestBuilder.put(bodyBytes)
            HttpMethod.DELETE -> if (button.body.isBlank()) requestBuilder.delete() else requestBuilder.delete(bodyBytes)
        }

        try {
            client.newCall(requestBuilder.build()).execute().use { response ->
                val elapsed = System.currentTimeMillis() - startMs
                val rawBody = response.body?.string().orEmpty()
                val headersMap = response.headers.toMultimap()
                    .mapValues { it.value.joinToString("; ") }

                val looksLikeLoginGate = response.code == 401 ||
                    response.code == 403 ||
                    (rawBody.contains("login.html", ignoreCase = true) &&
                        rawBody.contains("password", ignoreCase = true) &&
                        !resolvedUrl.contains("login.html", ignoreCase = true))

                HttpExecutionResult(
                    success = response.isSuccessful && !looksLikeLoginGate,
                    statusCode = response.code,
                    durationMs = elapsed,
                    endpointUsed = resolvedUrl,
                    responseBody = rawBody.take(16_000),
                    responseHeaders = headersMap,
                    errorMessage = when {
                        looksLikeLoginGate -> "Session expired or authentication required (HTTP ${response.code})."
                        !response.isSuccessful -> "Router returned HTTP ${response.code}."
                        else -> null
                    },
                    sessionExpired = looksLikeLoginGate
                )
            }
        } catch (e: Exception) {
            val elapsed = System.currentTimeMillis() - startMs
            val unreachable = e is UnknownHostException ||
                e is ConnectException ||
                e is SocketTimeoutException ||
                e is IOException
            val friendlyError = when (e) {
                is SocketTimeoutException -> "Timed out after ${button.timeoutSeconds}s reaching $host."
                is UnknownHostException -> "Could not resolve $host on the current Wi-Fi."
                is ConnectException -> "Connection refused by $host."
                is SSLHandshakeException -> "TLS handshake failed for $host. Enable self-signed local HTTPS in Settings."
                else -> e.message ?: "Network request failed."
            }
            HttpExecutionResult(
                success = false,
                statusCode = 0,
                durationMs = elapsed,
                endpointUsed = resolvedUrl,
                responseBody = "",
                errorMessage = friendlyError,
                isUnreachable = unreachable
            )
        }
    }

    suspend fun probeReachability(
        url: String,
        allowLocalSelfSigned: Boolean,
        session: CapturedSession
    ): HttpExecutionResult = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        val host = runCatching { Uri.parse(url).host.orEmpty() }.getOrDefault("")
        if (!LocalNetworkPolicy.isUrlAllowedForRouterTraffic(url)) {
            return@withContext HttpExecutionResult(
                success = false,
                statusCode = 0,
                durationMs = 0,
                endpointUsed = url,
                responseBody = "",
                errorMessage = "Invalid local router URL",
                isUnreachable = true
            )
        }
        val client = buildClient(timeoutSeconds = 4, allowLocalSelfSigned = allowLocalSelfSigned, host = host)
        val reqBuilder = Request.Builder().url(url).get()
        val cookies = collectMergedCookies(url, session.cookiesHeader)
        if (cookies.isNotBlank()) {
            reqBuilder.header("Cookie", cookies)
        }
        try {
            client.newCall(reqBuilder.build()).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                HttpExecutionResult(
                    success = resp.isSuccessful,
                    statusCode = resp.code,
                    durationMs = System.currentTimeMillis() - startMs,
                    endpointUsed = url,
                    responseBody = body.take(8_000),
                    sessionExpired = resp.code == 401 || resp.code == 403
                )
            }
        } catch (e: Exception) {
            HttpExecutionResult(
                success = false,
                statusCode = 0,
                durationMs = System.currentTimeMillis() - startMs,
                endpointUsed = url,
                responseBody = "",
                errorMessage = e.message,
                isUnreachable = true
            )
        }
    }

    fun collectMergedCookies(url: String, storedCookies: String): String {
        val webViewCookies = runCatching {
            CookieManager.getInstance().getCookie(url).orEmpty()
        }.getOrDefault("")

        val merged = linkedMapOf<String, String>()
        listOf(storedCookies, webViewCookies).forEach { source ->
            source.split(";")
                .map { it.trim() }
                .filter { it.contains("=") }
                .forEach { pair ->
                    val idx = pair.indexOf('=')
                    if (idx > 0) {
                        val key = pair.substring(0, idx).trim()
                        val value = pair.substring(idx + 1).trim()
                        merged[key] = value
                    }
                }
        }
        return merged.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }
}
