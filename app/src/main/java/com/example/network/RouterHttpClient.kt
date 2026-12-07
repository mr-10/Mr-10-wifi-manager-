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
import com.example.security.CertificatePinStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.TrustManager
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

data class RouterLoginOutcome(
    val success: Boolean,
    val session: CapturedSession? = null,
    val executionResult: HttpExecutionResult,
    val isWrongPassword: Boolean = false
)

class InMemoryCertificatePinStore : CertificatePinStore {
    private val pins = ConcurrentHashMap<String, String>()
    override fun getPin(host: String): String? = pins[host.trim().lowercase()]
    override fun savePin(host: String, sha256Hex: String) {
        pins[host.trim().lowercase()] = sha256Hex
    }
    override fun getAllPins(): Map<String, String> = pins.toMap()
    override fun clearPins() = pins.clear()
}

/**
 * Trust-On-First-Use (TOFU) X509TrustManager for local router hosts.
 * - First attempts standard system CA verification.
 * - If untrusted by system CAs and [host] is a verified local router host, pins the leaf
 *   certificate SHA-256 fingerprint on first connect and rejects any mismatched certificate thereafter.
 */
class TofuLocalTrustManager(
    private val host: String,
    private val pinStore: CertificatePinStore
) : X509TrustManager {

    private val systemTrustManager: X509TrustManager? = runCatching {
        val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        factory.init(null as KeyStore?)
        factory.trustManagers.filterIsInstance<X509TrustManager>().firstOrNull()
    }.getOrNull()

    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
        systemTrustManager?.checkClientTrusted(chain, authType)
    }

    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
        val certs = chain
        if (certs.isNullOrEmpty()) {
            throw CertificateException("Empty server certificate chain")
        }

        // 1. Standard CA verification passes immediately when valid
        val caValid = runCatching {
            systemTrustManager?.checkServerTrusted(certs, authType)
            true
        }.getOrDefault(false)
        if (caValid) return

        // 2. Otherwise strictly enforce local host + TOFU SHA-256 leaf fingerprint pinning
        if (!LocalNetworkPolicy.isLocalRouterHost(host)) {
            throw CertificateException("Untrusted certificate for non-local host: $host")
        }

        val actualFingerprint = sha256Fingerprint(certs[0])
        val pinned = pinStore.getPin(host)
        if (pinned == null) {
            pinStore.savePin(host, actualFingerprint)
        } else if (!pinned.equals(actualFingerprint, ignoreCase = true)) {
            throw CertificateException(
                "Router certificate fingerprint changed for $host (expected ${pinned.take(12)}…, got ${actualFingerprint.take(12)}…). Reset pinned certificates in Settings if the router firmware was updated."
            )
        }
    }

    override fun getAcceptedIssuers(): Array<X509Certificate> {
        return systemTrustManager?.acceptedIssuers ?: emptyArray()
    }

    companion object {
        fun sha256Fingerprint(cert: X509Certificate): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(cert.encoded)
            return digest.joinToString(":") { "%02x".format(it) }
        }
    }
}

/**
 * Executes all router API calls exclusively via OkHttp, reusing WebView/OkHttp cookies
 * and captured session tokens without WebView JavaScript or browser CORS limitations.
 */
