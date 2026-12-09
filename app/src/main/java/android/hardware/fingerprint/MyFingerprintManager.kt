@file:Suppress("DEPRECATION")

package android.hardware.fingerprint

import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.os.Handler
import com.edison.fingerface.HandlerExecutor

class MyFingerprintManager(
    private val context: Context,
    private val requireConfirmProvider: () -> Boolean
) : FingerprintManager() {

    private val manager = context.getSystemService(BiometricManager::class.java)!!

    private fun canAuth(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            manager.canAuthenticate(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.BIOMETRIC_WEAK
            )
        } else {
            manager.canAuthenticate()
        }
    }

    override fun isHardwareDetected(): Boolean {
        return when (canAuth()) {
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED,
            BiometricManager.BIOMETRIC_SUCCESS -> true
            else -> false
        }
    }

    override fun hasEnrolledFingerprints(): Boolean {
        return canAuth() == BiometricManager.BIOMETRIC_SUCCESS
    }

    private fun CryptoObject.toBio() = when {
        cipher != null -> BiometricPrompt.CryptoObject(cipher)
        mac != null -> BiometricPrompt.CryptoObject(mac)
        signature != null -> BiometricPrompt.CryptoObject(signature)
        else -> null
    }

    override fun authenticate(
        crypto: CryptoObject?,
        cancel: CancellationSignal?,
        flags: Int,
        legacyCallback: AuthenticationCallback,
        handler: Handler?
    ) {
        val bioCrypto = crypto?.toBio()
        val cancelSignal = cancel ?: CancellationSignal()
        val executor = handler?.let { HandlerExecutor(it) } ?: context.mainExecutor
        val callback = MyAuthenticationCallback(legacyCallback)

        val biometricPrompt = BiometricPrompt.Builder(context)
            .setTitle("Fingerface")
            .setNegativeButton(
                context.getString(android.R.string.cancel),
                executor
            ) { dialog, _ ->
                dialog.dismiss()
                legacyCallback.onAuthenticationError(
                    BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED,
                    context.getString(android.R.string.cancel)
                )
            }
            .setConfirmationRequired(requireConfirmProvider())
            .build()

        if (bioCrypto == null) {
            biometricPrompt.authenticate(cancelSignal, executor, callback)
        } else {
            biometricPrompt.authenticate(bioCrypto, cancelSignal, executor, callback)
        }
    }

    class MyAuthenticationCallback(
        private val callback: AuthenticationCallback
    ) : BiometricPrompt.AuthenticationCallback() {

        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
            callback.onAuthenticationError(errorCode, errString)
        }

        override fun onAuthenticationHelp(helpCode: Int, helpString: CharSequence) {
            callback.onAuthenticationHelp(helpCode, helpString)
        }

        override fun onAuthenticationFailed() {
            callback.onAuthenticationFailed()
        }

        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
            callback.onAuthenticationSucceeded(MyAuthenticationResult(result))
        }
    }

    class MyAuthenticationResult(
        private val result: BiometricPrompt.AuthenticationResult
    ) : AuthenticationResult() {

        private fun BiometricPrompt.CryptoObject.toLegacy() = when {
            cipher != null -> CryptoObject(cipher)
            mac != null -> CryptoObject(mac)
            signature != null -> CryptoObject(signature)
            else -> null
        }

        override fun getCryptoObject(): CryptoObject? {
            return result.cryptoObject?.toLegacy()
        }
    }
}
