# Mr. 10 WiFi

A warm, calm, editorial native Android application for local Wi-Fi router management built with Kotlin, Jetpack Compose (Material 3), OkHttp, `EncryptedSharedPreferences`, `BiometricPrompt`, and `WebView` + `CookieManager`.

## Architecture

- **`Motion.kt`**: Centralized motion tokens (`Dur`, `Ease`, `Stagger`) and system/in-app `Reduce motion` helpers.
- **`ui/theme/`**: Paper (`#F5F3EC`) and Ink (`#1F1E1C`) palettes, accent presets (`Clay`, `Sage`, `Dusk`, `Ocean`), and bundled `Source Serif 4`, `Inter`, and `JetBrains Mono` typography.
- **`data/Models.kt`**: Moshi-annotated models for router profiles, control buttons, captured sessions, snapshots, and app settings.
- **`network/`**:
  - `GatewayDetector.kt`: Reads the default IPv4 gateway via `ConnectivityManager.getLinkProperties(activeNetwork)` with `WifiManager.dhcpInfo.gateway` fallback.
  - `LocalNetworkPolicy.kt`: Enforces local-only host rules (`localhost`, `mwlogin.net`, `10.*`, `172.16–31.*`, `192.168.*`) and preserves session tokens (`t=fd808fd1`).
  - `RouterHttpClient.kt`: Executes all router API calls directly via OkHttp using captured `CookieManager` cookies and local self-signed HTTPS trust.
  - `RouterDataParser.kt`: Parses router JSON/HTML payloads and validates MAC addresses.
- **`security/`**:
  - `EncryptedRouterStore.kt`: Android Keystore-backed `EncryptedSharedPreferences` for credentials, sessions, profiles, and snapshots.
  - `BiometricLockHelper.kt`: `BiometricPrompt` integration with device credential fallback.
- **`ui/screens/` & `ui/sheets/`**: Splash screen, login/session capture screen, native router sections (`Devices`, `Blacklist`, `Internet`, `Wireless`, `Parent Control`), `ControlPanelSheet`, `EditButtonSheet`, `EditAllSheet`, and `SettingsScreen`.
- **`assets/default_profiles.json` & `res/xml/network_security_config.xml`**: Pre-configured Mercusys (`mwlogin.net`) endpoints and local network security rules.