class RouterHttpClient(
    private val pinStore: CertificatePinStore = InMemoryCertificatePinStore()
) {

    private fun buildClient(timeoutSeconds: Int, allowLocalSelfSigned: Boolean, host: String): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(timeoutSeconds.toLong(), TimeUnit.SECONDS)
            .readTimeout(timeoutSeconds.toLong(), TimeUnit.SECONDS)
            .writeTimeout(timeoutSeconds.toLong(), TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)

        if (allowLocalSelfSigned && LocalNetworkPolicy.isLocalRouterHost(host)) {
            runCatching {
                val tofuManager = TofuLocalTrustManager(host = host, pinStore = pinStore)
                val sslContext = SSLContext.getInstance("TLS")
                sslContext.init(null, arrayOf<TrustManager>(tofuManager), SecureRandom())
                builder.sslSocketFactory(sslContext.socketFactory, tofuManager)
                builder.hostnameVerifier(HostnameVerifier { hostname, _ ->
                    LocalNetworkPolicy.isLocalRouterHost(hostname)
                })
            }
        }
        return builder.build()
    }

    /**
     * Clears any expired cookies/token, authenticates cleanly against the router using the
     * target HTTP/HTTPS scheme, captures fresh cookies & token, and runs ONE verification GET
     * request before marking the session connected.
     */
    suspend fun performLoginAndVerify(
        profile: RouterProfile,
        detectedGatewayBaseUrl: String?,
        credentials: SavedCredentials
    ): RouterLoginOutcome = withContext(Dispatchers.IO) {
        val effectiveBase = LocalNetworkPolicy.resolveEffectiveBaseUrl(
            profileBaseUrl = profile.baseUrl,
            detectedGatewayBaseUrl = detectedGatewayBaseUrl,
            bindDetectedGateway = profile.bindDetectedGateway,
            hasManualBaseUrl = profile.hasManualBaseUrl
        )
        val loginUrl = LocalNetworkPolicy.resolveEndpointUrl(
            rawEndpoint = profile.loginPath.ifBlank { "/" },
            profileBaseUrl = profile.baseUrl,
            detectedGatewayBaseUrl = detectedGatewayBaseUrl,
            bindDetectedGateway = profile.bindDetectedGateway,
            sessionToken = "",
            hasManualBaseUrl = profile.hasManualBaseUrl
        )
        val verifyUrlBase = LocalNetworkPolicy.resolveEndpointUrl(
            rawEndpoint = profile.postLoginPath.ifBlank { "/" },
            profileBaseUrl = profile.baseUrl,
            detectedGatewayBaseUrl = detectedGatewayBaseUrl,
            bindDetectedGateway = profile.bindDetectedGateway,
            sessionToken = "",
            hasManualBaseUrl = profile.hasManualBaseUrl
        )

        val host = LocalNetworkPolicy.extractHost(loginUrl).orEmpty()
        if (!LocalNetworkPolicy.isUrlAllowedForRouterTraffic(loginUrl)) {
            val blocked = HttpExecutionResult(
                success = false,
                statusCode = 0,
                durationMs = 0,
                endpointUsed = loginUrl,
                responseBody = "",
                errorMessage = "Blocked non-local host '$host'. Only localhost, mwlogin.net, 10.*, 172.16-31.*, and 192.168.* are allowed.",
                isUnreachable = false
            )
            return@withContext RouterLoginOutcome(success = false, executionResult = blocked)
        }

        val startMs = System.currentTimeMillis()
        val client = buildClient(
            timeoutSeconds = 8,
            allowLocalSelfSigned = profile.allowSelfSignedLocalHttps,
            host = host
        )
        val cookieBag = linkedMapOf<String, String>()

        // Step 1: Initial GET to inspect auth mechanism and seed fresh session cookie (no stale cookies/tokens)
        val initialGetReq = Request.Builder()
            .url(loginUrl)
            .header("Accept", "application/json, text/html, */*")
            .get()
            .build()

        val initialResp = try {
            client.newCall(initialGetReq).execute().use { resp ->
                collectSetCookies(resp.headers("Set-Cookie"), cookieBag)
                val body = resp.body?.string().orEmpty()
                val headersMap = resp.headers.toMultimap().mapValues { it.value.joinToString("; ") }
                Triple(resp.code, headersMap, body)
            }
        } catch (e: Exception) {
            return@withContext RouterLoginOutcome(
                success = false,
                executionResult = exceptionToResult(e, loginUrl, host, 8, System.currentTimeMillis() - startMs)
            )
        }

        val initCode = initialResp.first
        val initHeaders = initialResp.second
        val initBody = initialResp.third
        var capturedToken = RouterDataParser.extractTokenFromUrlOrBody(loginUrl, initBody).orEmpty()

        val wwwAuth = initHeaders.entries
            .firstOrNull { it.key.equals("WWW-Authenticate", ignoreCase = true) }
            ?.value.orEmpty()

        val needsLoginSubmit = initCode == 401 ||
            initCode == 403 ||
            looksLikeLoginHtml(initBody) ||
            (credentials.password.isNotBlank() && capturedToken.isBlank())

        if (needsLoginSubmit) {
            if (initCode == 401 && wwwAuth.contains("Basic", ignoreCase = true)) {
                if (credentials.password.isBlank()) {
                    return@withContext RouterLoginOutcome(
                        success = false,
                        executionResult = HttpExecutionResult(
                            success = false,
                            statusCode = 401,
                            durationMs = System.currentTimeMillis() - startMs,
                            endpointUsed = loginUrl,
                            responseBody = initBody.take(8_000),
                            errorMessage = "Authentication required (HTTP 401). Enter the router password.",
                            sessionExpired = true
                        )
                    )
                }
                val basicReq = Request.Builder()
                    .url(loginUrl)
                    .header("Authorization", Credentials.basic(credentials.username.ifBlank { "admin" }, credentials.password))
                    .header("Accept", "application/json, text/html, */*")
                    .get()
                    .apply {
                        val c = formatCookies(cookieBag)
                        if (c.isNotBlank()) header("Cookie", c)
                    }
                    .build()
                val basicResult = executeSimple(client, basicReq, cookieBag, host, 8, startMs)
                if (!basicResult.success) {
                    val wrongPass = basicResult.statusCode == 401 || basicResult.statusCode == 403
                    return@withContext RouterLoginOutcome(
                        success = false,
                        isWrongPassword = wrongPass,
                        executionResult = if (wrongPass) {
                            basicResult.copy(
                                isWrongPassword = true,
                                sessionExpired = true,
                                errorMessage = "Wrong password — check the router admin password."
                            )
                        } else {
                            basicResult
                        }
                    )
                }
                capturedToken = RouterDataParser.extractTokenFromUrlOrBody(basicResult.endpointUsed, basicResult.responseBody)
                    ?: capturedToken
            } else if (credentials.password.isNotBlank()) {
                // Submit router form or JSON login based on detected router signature
                val loginAttempt = submitRouterCredentials(
                    client = client,
                    effectiveBase = effectiveBase,
                    loginUrl = loginUrl,
                    initBody = initBody,
                    profile = profile,
                    credentials = credentials,
                    cookieBag = cookieBag,
                    host = host,
                    startMs = startMs
                )
                if (loginAttempt != null) {
                    if (!loginAttempt.success) {
                        return@withContext RouterLoginOutcome(
                            success = false,
                            isWrongPassword = loginAttempt.isWrongPassword,
                            executionResult = loginAttempt
                        )
                    }
                    capturedToken = RouterDataParser.extractTokenFromUrlOrBody(
                        loginAttempt.endpointUsed,
                        loginAttempt.responseBody
                    ) ?: capturedToken
                }
            } else if (initCode == 401 || initCode == 403) {
                return@withContext RouterLoginOutcome(
                    success = false,
                    executionResult = HttpExecutionResult(
                        success = false,
                        statusCode = initCode,
                        durationMs = System.currentTimeMillis() - startMs,
                        endpointUsed = loginUrl,
                        responseBody = initBody.take(8_000),
                        errorMessage = "Session expired or authentication required (HTTP $initCode).",
                        sessionExpired = true,
                        isUnreachable = false
                    )
                )
            }
        }

        // Step 2: Verification GET request (MUST verify real session with fresh cookies/token before reporting connected)
        val verifiedUrl = LocalNetworkPolicy.ensureTokenPreserved(verifyUrlBase, capturedToken)
        val verifyReqBuilder = Request.Builder()
            .url(verifiedUrl)
            .header("Accept", "application/json, text/html, */*")
            .get()
        val cookieHeader = formatCookies(cookieBag)
        if (cookieHeader.isNotBlank()) {
            verifyReqBuilder.header("Cookie", cookieHeader)
        }
        if (credentials.password.isNotBlank() && wwwAuth.contains("Basic", ignoreCase = true)) {
            verifyReqBuilder.header("Authorization", Credentials.basic(credentials.username.ifBlank { "admin" }, credentials.password))
        }

        val verifyResult = executeSimple(client, verifyReqBuilder.build(), cookieBag, host, 8, startMs)
        val verifyGate = verifyResult.statusCode == 401 ||
            verifyResult.statusCode == 403 ||
            looksLikeLoginGate(verifyResult.statusCode, verifyResult.responseBody, verifiedUrl)

        if (!verifyResult.success || verifyGate) {
            val isAuthIssue = verifyGate || verifyResult.statusCode == 401 || verifyResult.statusCode == 403
            val wrongPwd = verifyResult.isWrongPassword ||
                (isAuthIssue && credentials.password.isNotBlank() && looksLikeWrongPasswordBody(verifyResult.responseBody))
            return@withContext RouterLoginOutcome(
                success = false,
                isWrongPassword = wrongPwd,
                executionResult = verifyResult.copy(
                    success = false,
                    sessionExpired = isAuthIssue,
                    isWrongPassword = wrongPwd,
                    isUnreachable = verifyResult.isUnreachable && !isAuthIssue,
                    errorMessage = when {
                        wrongPwd -> "Wrong password — check the router admin password."
                        isAuthIssue -> "Session expired or authentication required (HTTP ${verifyResult.statusCode.takeIf { it > 0 } ?: 403})."
                        else -> verifyResult.errorMessage
                    }
                )
            )
        }

        val finalToken = RouterDataParser.extractTokenFromUrlOrBody(
            verifyResult.endpointUsed,
            verifyResult.responseBody
        ) ?: capturedToken

        val finalCookies = mergeWithWebViewCookies(verifiedUrl, cookieBag)
        persistCookiesToWebView(effectiveBase, cookieBag)

        val session = CapturedSession(
            gatewayUrl = effectiveBase,
            cookiesHeader = finalCookies,
            token = finalToken,
            username = credentials.username.ifBlank { "admin" },
            capturedAtEpochMs = System.currentTimeMillis(),
            isAuthenticated = true
        )
        RouterLoginOutcome(
            success = true,
            session = session,
            executionResult = verifyResult.copy(success = true)
        )
    }

    private fun submitRouterCredentials(
        client: OkHttpClient,
        effectiveBase: String,
        loginUrl: String,
        initBody: String,
        profile: RouterProfile,
        credentials: SavedCredentials,
        cookieBag: MutableMap<String, String>,
        host: String,
        startMs: Long
    ): HttpExecutionResult? {
        val user = credentials.username.ifBlank { "admin" }
        val pass = credentials.password

        val isLuci = initBody.contains("luci", ignoreCase = true) ||
            initBody.contains("luci_password", ignoreCase = true)
        val isMercusysOrTpLink = profile.vendor.equals("Mercusys", ignoreCase = true) ||
            profile.vendor.equals("TP-Link", ignoreCase = true) ||
            initBody.contains("mercusys", ignoreCase = true) ||
            initBody.contains("tp-link", ignoreCase = true) ||
            initBody.contains("mwlogin", ignoreCase = true) ||
            initBody.contains("stok", ignoreCase = true)

        val candidates = buildList {
            if (isLuci) {
                add(
                    Request.Builder()
                        .url("$effectiveBase/cgi-bin/luci")
                        .post(
                            FormBody.Builder()
                                .add("luci_username", user)
                                .add("luci_password", pass)
                                .build()
                        )
                )
            }
            if (isMercusysOrTpLink) {
                val jsonPayload = """{"method":"do","login":{"username":"${escapeJson(user)}","password":"${escapeJson(pass)}"}}"""
                add(
                    Request.Builder()
                        .url(loginUrl)
                        .post(jsonPayload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                )
                add(
                    Request.Builder()
                        .url("$effectiveBase/cgi-bin/luci/;stok=/login?form=login")
                        .post(
                            FormBody.Builder()
                                .add("operation", "login")
                                .add("username", user)
                                .add("password", pass)
                                .build()
                        )
                )
            }
            add(
                Request.Builder()
                    .url(loginUrl)
                    .post(
                        FormBody.Builder()
                            .add("username", user)
                            .add("password", pass)
                            .build()
                    )
            )
        }

        var lastAuthFailure: HttpExecutionResult? = null
        for (reqBuilder in candidates) {
            val c = formatCookies(cookieBag)
            if (c.isNotBlank()) reqBuilder.header("Cookie", c)
            reqBuilder.header("Accept", "application/json, text/html, */*")
            val res = executeSimple(client, reqBuilder.build(), cookieBag, host, 8, startMs)

            if (res.isUnreachable) return res
            if (looksLikeWrongPasswordBody(res.responseBody) || res.statusCode == 401) {
                return res.copy(
                    success = false,
                    isWrongPassword = true,
                    sessionExpired = true,
                    errorMessage = "Wrong password — check the router admin password."
                )
            }
            if (res.statusCode == 403) {
                lastAuthFailure = res.copy(
                    success = false,
                    sessionExpired = true,
                    errorMessage = "Session expired or authentication required (HTTP 403)."
                )
                continue
            }
            val tokenFound = RouterDataParser.extractTokenFromUrlOrBody(res.endpointUsed, res.responseBody)
            if (res.success && (!looksLikeLoginHtml(res.responseBody) || !tokenFound.isNullOrBlank())) {
                return res
            }
            if (res.statusCode in 200..299) {
                lastAuthFailure = res
            }
        }
        return lastAuthFailure
    }

    private fun executeSimple(
        client: OkHttpClient,
        request: Request,
        cookieBag: MutableMap<String, String>,
        host: String,
        timeoutSeconds: Int,
        startMs: Long
    ): HttpExecutionResult {
        return try {
            client.newCall(request).execute().use { resp ->
                collectSetCookies(resp.headers("Set-Cookie"), cookieBag)
                val elapsed = System.currentTimeMillis() - startMs
                val rawBody = resp.body?.string().orEmpty()
                val headersMap = resp.headers.toMultimap().mapValues { it.value.joinToString("; ") }
                val finalUrl = resp.request.url.toString()
                val wrongPwd = resp.code == 401 || looksLikeWrongPasswordBody(rawBody)
                val authGate = resp.code == 401 ||
                    resp.code == 403 ||
                    looksLikeLoginGate(resp.code, rawBody, finalUrl)

                HttpExecutionResult(
                    success = resp.isSuccessful && !authGate && !wrongPwd,
                    statusCode = resp.code,
                    durationMs = elapsed,
                    endpointUsed = finalUrl,
                    responseBody = rawBody.take(16_000),
                    responseHeaders = headersMap,
                    errorMessage = when {
                        wrongPwd -> "Wrong password — check the router admin password."
                        authGate -> "Session expired or authentication required (HTTP ${resp.code})."
                        !resp.isSuccessful -> "Router returned HTTP ${resp.code}."
                        else -> null
                    },
                    sessionExpired = authGate,
                    isWrongPassword = wrongPwd
                )
            }
        } catch (e: Exception) {
            exceptionToResult(e, request.url.toString(), host, timeoutSeconds, System.currentTimeMillis() - startMs)
        }
    }

    suspend fun executeButton(
        button: ControlButtonConfig,
        profile: RouterProfile,
        detectedGatewayBaseUrl: String?,
        session: CapturedSession,
        credentials: SavedCredentials
    ): HttpExecutionResult = withContext(Dispatchers.IO) {
        val activeToken = session.token.ifBlank {
            profile.sessionToken.takeUnless { it == "fd808fd1" }.orEmpty()
        }
        val resolvedUrl = LocalNetworkPolicy.resolveEndpointUrl(
            rawEndpoint = button.endpoint,
            profileBaseUrl = profile.baseUrl,
            detectedGatewayBaseUrl = detectedGatewayBaseUrl,
            bindDetectedGateway = profile.bindDetectedGateway,
            sessionToken = activeToken,
            hasManualBaseUrl = profile.hasManualBaseUrl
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
                if (activeToken.isNotBlank()) {
                    requestBuilder.header("Authorization", "Bearer $activeToken")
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

                val looksLikeGate = looksLikeLoginGate(response.code, rawBody, resolvedUrl)
                val wrongPwd = response.code == 401 || looksLikeWrongPasswordBody(rawBody)

                HttpExecutionResult(
                    success = response.isSuccessful && !looksLikeGate && !wrongPwd,
                    statusCode = response.code,
                    durationMs = elapsed,
                    endpointUsed = resolvedUrl,
                    responseBody = rawBody.take(16_000),
                    responseHeaders = headersMap,
                    errorMessage = when {
                        wrongPwd -> "Wrong password — check the router admin password."
                        looksLikeGate -> "Session expired or authentication required (HTTP ${response.code})."
                        !response.isSuccessful -> "Router returned HTTP ${response.code}."
                        else -> null
                    },
                    sessionExpired = looksLikeGate,
                    isWrongPassword = wrongPwd
                )
            }
        } catch (e: Exception) {
            exceptionToResult(e, resolvedUrl, host, button.timeoutSeconds, System.currentTimeMillis() - startMs)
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
            exceptionToResult(e, url, host, 4, System.currentTimeMillis() - startMs)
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

    private fun exceptionToResult(
        e: Exception,
        url: String,
        host: String,
        timeoutSeconds: Int,
        elapsedMs: Long
    ): HttpExecutionResult {
        val isTlsFailure = e is SSLHandshakeException
        val unreachable = !isTlsFailure && (
            e is UnknownHostException ||
                e is ConnectException ||
                e is SocketTimeoutException ||
                e is IOException
            )
        val friendlyError = when (e) {
            is SSLHandshakeException ->
                "TLS handshake failed for $host. Enable self-signed local HTTPS in Settings."
            is SocketTimeoutException ->
                "Timed out after ${timeoutSeconds}s reaching $host."
            is UnknownHostException ->
                "Could not resolve $host on the current Wi-Fi."
            is ConnectException ->
                "Connection refused by $host."
            else ->
                e.message ?: "Network request failed."
        }
        return HttpExecutionResult(
            success = false,
            statusCode = 0,
            durationMs = elapsedMs,
            endpointUsed = url,
            responseBody = "",
            errorMessage = friendlyError,
            isUnreachable = unreachable
        )
    }

    private fun looksLikeLoginGate(statusCode: Int, body: String, url: String): Boolean {
        if (statusCode == 401 || statusCode == 403) return true
        if (url.contains("login.html", ignoreCase = true)) return false
        return looksLikeLoginHtml(body)
    }

    private fun looksLikeLoginHtml(body: String): Boolean {
        if (body.isBlank()) return false
        val hasPasswordInput = body.contains("type=\"password\"", ignoreCase = true) ||
            body.contains("type='password'", ignoreCase = true) ||
            body.contains("luci_password", ignoreCase = true)
        val mentionsLogin = body.contains("login", ignoreCase = true) ||
            body.contains("sign in", ignoreCase = true)
        return hasPasswordInput && mentionsLogin
    }

    private fun looksLikeWrongPasswordBody(body: String): Boolean {
        if (body.isBlank()) return false
        val trimmed = body.trim()
        if (trimmed.startsWith("{")) {
            val errCode = runCatching {
                val obj = JSONObject(trimmed)
                when {
                    obj.has("error_code") -> obj.optInt("error_code", 0)
                    obj.has("errCode") -> obj.optInt("errCode", 0)
                    obj.has("result") && obj.optJSONObject("result")?.has("errCode") == true ->
                        obj.optJSONObject("result")?.optInt("errCode", 0) ?: 0
                    else -> 0
                }
            }.getOrDefault(0)
            if (errCode != 0 && errCode != 200) return true
        }
        return body.contains("wrong password", ignoreCase = true) ||
            body.contains("incorrect password", ignoreCase = true) ||
            body.contains("password is incorrect", ignoreCase = true) ||
            body.contains("authentication failed", ignoreCase = true) ||
            body.contains("invalid username or password", ignoreCase = true)
    }

    private fun collectSetCookies(headers: List<String>, bag: MutableMap<String, String>) {
        headers.forEach { raw ->
            val firstPair = raw.substringBefore(";").trim()
            val eqIdx = firstPair.indexOf('=')
            if (eqIdx > 0) {
                val name = firstPair.substring(0, eqIdx).trim()
                val value = firstPair.substring(eqIdx + 1).trim()
                if (name.isNotBlank()) {
                    bag[name] = value
                }
            }
        }
    }

    private fun formatCookies(bag: Map<String, String>): String {
        return bag.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    private fun mergeWithWebViewCookies(url: String, bag: Map<String, String>): String {
        val merged = linkedMapOf<String, String>()
        runCatching { CookieManager.getInstance().getCookie(url).orEmpty() }
            .getOrDefault("")
            .split(";")
            .map { it.trim() }
            .filter { it.contains("=") }
            .forEach { pair ->
                val idx = pair.indexOf('=')
                if (idx > 0) merged[pair.substring(0, idx).trim()] = pair.substring(idx + 1).trim()
            }
        merged.putAll(bag)
        return formatCookies(merged)
    }

    private fun persistCookiesToWebView(baseUrl: String, bag: Map<String, String>) {
        if (bag.isEmpty()) return
        runCatching {
            val cm = CookieManager.getInstance()
            bag.forEach { (k, v) -> cm.setCookie(baseUrl, "$k=$v; Path=/") }
            cm.flush()
        }
    }

    private fun escapeJson(value: String): String {
        return value
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
    }
}
