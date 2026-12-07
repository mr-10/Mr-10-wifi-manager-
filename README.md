# Mr. 10 WiFi

A warm, calm, editorial native Android application for local Wi-Fi router management built with Kotlin, Jetpack Compose (Material 3), OkHttp, `EncryptedSharedPreferences`, `BiometricPrompt`, and `WebView` + `CookieManager`.

## Architecture

- **`Motion.kt`**: Centralized motion tokens (`Dur`, `Ease`, `Stagger`) and system/in-app `Reduce motion` helpers.
- **`ui/theme/`**: Paper (`#F5F3EC`) and Ink (`#1F1E1C`) palettes, accent presets (`Clay`, `Sage`, `Dusk`, `Ocean`), and bundled `Source Serif 4`, `Inter`, and `JetBrains Mono` typography.
- **`data/Models.kt`**: Moshi-annotated models for router profiles, control buttons, captured sessions, snapshots, and app settings.
- **`network/`**:
  - `GatewayDetector.kt`: Reads the default IPv4 gateway via `ConnectivityManager.getLinkProperties` (scanning physical non-VPN Wi-Fi networks first) with `WifiManager.dhcpInfo.gateway` fallback.
  - `LocalNetworkPolicy.kt`: Enforces strict local-only host rules (`localhost`, `mwlogin.net`, and parsed RFC1918 IPv4 `10.*`, `172.16–31.*`, `192.168.*`), detects subnet mismatches, and manages dynamically captured session tokens.
  - `RouterHttpClient.kt`: Executes all router API calls directly via OkHttp using captured cookies, automatic `401`/`403` re-login + verification, and Trust-On-First-Use (TOFU) SHA-256 certificate pinning for local self-signed HTTPS.
  - `RouterDataParser.kt`: Extracts `t=` / `stok=` tokens, parses router JSON/HTML payloads, and validates MAC addresses.
- **`security/`**:
  - `EncryptedRouterStore.kt`: Android Keystore-backed `EncryptedSharedPreferences` for credentials, sessions, profiles, snapshots, and TOFU certificate pins.
  - `BiometricLockHelper.kt`: `BiometricPrompt` integration with `KeyguardManager` device credential fallback.
- **`ui/screens/` & `ui/sheets/`**: Splash screen, login/session capture screen, native router sections (`Devices`, `Blacklist`, `Internet`, `Wireless`, `Parent Control`), `ControlPanelSheet`, `EditButtonSheet`, `EditAllSheet`, and `SettingsScreen`.
- **`assets/default_profiles.json` & `res/xml/network_security_config.xml`**: Pre-configured Mercusys (`mwlogin.net`) defaults and local network security rules.
