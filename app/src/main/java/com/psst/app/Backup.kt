package com.psst.app

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import java.io.File
import java.io.InputStream
import javax.crypto.AEADBadTagException
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

// Résultat d'une restauration, pour afficher le bon message.
enum class RestoreResult { OK, NEEDS_PASSWORD, WRONG_PASSWORD, INVALID }

// Vrai si le fichier choisi est une sauvegarde protégée par mot de passe.
fun isPasswordProtectedBackup(context: Context, source: Uri): Boolean {
    return try {
        context.contentResolver.openInputStream(source)?.use { input ->
            val head = ByteArray(PsstCrypto.BACKUP_HEADER_PEEK)
            var total = 0
            while (total < head.size) {
                val n = input.read(head, total, head.size - total)
                if (n < 0) break
                total += n
            }
            PsstCrypto.isPasswordBackup(head.copyOf(total))
        } ?: false
    } catch (_: Exception) {
        false
    }
}

// Crée une sauvegarde (notes, rappels, pièces jointes) protégée par
// mot de passe, à l'emplacement choisi par l'utilisateur.
// À l'intérieur, c'est un zip, entièrement chiffré avec le mot de passe.
fun exportBackup(context: Context, destination: Uri, password: String): Boolean {
    return try {
        context.contentResolver.openOutputStream(destination)?.use { out ->
            val encrypted = PsstCrypto.PasswordEncryptingStream(out, password)
            val zip = ZipOutputStream(encrypted)
            run {

                // Petit fichier d'identification, utile pour l'import.
                zip.putNextEntry(ZipEntry("psst_backup.txt"))
                zip.write("PSST backup v1".toByteArray(Charsets.UTF_8))
                zip.closeEntry()

                // Notes et rappels.
                // Ils sont déchiffrés ici, pour que la sauvegarde reste
                // lisible sur un autre téléphone.
                listOf("psst_notes.json", "psst_reminders.json").forEach { name ->
                    val text = readFileSafely(context, name)
                    if (text != null) {
                        zip.putNextEntry(ZipEntry(name))
                        zip.write(text.toByteArray(Charsets.UTF_8))
                        zip.closeEntry()
                    }
                }

                // Pièces jointes.
                val attachments = File(context.filesDir, "attachments")
                attachments.listFiles()
                    ?.filter { it.isFile && !it.name.endsWith(".psst-tmp") }
                    ?.forEach { file ->
                        // Déchiffrée pour rester lisible sur un autre téléphone.
                        zip.putNextEntry(ZipEntry("attachments/${file.name}"))
                        PsstCrypto.copyAttachmentPlain(file, zip)
                        zip.closeEntry()
                    }
            }
            // On termine le zip, puis le chiffrement (dernier morceau).
            zip.finish()
            zip.flush()
            encrypted.finish()
            zip.close()
            true
        } ?: false
    } catch (_: Exception) {
        false
    }
}

// Écrit un fichier restauré (chiffré) et
// supprime l'ancienne copie de secours.
private fun writeRestored(context: Context, fileName: String, content: String) {
    writeFileSafely(context, fileName, content)
    File(context.filesDir, "$fileName.bak").delete()
}

