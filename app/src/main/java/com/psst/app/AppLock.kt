package com.psst.app

import android.content.Context
import android.os.Build
import android.util.Base64
import android.app.Activity
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG
import android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

// Verrouillage de PSST par code.
//
// Le code n'est jamais enregistré tel quel : on garde seulement une
// « empreinte » (hash PBKDF2 avec un sel aléatoire), qui permet de
// vérifier un code tapé sans pouvoir retrouver le code d'origine.
// Après 5 erreurs, il faut attendre de plus en plus longtemps.
object AppLock {

    const val MODE_NONE = "NONE"
    const val MODE_PIN = "PIN"
    const val MODE_BIOMETRIC = "BIOMETRIC"

    // Temps passé hors de l'appli avant qu'elle se reverrouille.
    const val LOCK_DELAY_MS = 30_000L

    private const val PREFS = "psst_prefs"
    private const val KEY_MODE = "lock_mode"
    private const val KEY_HASH = "lock_pin_hash"
    private const val KEY_SALT = "lock_pin_salt"
    private const val KEY_LENGTH = "lock_pin_length"
    private const val KEY_FAILED = "lock_failed_count"
    private const val KEY_WAIT_UNTIL = "lock_wait_until"
    private const val ITERATIONS = 100_000

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun mode(context: Context): String =
        prefs(context).getString(KEY_MODE, MODE_NONE) ?: MODE_NONE

    fun isEnabled(context: Context): Boolean {
        return when (mode(context)) {
            MODE_PIN -> prefs(context).getString(KEY_HASH, null) != null
            MODE_BIOMETRIC -> true
            else -> false
        }
    }

    // Active le mode empreinte (le code éventuel est effacé).
    fun setBiometric(context: Context) {
        prefs(context).edit()
            .putString(KEY_MODE, MODE_BIOMETRIC)
            .remove(KEY_HASH)
            .remove(KEY_SALT)
            .remove(KEY_LENGTH)
            .putInt(KEY_FAILED, 0)
            .putLong(KEY_WAIT_UNTIL, 0L)
            .commit()
    }

    fun resetFailures(context: Context) {
        prefs(context).edit().putInt(KEY_FAILED, 0).putLong(KEY_WAIT_UNTIL, 0L).apply()
    }

    // ---------- Empreinte et verrouillage du téléphone ----------
    //
    // On utilise la fenêtre d'empreinte intégrée à Android (Android 11 et plus).
    // Sur les téléphones plus anciens, ces options ne sont simplement pas proposées.

    // Mode empreinte : empreinte (ou visage sécurisé), avec en secours
    // le code / schéma de déverrouillage du téléphone.
    private const val BIOMETRIC_AUTH = BIOMETRIC_STRONG or DEVICE_CREDENTIAL

    // « Code oublié ? » : uniquement le verrouillage du téléphone.
    private const val PHONE_LOCK_AUTH = DEVICE_CREDENTIAL

    private fun canAuthenticate(context: Context, authenticators: Int): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        return try {
            val manager = context.getSystemService(BiometricManager::class.java) ?: return false
            manager.canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS
        } catch (_: Exception) {
            false
        }
    }

    // Affiche la fenêtre système d'Android (empreinte ou code du téléphone).
    // onError reçoit null si l'utilisateur a simplement annulé.
    fun showSystemPrompt(
        activity: Activity,
        title: String,
        subtitle: String,
        phoneLockOnly: Boolean,
        onSuccess: () -> Unit,
        onError: (String?) -> Unit
    ) {
        val authenticators = if (phoneLockOnly) PHONE_LOCK_AUTH else BIOMETRIC_AUTH

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R ||
            !canAuthenticate(activity, authenticators)
        ) {
            onError(
                if (phoneLockOnly) "Aucun verrouillage d'écran n'est configuré sur ce téléphone."
                else "Aucune empreinte ni verrouillage d'écran n'est configuré sur ce téléphone."
            )
            return
        }

        // Filet de sécurité : en cas de souci, un message plutôt qu'un plantage.
        try {
        val prompt = BiometricPrompt.Builder(activity)
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(authenticators)
            .build()

        prompt.authenticate(
            CancellationSignal(),
            activity.mainExecutor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(
                    result: BiometricPrompt.AuthenticationResult?
                ) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                    val cancelled = errorCode == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED ||
                            errorCode == BiometricPrompt.BIOMETRIC_ERROR_CANCELED
                    onError(if (cancelled) null else errString?.toString())
                }
                // Un doigt non reconnu : Android affiche lui-même le message
                // et laisse réessayer, rien à faire ici.
            }
        )
        } catch (e: Exception) {
            onError("Impossible d'ouvrir la fenêtre d'empreinte.")
        }
    }

    fun pinLength(context: Context): Int = prefs(context).getInt(KEY_LENGTH, 4)

    private fun hash(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, 256)
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    // Enregistre un nouveau code et active le verrouillage.
    fun setPin(context: Context, pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        prefs(context).edit()
            .putString(KEY_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString(KEY_HASH, Base64.encodeToString(hash(pin, salt), Base64.NO_WRAP))
            .putInt(KEY_LENGTH, pin.length)
            .putString(KEY_MODE, MODE_PIN)
            .putInt(KEY_FAILED, 0)
            .putLong(KEY_WAIT_UNTIL, 0L)
            .commit()
    }

    // Désactive le verrouillage et efface l'empreinte du code.
    fun disable(context: Context) {
        prefs(context).edit()
            .putString(KEY_MODE, MODE_NONE)
            .remove(KEY_HASH)
            .remove(KEY_SALT)
            .remove(KEY_LENGTH)
            .putInt(KEY_FAILED, 0)
            .putLong(KEY_WAIT_UNTIL, 0L)
            .commit()
    }

    // Secondes à attendre avant un nouvel essai (0 = on peut essayer).
    fun remainingWaitSeconds(context: Context): Int {
        val until = prefs(context).getLong(KEY_WAIT_UNTIL, 0L)
        val left = until - System.currentTimeMillis()
        return if (left > 0) ((left + 999) / 1000).toInt() else 0
    }

    // Vérifie un code. Compte les erreurs et impose une attente après 5 erreurs.
    fun checkPin(context: Context, pin: String): Boolean {
        if (remainingWaitSeconds(context) > 0) return false
        val p = prefs(context)
        val storedHash = p.getString(KEY_HASH, null) ?: return false
        val storedSalt = p.getString(KEY_SALT, null) ?: return false

        val ok = MessageDigest.isEqual(
            hash(pin, Base64.decode(storedSalt, Base64.NO_WRAP)),
            Base64.decode(storedHash, Base64.NO_WRAP)
        )

        if (ok) {
            p.edit().putInt(KEY_FAILED, 0).putLong(KEY_WAIT_UNTIL, 0L).apply()
        } else {
            val failed = p.getInt(KEY_FAILED, 0) + 1
            val editor = p.edit().putInt(KEY_FAILED, failed)
            if (failed >= 5) {
                // 30 s, puis 1 min, 2 min, 4 min… jusqu'à 15 min maximum.
                val waitMs = minOf(30_000L shl minOf(failed - 5, 5), 15 * 60_000L)
                editor.putLong(KEY_WAIT_UNTIL, System.currentTimeMillis() + waitMs)
            }
            editor.apply()
        }
        return ok
    }
}
