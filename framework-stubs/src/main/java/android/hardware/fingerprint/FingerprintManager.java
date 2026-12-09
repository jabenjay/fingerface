package android.hardware.fingerprint;

import android.os.CancellationSignal;
import android.os.Handler;
import java.security.Signature;
import javax.crypto.Cipher;
import javax.crypto.Mac;

public class FingerprintManager {

    public FingerprintManager() {
    }

    public boolean isHardwareDetected() {
        return false;
    }

    public boolean hasEnrolledFingerprints() {
        return false;
    }

    public void authenticate(
            CryptoObject crypto,
            CancellationSignal cancel,
            int flags,
            AuthenticationCallback callback,
            Handler handler
    ) {
    }

    public static final class CryptoObject {
        public CryptoObject(Signature signature) {
        }

        public CryptoObject(Cipher cipher) {
        }

        public CryptoObject(Mac mac) {
        }

        public Signature getSignature() {
            return null;
        }

        public Cipher getCipher() {
            return null;
        }

        public Mac getMac() {
            return null;
        }
    }

    public static abstract class AuthenticationCallback {
        public void onAuthenticationError(int errorCode, CharSequence errString) {
        }

        public void onAuthenticationHelp(int helpCode, CharSequence helpString) {
        }

        public void onAuthenticationSucceeded(AuthenticationResult result) {
        }

        public void onAuthenticationFailed() {
        }
    }

    public static class AuthenticationResult {
        public AuthenticationResult() {
        }

        public CryptoObject getCryptoObject() {
            return null;
        }
    }
}