// Restaure une sauvegarde .zip : remplace TOUT (notes, rappels, pièces jointes).
// Le fichier est entièrement vérifié avant de toucher aux données actuelles.
// Accepte les nouvelles sauvegardes (avec mot de passe) et les anciennes (.zip simple).
fun restoreBackup(context: Context, source: Uri, password: String?): RestoreResult {
    val staging = File(context.cacheDir, "restore_staging")
    val decryptedZip = File(context.cacheDir, "restore_decrypted.zip")

    return try {
        staging.deleteRecursively()
        decryptedZip.delete()
        File(staging, "attachments").mkdirs()
        var hasMarker = false

        // 0. Sauvegarde protégée : on la déchiffre d'abord (dans le cache privé).
        val isProtected = isPasswordProtectedBackup(context, source)
        if (isProtected) {
            if (password.isNullOrEmpty()) return RestoreResult.NEEDS_PASSWORD
            try {
                context.contentResolver.openInputStream(source)?.use { input ->
                    decryptedZip.outputStream().use { output ->
                        PsstCrypto.decryptPasswordBackup(input.buffered(), password, output)
                    }
                } ?: return RestoreResult.INVALID
            } catch (_: AEADBadTagException) {
                return RestoreResult.WRONG_PASSWORD
            }
        }

        val zipSource: InputStream? = if (isProtected) {
            decryptedZip.inputStream()
        } else {
            context.contentResolver.openInputStream(source)
        }

        // 1. On extrait le zip dans un dossier temporaire.
        val opened = zipSource?.use { input ->
            ZipInputStream(input.buffered()).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    val name = entry.name
                    when {
                        entry.isDirectory -> {}

                        name == "psst_backup.txt" -> hasMarker = true

                        name == "psst_notes.json" ||
                                name == "psst_reminders.json" -> {
                            File(staging, name).outputStream().use { zip.copyTo(it) }
                        }

                        name.startsWith("attachments/") -> {
                            val fileName = name.removePrefix("attachments/")
                            val safe = fileName.isNotEmpty() &&
                                    !fileName.contains('/') &&
                                    !fileName.contains('\\') &&
                                    !fileName.contains("..")
                            if (safe) {
                                File(staging, "attachments/$fileName")
                                    .outputStream().use { zip.copyTo(it) }
                            }
                        }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
            true
        } ?: false

        if (!opened || !hasMarker) return RestoreResult.INVALID

        // 2. On vérifie que les données sont lisibles.
        val notesFile = File(staging, "psst_notes.json")
        val remindersFile = File(staging, "psst_reminders.json")

        val attachmentsDir = File(context.filesDir, "attachments")

        val notesText = if (notesFile.exists()) {
            val array = JSONArray(notesFile.readText(Charsets.UTF_8))
            // Les chemins des pièces jointes sont recalculés pour ce téléphone.
            for (i in 0 until array.length()) {
                val note = array.getJSONObject(i)
                val oldPath = note.optString("attachmentPath", "")
                if (oldPath.isNotBlank()) {
                    note.put(
                        "attachmentPath",
                        File(attachmentsDir, File(oldPath).name).absolutePath
                    )
                }
            }
            array.toString()
        } else {
            "[]"
        }

        val remindersText = if (remindersFile.exists()) {
            val text = remindersFile.readText(Charsets.UTF_8)
            JSONArray(text) // vérifie que c'est valide
            text
        } else {
            "[]"
        }

        // 3. Tout est valide : on remplace les données actuelles.
        // Si les données actuelles sont illisibles, on les met d'abord
        // de côté (renommées, jamais effacées).
        checkDataHealth(context)?.let { problem ->
            if (problem.notes) setAsideDataFile(context, "psst_notes.json")
            if (problem.reminders) setAsideDataFile(context, "psst_reminders.json")
        }
        loadReminders(context).forEach { cancelReminder(context, it) }

        attachmentsDir.deleteRecursively()
        attachmentsDir.mkdirs()
        // Les pièces jointes restaurées sont chiffrées en arrivant.
        File(staging, "attachments").listFiles()?.forEach { source ->
            source.inputStream().use { input ->
                File(attachmentsDir, source.name).outputStream().use { output ->
                    PsstCrypto.encryptStream(input, output)
                }
            }
        }

        writeRestored(context, "psst_notes.json", notesText)
        writeRestored(context, "psst_reminders.json", remindersText)

        // 4. On reprogramme les alarmes des rappels à venir.
        loadReminders(context)
            .filter { !it.isCompleted }
            .forEach { scheduleReminder(context, it) }

        RestoreResult.OK
    } catch (_: Exception) {
        RestoreResult.INVALID
    } finally {
        staging.deleteRecursively()
        decryptedZip.delete()
    }
}