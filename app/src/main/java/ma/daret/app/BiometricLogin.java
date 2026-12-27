package ma.daret.app;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.hardware.biometrics.BiometricManager;
import android.hardware.biometrics.BiometricPrompt;
import android.hardware.fingerprint.FingerprintManager;
import android.os.Build;
import android.os.CancellationSignal;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.ByteBuffer;
import java.security.KeyStore;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.LongConsumer;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Opt-in, device-bound biometric login. No password or fingerprint template is stored. */
public final class BiometricLogin {
    private final Activity activity;
    private final SharedPreferences prefs;
    private CancellationSignal signal;
    private final Consumer<String> error;

    public BiometricLogin(Activity activity, Consumer<String> error) {
        this.activity = activity; this.error = error;
        prefs = activity.getSharedPreferences("biometric_login", Context.MODE_PRIVATE);
    }
    public boolean enrolled(long user) { return prefs.getLong("user", -1) == user && prefs.contains("token"); }

    @SuppressLint("MissingPermission")
    private boolean available() {
        if (Build.VERSION.SDK_INT < 28) { error.accept("La connexion biométrique nécessite Android 9 ou ultérieur."); return false; }
        if (!activity.getPackageManager().hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)) {
            error.accept("Ce téléphone ne dispose pas de lecteur d’empreintes."); return false;
        }
        if (Build.VERSION.SDK_INT >= 30) {
            BiometricManager manager = activity.getSystemService(BiometricManager.class);
            if (manager == null || manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) != BiometricManager.BIOMETRIC_SUCCESS) {
                error.accept("Configurez une biométrie forte dans les paramètres du téléphone."); return false;
            }
        } else if (Build.VERSION.SDK_INT == 29) {
            BiometricManager manager = activity.getSystemService(BiometricManager.class);
            if (manager == null || manager.canAuthenticate() != BiometricManager.BIOMETRIC_SUCCESS) {
                error.accept("Configurez une empreinte dans les paramètres du téléphone."); return false;
            }
        } else {
            FingerprintManager manager = activity.getSystemService(FingerprintManager.class);
            if (manager == null || !manager.isHardwareDetected() || !manager.hasEnrolledFingerprints()) {
                error.accept("Configurez une empreinte dans les paramètres du téléphone."); return false;
            }
        }
        return true;
    }

    private KeyStore store() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore"); ks.load(null); return ks;
    }
    private void deleteKey(String alias) {
        if (alias == null) return;
        try { store().deleteEntry(alias); } catch (Exception ignored) {}
    }
    public void disable() {
        deleteKey(prefs.getString("alias", null));
        prefs.edit().clear().apply();
    }

    public void enable(long user, String email, Runnable success) {
        if (!available()) return;
        String alias = "daret_bio_" + UUID.randomUUID();
        try {
            KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            KeyGenParameterSpec.Builder spec = new KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setUserAuthenticationRequired(true).setInvalidatedByBiometricEnrollment(true);
            if (Build.VERSION.SDK_INT >= 30) spec.setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG);
            else spec.setUserAuthenticationValidityDurationSeconds(-1);
            generator.init(spec.build());
            SecretKey key = generator.generateKey();
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key);
            prompt(cipher, "Activer la connexion biométrique", email, authenticated -> {
                try {
                    byte[] token = authenticated.doFinal(ByteBuffer.allocate(8).putLong(user).array());
                    String old = prefs.getString("alias", null);
                    prefs.edit().putLong("user", user).putString("email", email).putString("alias", alias)
                            .putString("iv", Base64.encodeToString(authenticated.getIV(), Base64.NO_WRAP))
                            .putString("token", Base64.encodeToString(token, Base64.NO_WRAP)).apply();
                    deleteKey(old); success.run();
                } catch (Exception e) { deleteKey(alias); error.accept("Activation biométrique impossible."); }
            }, () -> deleteKey(alias));
        } catch (Exception e) { deleteKey(alias); error.accept("Activation biométrique indisponible."); }
    }

    public void login(String enteredEmail, LongConsumer success) {
        long user = prefs.getLong("user", -1);
        String email = prefs.getString("email", "");
        if (user <= 0 || !prefs.contains("token")) { error.accept("Activez d’abord la biométrie dans votre profil après une connexion par mot de passe."); return; }
        if (!enteredEmail.trim().isEmpty() && !enteredEmail.trim().equalsIgnoreCase(email)) {
            error.accept("La biométrie est associée à " + email + "."); return;
        }
        if (!available()) return;
        try {
            SecretKey key = (SecretKey)store().getKey(prefs.getString("alias", ""), null);
            byte[] iv = Base64.decode(prefs.getString("iv", ""), Base64.NO_WRAP);
            byte[] token = Base64.decode(prefs.getString("token", ""), Base64.NO_WRAP);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, iv));
            prompt(cipher, "Connexion DARET", email, authenticated -> {
                try {
                    byte[] plain = authenticated.doFinal(token);
                    long decoded = ByteBuffer.wrap(plain).getLong();
                    if (decoded != user) throw new IllegalStateException();
                    success.accept(decoded);
                } catch (Exception e) { disable(); error.accept("Veuillez réactiver la biométrie depuis votre profil."); }
            }, () -> {});
        } catch (Exception e) {
            disable(); error.accept("Clé biométrique indisponible. Connectez-vous avec votre mot de passe.");
        }
    }

    @SuppressLint("MissingPermission")
    private void prompt(Cipher cipher, String title, String subtitle, Consumer<Cipher> success, Runnable canceled) {
        if (Build.VERSION.SDK_INT < 28) { canceled.run(); return; }
        cancel();
        signal = new CancellationSignal();
        BiometricPrompt prompt = new BiometricPrompt.Builder(activity).setTitle(title).setSubtitle(subtitle)
                .setNegativeButton("Annuler", activity.getMainExecutor(), (dialog, which) -> canceled.run()).build();
        prompt.authenticate(new BiometricPrompt.CryptoObject(cipher), signal, activity.getMainExecutor(),
                new BiometricPrompt.AuthenticationCallback() {
                    @Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                        signal = null;
                        if (result.getCryptoObject() == null || result.getCryptoObject().getCipher() == null) { canceled.run(); return; }
                        success.accept(result.getCryptoObject().getCipher());
                    }
                    @Override public void onAuthenticationError(int code, CharSequence message) {
                        signal = null; canceled.run();
                        if (code != BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED
                                && code != BiometricPrompt.BIOMETRIC_ERROR_CANCELED && !activity.isFinishing() && !activity.isDestroyed())
                            error.accept(message.toString());
                    }
                });
    }
    public void cancel() { if (signal != null) { signal.cancel(); signal = null; } }
}
