package com.example.security

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

object BiometricLockHelper {

    private val allowedAuthenticatorsApi30 =
        BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL

    private val allowedBiometricOnly =
        BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK

    fun isDeviceSecure(context: Context): Boolean {
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager ?: return false
        return km.isDeviceSecure
    }

    fun canUseBiometricPrompt(context: Context): Boolean {
        val manager = BiometricManager.from(context)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            manager.canAuthenticate(allowedAuthenticatorsApi30) == BiometricManager.BIOMETRIC_SUCCESS
        } else {
            manager.canAuthenticate(allowedBiometricOnly) == BiometricManager.BIOMETRIC_SUCCESS ||
                isDeviceSecure(context)
        }
    }

    fun canAuthenticate(context: Context): Boolean {
        return canUseBiometricPrompt(context) || isDeviceSecure(context)
    }

    @Suppress("DEPRECATION")
    fun createConfirmDeviceCredentialIntent(
        context: Context,
        title: String = "Unlock Mr. 10 WiFi",
        subtitle: String = "Authenticate with your device PIN, pattern, or password"
    ): Intent? {
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager ?: return null
        return if (km.isDeviceSecure) {
            km.createConfirmDeviceCredentialIntent(title, subtitle)
        } else {
            null
        }
    }

    fun promptUnlock(
        activity: FragmentActivity,
        title: String = "Unlock Mr. 10 WiFi",
        subtitle: String = "Authenticate to access router sessions and controls",
        onSuccess: () -> Unit,
        onCancelOrError: (String) -> Unit,
        onNeedDeviceCredentialFallback: () -> Unit
    ) {
        val manager = BiometricManager.from(activity)
        val canBiometricDirect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            manager.canAuthenticate(allowedAuthenticatorsApi30) == BiometricManager.BIOMETRIC_SUCCESS
        } else {
            manager.canAuthenticate(allowedBiometricOnly) == BiometricManager.BIOMETRIC_SUCCESS ||
                isDeviceSecure(activity)
        }

        if (!canBiometricDirect) {
            if (isDeviceSecure(activity)) {
                onNeedDeviceCredentialFallback()
            } else {
                onCancelOrError("No biometrics or screen lock configured on this device.")
            }
            return
        }

        val executor = ContextCompat.getMainExecutor(activity)
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                if ((errorCode == BiometricPrompt.ERROR_NO_BIOMETRICS ||
                        errorCode == BiometricPrompt.ERROR_HW_UNAVAILABLE ||
                        errorCode == BiometricPrompt.ERROR_HW_NOT_PRESENT ||
                        errorCode == BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL) &&
                    isDeviceSecure(activity)
                ) {
                    onNeedDeviceCredentialFallback()
                } else {
                    val msg = errString.toString().ifBlank { "Authentication canceled." }
                    onCancelOrError(msg)
                }
            }

            override fun onAuthenticationFailed() {
                super.onAuthenticationFailed()
                // BiometricPrompt keeps UI open for retry; report soft hint only without unlocking
            }
        }

        val prompt = BiometricPrompt(activity, executor, callback)
        val builder = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setAllowedAuthenticators(allowedAuthenticatorsApi30)
        } else {
            @Suppress("DEPRECATION")
            builder.setDeviceCredentialAllowed(true)
        }

        runCatching {
            prompt.authenticate(builder.build())
        }.onFailure { err ->
            if (isDeviceSecure(activity)) {
                onNeedDeviceCredentialFallback()
            } else {
                onCancelOrError(err.message ?: "Unable to open authentication prompt.")
            }
        }
    }
}
