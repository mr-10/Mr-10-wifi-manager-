package com.example.ui.screens

import android.annotation.SuppressLint
import android.net.Uri
import android.net.http.SslError
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.network.LocalNetworkPolicy
import com.example.ui.RouterUiState
import com.example.ui.components.Mr10BrandMark
import com.example.ui.theme.LocalMr10Colors
import com.example.ui.theme.Mr10Type
import com.example.ui.theme.Radii
import com.example.ui.theme.Spacing

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LoginCaptureScreen(
    uiState: RouterUiState,
    effectiveBaseUrl: String,
    loginPortalUrl: String,
    onLoginClick: (username: String, password: String) -> Unit,
    onWebViewSessionCaptured: (url: String?, username: String, password: String) -> Unit,
    onVerifyLocalSslCert: (host: String, cert: java.security.cert.X509Certificate?) -> Boolean,
    onRedetectGateway: () -> Unit,
    onSwitchToMercusys: () -> Unit,
    onRequestWifiPermission: () -> Unit,
    onToggleRememberCredentials: (Boolean) -> Unit,
    onContinueOfflinePreview: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenWifiSettings: () -> Unit
) {
    val colors = LocalMr10Colors.current

    var username by remember(uiState.savedCredentials.username) {
        mutableStateOf(uiState.savedCredentials.username.ifBlank { "admin" })
    }
    var password by remember(uiState.savedCredentials.password) {
        mutableStateOf(uiState.savedCredentials.password)
    }
    var passwordVisible by remember { mutableStateOf(false) }
    var showEmbeddedPortal by remember { mutableStateOf(false) }
    var webPortalStatus by remember { mutableStateOf("Ready to capture router cookies") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg)
            .statusBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.xl, vertical = Spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg)
        ) {
            // Editorial header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = colors.accentSoft,
                        shape = RoundedCornerShape(Radii.input),
                        border = BorderStroke(1.dp, colors.border)
                    ) {
                        Mr10BrandMark(
                            size = 32.dp,
                            modifier = Modifier.padding(Spacing.sm)
                        )
                    }
                    Spacer(modifier = Modifier.width(Spacing.md))
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = Mr10Type.Title,
                            color = colors.text
                        )
                        Text(
                            text = uiState.activeProfile.name,
                            style = Mr10Type.Caption,
                            color = colors.textMuted
                        )
                    }
                }
                TextButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("login_settings_button")
                ) {
                    Text("Settings", color = colors.accent)
                }
            }

            // Detected gateway card
            Surface(
                color = colors.surface,
                shape = RoundedCornerShape(Radii.tile),
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(Spacing.lg),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Router,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(Spacing.md))
                        Column {
                            Text(
                                text = "Gateway target",
                                style = Mr10Type.Caption,
                                color = colors.textMuted
                            )
                            Text(
                                text = effectiveBaseUrl,
                                style = Mr10Type.Code,
                                color = colors.text
                            )
                            val ssidLabel = uiState.gatewayInfo.ssid?.let { "Wi-Fi: $it" }
                                ?: uiState.gatewayInfo.detectionSource
                            Text(
                                text = ssidLabel,
                                style = Mr10Type.Caption,
                                color = colors.textMuted
                            )
                        }
                    }
                    IconButton(
                        onClick = onRedetectGateway,
                        modifier = Modifier.testTag("redetect_gateway_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Re-detect gateway",
                            tint = colors.accent
                        )
                    }
                }
            }

            // Subnet mismatch warning
            uiState.subnetMismatchWarning?.let { warning ->
                Surface(
                    color = colors.warningSoft,
                    shape = RoundedCornerShape(Radii.tile),
                    border = BorderStroke(1.dp, colors.warning.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(Spacing.lg),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = colors.warning,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(Spacing.sm))
                            Text(
                                text = "Wrong router subnet",
                                style = Mr10Type.Section,
                                color = colors.text
                            )
                        }
                        Text(
                            text = warning,
                            style = Mr10Type.Caption,
                            color = colors.textMuted
                        )
                        if (uiState.activeProfileId != "mercusys_mwlogin" &&
                            uiState.profiles.any { it.id == "mercusys_mwlogin" }
                        ) {
                            TextButton(onClick = onSwitchToMercusys) {
                                Text("Switch to Mercusys (mwlogin.net)", color = colors.accent)
                            }
                        }
                    }
                }
            }

            if (!uiState.hasWifiPermission) {
                Surface(
                    color = colors.warningSoft,
                    shape = RoundedCornerShape(Radii.tile),
                    border = BorderStroke(1.dp, colors.warning.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Wi-Fi permission not allowed",
                                style = Mr10Type.Section,
                                color = colors.text
                            )
                            Text(
                                text = "Allow Wi-Fi check to auto-detect your gateway IP.",
                                style = Mr10Type.Caption,
                                color = colors.textMuted
                            )
                        }
                        Spacer(modifier = Modifier.width(Spacing.sm))
                        TextButton(
                            onClick = onRequestWifiPermission,
                            modifier = Modifier.testTag("login_allow_wifi_permission_button")
                        ) {
                            Text("Allow", color = colors.accent)
                        }
                    }
                }
            }

            // Native Router Login Form
            Surface(
                color = colors.surface,
                shape = RoundedCornerShape(Radii.tile),
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(Spacing.xl),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md)
                ) {
                    Text(
                        text = "Sign in to your router",
                        style = Mr10Type.Title,
                        color = colors.text
                    )
                    Text(
                        text = "Credentials stay encrypted on this device. Captures session cookies and token dynamically for native OkHttp control.",
                        style = Mr10Type.Body,
                        color = colors.textMuted
                    )

                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("Router username") },
                        singleLine = true,
                        shape = RoundedCornerShape(Radii.input),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.accent,
                            unfocusedBorderColor = colors.border,
                            focusedTextColor = colors.text,
                            unfocusedTextColor = colors.text
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("login_username_input")
                    )

                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Router password") },
                        singleLine = true,
                        shape = RoundedCornerShape(Radii.input),
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    imageVector = if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (passwordVisible) "Hide password" else "Show password",
                                    tint = colors.textMuted
                                )
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.accent,
                            unfocusedBorderColor = colors.border,
                            focusedTextColor = colors.text,
                            unfocusedTextColor = colors.text
                        ),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("login_password_input")
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Checkbox(
                            checked = uiState.settings.rememberCredentials,
                            onCheckedChange = onToggleRememberCredentials,
                            colors = CheckboxDefaults.colors(checkedColor = colors.accent),
                            modifier = Modifier.testTag("remember_credentials_checkbox")
                        )
                        Text(
                            text = "Remember credentials in Keystore",
                            style = Mr10Type.Body,
                            color = colors.text
                        )
                    }

                    Button(
                        onClick = { onLoginClick(username, password) },
                        enabled = !uiState.isLoggingIn,
                        shape = RoundedCornerShape(Radii.pill),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accent,
                            contentColor = colors.onAccent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("login_submit_button")
                    ) {
                        if (uiState.isLoggingIn) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = colors.onAccent
                            )
                            Spacer(modifier = Modifier.width(Spacing.sm))
                            Text("Connecting…")
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(Spacing.sm))
                            Text("Connect & Capture Session")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = { showEmbeddedPortal = !showEmbeddedPortal },
                            modifier = Modifier.testTag("toggle_webview_portal_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.OpenInBrowser,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(Spacing.xs))
                            Text(
                                text = if (showEmbeddedPortal) "Hide Web Portal" else "Open Web Portal",
                                color = colors.accent
                            )
                        }

                        TextButton(
                            onClick = onContinueOfflinePreview,
                            modifier = Modifier.testTag("continue_local_mode_button")
                        ) {
                            Text("Local Control Mode", color = colors.textMuted)
                        }
                    }
                }
            }

            // Distinct Auth error card vs Network Unreachable checklist
            AnimatedVisibility(visible = uiState.loginError != null) {
                Surface(
                    color = colors.dangerSoft,
                    shape = RoundedCornerShape(Radii.tile),
                    border = BorderStroke(1.dp, colors.danger.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(Spacing.lg),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        val isUnreachable = uiState.loginErrorIsUnreachable
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = colors.danger,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(Spacing.sm))
                            Text(
                                text = if (isUnreachable) {
                                    stringResource(R.string.err_unreachable_title)
                                } else {
                                    stringResource(R.string.err_auth_title)
                                },
                                style = Mr10Type.Section,
                                color = colors.text
                            )
                        }
                        if (isUnreachable) {
                            Text(
                                text = stringResource(R.string.err_unreachable_check_1),
                                style = Mr10Type.Caption,
                                color = colors.text
                            )
                            Text(
                                text = stringResource(R.string.err_unreachable_check_2),
                                style = Mr10Type.Caption,
                                color = colors.text
                            )
                            Text(
                                text = stringResource(R.string.err_unreachable_check_3),
                                style = Mr10Type.Caption,
                                color = colors.text
                            )
                        }
                        uiState.loginError?.let { detail ->
                            Text(
                                text = detail,
                                style = Mr10Type.Code,
                                color = colors.danger
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                            modifier = Modifier.padding(top = Spacing.xs)
                        ) {
                            OutlinedButton(
                                onClick = { onLoginClick(username, password) },
                                shape = RoundedCornerShape(Radii.pill),
                                border = BorderStroke(1.dp, colors.border)
                            ) {
                                Text(stringResource(R.string.action_retry), color = colors.text)
                            }
                            OutlinedButton(
                                onClick = onOpenSettings,
                                shape = RoundedCornerShape(Radii.pill),
                                border = BorderStroke(1.dp, colors.border)
                            ) {
                                Text(stringResource(R.string.action_change_url), color = colors.text)
                            }
                            if (isUnreachable) {
                                OutlinedButton(
                                    onClick = onOpenWifiSettings,
                                    shape = RoundedCornerShape(Radii.pill),
                                    border = BorderStroke(1.dp, colors.border)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Wifi,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = colors.text
                                    )
                                    Spacer(modifier = Modifier.width(Spacing.xs))
                                    Text("Wi-Fi", color = colors.text)
                                }
                            }
                        }
                    }
                }
            }

            // Embedded WebView + CookieManager for router portal session capture
            AnimatedVisibility(visible = showEmbeddedPortal) {
                Surface(
                    color = colors.surface,
                    shape = RoundedCornerShape(Radii.tile),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(Spacing.md)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = Spacing.sm),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Router Web Portal", style = Mr10Type.Section, color = colors.text)
                                Text(webPortalStatus, style = Mr10Type.Caption, color = colors.textMuted)
                            }
                            Button(
                                onClick = { onWebViewSessionCaptured(loginPortalUrl, username, password) },
                                shape = RoundedCornerShape(Radii.pill),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.accentSoft,
                                    contentColor = colors.onAccentSoft
                                )
                            ) {
                                Text("Capture Cookies")
                            }
                        }

                        AndroidView(
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    val cm = CookieManager.getInstance()
                                    cm.setAcceptCookie(true)
                                    cm.setAcceptThirdPartyCookies(this, true)
                                    settings.javaScriptEnabled = true
                                    settings.domStorageEnabled = true
                                    webChromeClient = WebChromeClient()
                                    webViewClient = object : WebViewClient() {
                                        override fun shouldOverrideUrlLoading(
                                            view: WebView?,
                                            request: WebResourceRequest?
                                        ): Boolean {
                                            val target = request?.url?.toString().orEmpty()
                                            return !LocalNetworkPolicy.isUrlAllowedForRouterTraffic(target)
                                        }

                                        override fun onPageFinished(view: WebView?, url: String?) {
                                            super.onPageFinished(view, url)
                                            webPortalStatus = "Loaded: ${url ?: loginPortalUrl}"
                                            if (url != null && url.contains("index.html", ignoreCase = true)) {
                                                onWebViewSessionCaptured(url, username, password)
                                            }
                                        }

                                        @SuppressLint("WebViewClientOnReceivedSslError")
                                        override fun onReceivedSslError(
                                            view: WebView?,
                                            handler: SslErrorHandler?,
                                            error: SslError?
                                        ) {
                                            val host = runCatching { Uri.parse(error?.url).host }.getOrNull().orEmpty()
                                            val cert = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                                                error?.certificate?.x509Certificate
                                            } else {
                                                null
                                            }
                                            if (uiState.activeProfile.allowSelfSignedLocalHttps &&
                                                LocalNetworkPolicy.isLocalRouterHost(host) &&
                                                onVerifyLocalSslCert(host, cert)
                                            ) {
                                                handler?.proceed()
                                            } else {
                                                webPortalStatus = "Blocked untrusted or changed certificate for $host"
                                                handler?.cancel()
                                            }
                                        }

                                        override fun onReceivedError(
                                            view: WebView?,
                                            request: WebResourceRequest?,
                                            error: WebResourceError?
                                        ) {
                                            super.onReceivedError(view, request, error)
                                            if (request?.isForMainFrame == true) {
                                                webPortalStatus = "Router portal error (${error?.description ?: "offline"})"
                                            }
                                        }
                                    }
                                    loadUrl(loginPortalUrl)
                                }
                            },
                            update = { webView ->
                                if (webView.url == null) {
                                    webView.loadUrl(loginPortalUrl)
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(320.dp)
                                .clip(RoundedCornerShape(Radii.input))
                        )
                    }
                }
            }
        }
    }
}
