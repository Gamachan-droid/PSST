package com.psst.app

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

// Chiffrement des données de PSST.
//
// La clé est créée une seule fois et rangée dans le Keystore Android :
// elle ne quitte jamais la puce de sécurité du téléphone et ne peut pas
// être copiée, même par PSST. Conséquence importante : les fichiers
// chiffrés ne sont lisibles QUE sur ce téléphone, avec cette installation.
// D'où l'importance de la sauvegarde .zip (qui, elle, sera déchiffrée
// puis protégée autrement).
//
// Format d'un fichier chiffré : "PSSTE1" (6 octets) + IV (12 octets) + données chiffrées.
// Ce petit en-tête permet de reconnaître un ancien fichier en clair.
object PsstCrypto {

    private const val KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "psst_data_key_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_SIZE = 12
    private const val TAG_BITS = 128
    private val MAGIC = "PSSTE1".toByteArray(Charsets.US_ASCII)

    private fun keyStore(): KeyStore =
        KeyStore.getInstance(KEYSTORE).apply { load(null) }

    // Renvoie la clé existante, ou la crée la toute première fois.
    @Synchronized
    private fun getOrCreateKey(): SecretKey {
        (keyStore().getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    // Pour déchiffrer, on ne crée JAMAIS de nouvelle clé :
    // si elle a disparu, on préfère une erreur claire.
    private fun getExistingKey(): SecretKey =
        keyStore().getKey(KEY_ALIAS, null) as? SecretKey
            ?: throw IllegalStateException("Clé de chiffrement PSST introuvable")

    // Vrai si la clé existe dans le Keystore. Ne crée jamais de clé.
    // En cas d'erreur du Keystore, on répond "oui" pour ne pas annoncer
    // à tort que la clé a disparu.
    fun hasKey(): Boolean =
        try {
            keyStore().containsAlias(KEY_ALIAS)
        } catch (_: Exception) {
            true
        }

    // Vrai si les octets commencent par l'en-tête PSST (fichier déjà chiffré).
    fun isEncrypted(data: ByteArray): Boolean =
        data.size >= MAGIC.size && MAGIC.indices.all { data[it] == MAGIC[it] }

    fun encrypt(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv // un IV neuf et aléatoire à chaque fois
        val encrypted = cipher.doFinal(plain)
        return MAGIC + iv + encrypted
    }

    fun decrypt(data: ByteArray): ByteArray {
        if (!isEncrypted(data) || data.size < MAGIC.size + IV_SIZE) {
            throw IllegalArgumentException("Données non chiffrées par PSST")
        }
        val iv = data.copyOfRange(MAGIC.size, MAGIC.size + IV_SIZE)
        val encrypted = data.copyOfRange(MAGIC.size + IV_SIZE, data.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getExistingKey(), GCMParameterSpec(TAG_BITS, iv))
        return cipher.doFinal(encrypted) // échoue si les données ont été modifiées
    }

    fun encryptText(text: String): ByteArray =
        encrypt(text.toByteArray(Charsets.UTF_8))

    fun decryptText(data: ByteArray): String =
        String(decrypt(data), Charsets.UTF_8)

    // ---------- Pièces jointes (fichiers, parfois gros) ----------
    //
    // Un fichier est chiffré par morceaux de 1 Mo, pour ne jamais devoir
    // tout charger en mémoire. Format :
    //   "PSSTF1" puis, pour chaque morceau : IV (12 octets) + morceau chiffré (+16 octets).
    // Chaque morceau est lié à son numéro et sait s'il est le dernier :
    // impossible d'en retirer, d'en déplacer ou de couper le fichier sans
    // que le déchiffrement échoue.

    private val FILE_MAGIC = "PSSTF1".toByteArray(Charsets.US_ASCII)
    private const val CHUNK_SIZE = 1024 * 1024
    private const val TAG_SIZE = TAG_BITS / 8
    private const val ENCRYPTED_CHUNK_SIZE = IV_SIZE + CHUNK_SIZE + TAG_SIZE

    // Lit jusqu'à remplir le tableau (ou jusqu'à la fin du fichier).
    private fun readFully(input: InputStream, buffer: ByteArray): Int {
        var total = 0
        while (total < buffer.size) {
            val n = input.read(buffer, total, buffer.size - total)
            if (n < 0) break
            total += n
        }
        return total
    }

    private fun chunkAad(index: Long, isLast: Boolean): ByteArray =
        ByteBuffer.allocate(9).putLong(index).put(if (isLast) 1 else 0).array()

    // Vrai si le fichier a déjà été chiffré par PSST.
    fun isEncryptedFile(file: File): Boolean {
        if (!file.exists() || file.length() < FILE_MAGIC.size) return false
        val head = ByteArray(FILE_MAGIC.size)
        file.inputStream().use { readFully(it, head) }
        return head.contentEquals(FILE_MAGIC)
    }

    // Chiffre tout le contenu de input vers output (ne ferme pas les flux).
    fun encryptStream(input: InputStream, output: OutputStream) {
        val key = getOrCreateKey()
        output.write(FILE_MAGIC)

        var current = ByteArray(CHUNK_SIZE)
        var currentLength = readFully(input, current)
        var index = 0L

        while (true) {
            val next = ByteArray(CHUNK_SIZE)
            val nextLength = if (currentLength < CHUNK_SIZE) 0 else readFully(input, next)
            val isLast = nextLength == 0

            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            cipher.updateAAD(chunkAad(index, isLast))
            output.write(cipher.iv)
            output.write(cipher.doFinal(current, 0, currentLength))

            if (isLast) break
            current = next
            currentLength = nextLength
            index++
        }
    }

    // Déchiffre tout le contenu de input vers output (ne ferme pas les flux).
    fun decryptStream(input: InputStream, output: OutputStream) {
        val key = getExistingKey()
        val head = ByteArray(FILE_MAGIC.size)
        if (readFully(input, head) != head.size || !head.contentEquals(FILE_MAGIC)) {
            throw IllegalArgumentException("Fichier non chiffré par PSST")
        }
        decryptChunks(key, input, output)
    }

    // Déchiffre les morceaux qui suivent l'en-tête, avec la clé donnée.
    private fun decryptChunks(key: SecretKey, input: InputStream, output: OutputStream) {
        var current = ByteArray(ENCRYPTED_CHUNK_SIZE)
        var currentLength = readFully(input, current)
        var index = 0L

        while (true) {
            if (currentLength < IV_SIZE + TAG_SIZE) {
                throw IllegalStateException("Pièce jointe tronquée")
            }
            val next = ByteArray(ENCRYPTED_CHUNK_SIZE)
            val nextLength =
                if (currentLength < ENCRYPTED_CHUNK_SIZE) 0 else readFully(input, next)
            val isLast = nextLength == 0

            val iv = current.copyOfRange(0, IV_SIZE)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
            cipher.updateAAD(chunkAad(index, isLast))
            output.write(cipher.doFinal(current, IV_SIZE, currentLength - IV_SIZE))

            if (isLast) break
            current = next
            currentLength = nextLength
            index++
        }
    }

    // Copie le contenu lisible d'une pièce jointe vers output :
    // déchiffré si elle est chiffrée, tel quel si elle date d'avant.
    fun copyAttachmentPlain(file: File, output: OutputStream) {
        file.inputStream().buffered().use { input ->
            if (isEncryptedFile(file)) decryptStream(input, output) else input.copyTo(output)
        }
    }

    // ---------- Sauvegarde protégée par mot de passe ----------
    //
    // Ici, pas de Keystore : la clé est fabriquée à partir du mot de passe
    // (PBKDF2, 600 000 tours pour ralentir qui voudrait deviner).
    // La sauvegarde est donc lisible sur n'importe quel téléphone,
    // mais UNIQUEMENT avec le bon mot de passe.
    // Format : "PSSTB2" + sel (16 octets) + nombre de tours (4 octets) + morceaux chiffrés.

    private val BACKUP_MAGIC = "PSSTB2".toByteArray(Charsets.US_ASCII)
    private const val SALT_SIZE = 16
    private const val PBKDF2_ITERATIONS = 600_000
    private const val MAX_ITERATIONS = 10_000_000

    private fun passwordKey(password: String, salt: ByteArray, iterations: Int): SecretKey {
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, 256)
        try {
            val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec).encoded
            return SecretKeySpec(bytes, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    // Vrai si ces premiers octets sont ceux d'une sauvegarde avec mot de passe.
    fun isPasswordBackup(head: ByteArray): Boolean =
        head.size >= BACKUP_MAGIC.size && BACKUP_MAGIC.indices.all { head[it] == BACKUP_MAGIC[it] }

    const val BACKUP_HEADER_PEEK = 6

    // Flux qui chiffre au fil de l'eau tout ce qu'on y écrit.
    // IMPORTANT : il faut appeler finish() à la fin. Sans finish(),
    // le fichier est volontairement invalide (sauvegarde interrompue).
    class PasswordEncryptingStream(
        private val out: OutputStream,
        password: String
    ) : OutputStream() {
        private val random = SecureRandom()
        private val key: SecretKey
        private val buffer = ByteArray(CHUNK_SIZE)
        private var length = 0
        private var index = 0L
        private var finished = false

        init {
            val salt = ByteArray(SALT_SIZE).also { random.nextBytes(it) }
            key = passwordKey(password, salt, PBKDF2_ITERATIONS)
            out.write(BACKUP_MAGIC)
            out.write(salt)
            out.write(ByteBuffer.allocate(4).putInt(PBKDF2_ITERATIONS).array())
        }

        private fun emit(isLast: Boolean) {
            val iv = ByteArray(IV_SIZE).also { random.nextBytes(it) }
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
            cipher.updateAAD(chunkAad(index, isLast))
            out.write(iv)
            out.write(cipher.doFinal(buffer, 0, length))
            length = 0
            index++
        }

        override fun write(b: Int) {
            write(byteArrayOf(b.toByte()), 0, 1)
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            check(!finished) { "Sauvegarde déjà terminée" }
            var offset = off
            var remaining = len
            while (remaining > 0) {
                // Un morceau plein n'est écrit que quand on sait qu'il y a une suite.
                if (length == CHUNK_SIZE) emit(isLast = false)
                val n = minOf(remaining, CHUNK_SIZE - length)
                System.arraycopy(b, offset, buffer, length, n)
                length += n
                offset += n
                remaining -= n
            }
        }

        override fun flush() {
            out.flush()
        }

        // Écrit le dernier morceau. À appeler une seule fois, à la toute fin.
        fun finish() {
            if (finished) return
            emit(isLast = true)
            finished = true
            out.flush()
        }

        override fun close() {
            out.close()
        }
    }

    // Déchiffre une sauvegarde avec mot de passe vers output.
    // Un mauvais mot de passe provoque une javax.crypto.AEADBadTagException.
    fun decryptPasswordBackup(input: InputStream, password: String, output: OutputStream) {
        val head = ByteArray(BACKUP_MAGIC.size)
        if (readFully(input, head) != head.size || !isPasswordBackup(head)) {
            throw IllegalArgumentException("Ce n'est pas une sauvegarde PSST protégée")
        }
        val salt = ByteArray(SALT_SIZE)
        val iterationsBytes = ByteArray(4)
        if (readFully(input, salt) != SALT_SIZE || readFully(input, iterationsBytes) != 4) {
            throw IllegalStateException("Sauvegarde tronquée")
        }
        val iterations = ByteBuffer.wrap(iterationsBytes).int
        if (iterations < 1 || iterations > MAX_ITERATIONS) {
            throw IllegalStateException("Sauvegarde invalide")
        }
        decryptChunks(passwordKey(password, salt, iterations), input, output)
    }
}
