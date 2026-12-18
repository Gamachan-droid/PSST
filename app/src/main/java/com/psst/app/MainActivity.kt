
package com.psst.app
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import android.content.Context
import android.provider.Settings
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import android.widget.Toast
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.psst.app.ui.theme.PSSTTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.foundation.background
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.outlined.NotificationAdd
import android.app.AlarmManager
import androidx.compose.material3.FilterChip
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog as ComposeDatePickerDialog
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.material3.ExperimentalMaterial3Api

private const val NOTES_FILE = "psst_notes.json"
private const val REMINDERS_FILE = "psst_reminders.json"
private const val ATTACHMENTS_DIR = "attachments"
// Une palette = l'ensemble des couleurs de PSST pour un thème.
private class PsstPalette(
    val cream: Color,
    val forest: Color,
    val brass: Color,
    val ink: Color,
    val sage: Color,
    val warmGrey: Color,
    val surface: Color,
    val accent: Color,
    val onAccent: Color,
    val edge: Color
)

private val LightPalette = PsstPalette(
    cream = Color(0xFFF5F1E8),
    forest = Color(0xFF263D32),
    brass = Color(0xFFD7C6A5),
    ink = Color(0xFF343630),
    sage = Color(0xFFD3E3D3),
    warmGrey = Color(0xFFE7D8C0),
    surface = Color(0xFFFFFFFF),
    accent = Color(0xFF263D32),
    onAccent = Color(0xFFFFFFFF),
    edge = Color(0x00000000)
)

private val DarkPalette = PsstPalette(
    cream = Color(0xFF141A16),
    sage = Color(0xFF304235),
    warmGrey = Color(0xFF3D3A31),
    surface = Color(0xFF2E3B33),
    forest = Color(0xFFC9DBC9),
    brass = Color(0xFFD7C6A5),
    ink = Color(0xFFECE6D8),
    accent = Color(0xFF3F5A49),
    onAccent = Color(0xFFF5F1E8),
    edge = Color(0x00000000)
)

// La palette active, partagée par tout l'écran.
private val LocalPalette = staticCompositionLocalOf { LightPalette }

private val Cream: Color @Composable get() = LocalPalette.current.cream
private val Forest: Color @Composable get() = LocalPalette.current.forest
private val Brass: Color @Composable get() = LocalPalette.current.brass
private val Ink: Color @Composable get() = LocalPalette.current.ink
private val Sage: Color @Composable get() = LocalPalette.current.sage
private val WarmGrey: Color @Composable get() = LocalPalette.current.warmGrey
private val Surface: Color @Composable get() = LocalPalette.current.surface
private val Accent: Color @Composable get() = LocalPalette.current.accent
private val OnAccent: Color @Composable get() = LocalPalette.current.onAccent
private val Edge: Color @Composable get() = LocalPalette.current.edge
enum class Screen {
    Home,
    Personal,
    Professional,
    Reminders,
    Settings
}


data class NoteItem(
    val id: Int,
    val title: String,
    val body: String,
    val space: Screen,
    val updatedAt: Long = System.currentTimeMillis(),
    val attachmentName: String? = null,
    val attachmentPath: String? = null,
    val attachmentMimeType: String? = null
) {
    val hasAttachment: Boolean
        get() = !attachmentPath.isNullOrBlank()
}

enum class ReminderRepeat {
    NEVER,
    DAILY,
    WEEKLY,
    MONTHLY,
    CUSTOM_DAYS
}

data class ReminderItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val dueAt: Long,
    val repeat: ReminderRepeat = ReminderRepeat.NEVER,
    val repeatDays: List<Int> = emptyList(),
    val linkedNoteId: Int? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val isCompleted: Boolean = false,
    val completedAt: Long? = null
)

private fun formatNoteUpdatedAt(timestamp: Long, todayFormat: String, yesterdayFormat: String): String {
    val noteCalendar = Calendar.getInstance().apply {
        timeInMillis = timestamp
    }
    val today = Calendar.getInstance()
    val yesterday = Calendar.getInstance().apply {
        add(Calendar.DAY_OF_YEAR, -1)
    }

    fun Calendar.isSameDayAs(other: Calendar): Boolean {
        return get(Calendar.YEAR) == other.get(Calendar.YEAR) &&
                get(Calendar.DAY_OF_YEAR) == other.get(Calendar.DAY_OF_YEAR)
    }

    val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestamp))

    return when {
        noteCalendar.isSameDayAs(today) -> String.format(todayFormat, time)
        noteCalendar.isSameDayAs(yesterday) -> String.format(yesterdayFormat, time)
        else -> SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(), "ddMMMMyyyy") + " · HH:mm", Locale.getDefault())
            .format(Date(timestamp))
    }
}

private fun queryDisplayName(context: Context, uri: Uri): String {
    return try {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (nameIndex != -1 && cursor.moveToFirst()) {
                cursor.getString(nameIndex)
            } else {
                null
            }
        } ?: "piece_jointe"
    } catch (_: Exception) {
        "piece_jointe"
    }
}

private fun importAttachmentToLocal(
    context: Context,
    sourceUri: Uri
): Triple<String, String, String?>? {
    return try {
        val dir = File(context.filesDir, ATTACHMENTS_DIR).apply {
            if (!exists()) mkdirs()
        }
        val displayName = queryDisplayName(context, sourceUri)
        val extension = displayName.substringAfterLast('.', missingDelimiterValue = "")
            .takeIf { it.isNotBlank() && it.length <= 10 }
            ?.let { ".$it" }
            ?: ""
        val storedFile = File(dir, "${UUID.randomUUID()}$extension")

        // La pièce jointe est chiffrée pendant la copie.
        try {
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(storedFile).use { output ->
                    PsstCrypto.encryptStream(input, output)
                }
            } ?: return null
        } catch (e: Exception) {
            storedFile.delete()
            throw e
        }

        val mimeType = context.contentResolver.getType(sourceUri)
        Triple(displayName, storedFile.absolutePath, mimeType)
    } catch (_: Exception) {
        null
    }
}

private fun deleteAttachmentFile(path: String?) {
    if (path.isNullOrBlank()) return
    try {
        val file = File(path)
        if (file.exists()) {
            file.delete()
        }
    } catch (_: Exception) {
        // Ignore cleanup failure
    }
}

private fun resolveMimeType(path: String, mimeType: String?): String {
    if (!mimeType.isNullOrBlank() && mimeType != "*/*") {
        return mimeType
    }
    return when (path.substringAfterLast('.', "").lowercase()) {
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "pdf" -> "application/pdf"
        "txt" -> "text/plain"
        else -> "*/*"
    }
}

private const val OPEN_ATTACHMENTS_DIR = "open_attachments"

// Efface les copies lisibles temporaires des pièces jointes.
fun clearOpenedAttachments(context: Context) {
    File(context.cacheDir, OPEN_ATTACHMENTS_DIR).deleteRecursively()
}

// Migration : chiffre les pièces jointes encore en clair, une par une.
// Chaque fichier est d'abord chiffré à côté, puis relu et comparé à
// l'original. L'original n'est remplacé que si tout est identique.
fun migrateAttachmentsToEncryption(context: Context) {
    val dir = File(context.filesDir, ATTACHMENTS_DIR)
    val files = dir.listFiles() ?: return

    // Restes d'une migration interrompue.
    files.filter { it.name.endsWith(".psst-tmp") }.forEach { it.delete() }

    files.filter { it.isFile && !it.name.endsWith(".psst-tmp") }.forEach { file ->
        val temp = File(dir, file.name + ".psst-tmp")
        try {
            if (PsstCrypto.isEncryptedFile(file)) return@forEach

            temp.outputStream().use { output ->
                file.inputStream().use { input -> PsstCrypto.encryptStream(input, output) }
                output.fd.sync()
            }

            // Vérification : le déchiffrement redonne exactement l'original.
            val originalHash = java.security.MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    originalHash.update(buffer, 0, n)
                }
            }
            val checkHash = java.security.MessageDigest.getInstance("SHA-256")
            val hashingStream = object : java.io.OutputStream() {
                override fun write(b: Int) = checkHash.update(b.toByte())
                override fun write(b: ByteArray, off: Int, len: Int) =
                    checkHash.update(b, off, len)
            }
            temp.inputStream().use { PsstCrypto.decryptStream(it, hashingStream) }

            if (originalHash.digest().contentEquals(checkHash.digest()) && file.exists()) {
                if (!temp.renameTo(file)) temp.delete()
            } else {
                temp.delete()
            }
        } catch (_: Exception) {
            // On laisse l'original intact ; nouvel essai au prochain démarrage.
            temp.delete()
        }
    }
}

private fun openAttachmentFile(
    context: Context,
    path: String,
    mimeType: String?
): Boolean {
    return try {
        val file = File(path)
        if (!file.exists()) return false

        // Les autres applis ne savent pas lire un fichier chiffré :
        // on prépare une copie lisible, temporaire, dans le cache privé de PSST.
        // Elle est effacée à la prochaine ouverture et au démarrage de l'appli.
        clearOpenedAttachments(context)
        val openDir = File(context.cacheDir, OPEN_ATTACHMENTS_DIR).apply { mkdirs() }
        val readable = File(openDir, file.name)
        FileOutputStream(readable).use { output ->
            PsstCrypto.copyAttachmentPlain(file, output)
        }

        val authority = "${context.packageName}.fileprovider"
        val contentUri = FileProvider.getUriForFile(context, authority, readable)
        val resolvedMime = resolveMimeType(path, mimeType)

        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, resolvedMime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    } catch (_: Exception) {
        false
    }
}
// Écrit un fichier de façon sûre : temporaire, copie de secours, puis remplacement.
// Le contenu est chiffré avant d'être écrit sur le disque.
// Protection : si le fichier actuel ET sa copie de secours sont illisibles,
// on refuse d'écrire (UnreadableDataException) pour ne jamais les écraser.
fun writeFileSafely(context: Context, fileName: String, content: String) {
    val target = File(context.filesDir, fileName)
    val temp = File(context.filesDir, "$fileName.tmp")
    val backup = File(context.filesDir, "$fileName.bak")

    val targetReadable = readValidJson(target) != null
    if (
        !targetReadable &&
        (target.exists() || backup.exists()) &&
        readValidJson(backup) == null
    ) {
        throw UnreadableDataException(fileName)
    }

    // 1. On écrit tout dans le fichier temporaire et on force l'écriture sur le disque.
    FileOutputStream(temp).use { output ->
        output.write(PsstCrypto.encryptText(content))
        output.fd.sync()
    }

    // 2. On garde l'ancienne version comme copie de secours
    //    (seulement si elle est lisible, pour ne pas abîmer une bonne copie).
    if (targetReadable) {
        target.copyTo(backup, overwrite = true)
    }

    // 3. On remplace le fichier principal par le nouveau.
    if (!temp.renameTo(target)) {
        temp.copyTo(target, overwrite = true)
        temp.delete()
    }
}

// Lit le contenu d'un fichier : déchiffré s'il est chiffré,
// tel quel s'il date d'avant le chiffrement.
private fun readMaybeEncrypted(file: File): String {
    val bytes = file.readBytes()
    return if (PsstCrypto.isEncrypted(bytes)) {
        PsstCrypto.decryptText(bytes)
    } else {
        String(bytes, Charsets.UTF_8)
    }
}

// Contenu du fichier s'il existe et contient une liste JSON valide, sinon null.
private fun readValidJson(file: File): String? {
    if (!file.exists()) return null
    return try {
        val text = readMaybeEncrypted(file)
        JSONArray(text) // vérifie que le contenu est valide
        text
    } catch (_: Exception) {
        null
    }
}

// Lit un fichier de façon prudente.
// Renvoie null si le fichier n'existe pas (première utilisation).
// Essaie le fichier principal, puis sa copie de secours.
// Si les deux sont illisibles : UnreadableDataException.
// Les fichiers ne sont jamais déplacés ni effacés ici.
fun readFileSafely(context: Context, fileName: String): String? {
    val target = File(context.filesDir, fileName)
    val backup = File(context.filesDir, "$fileName.bak")

    if (!target.exists() && !backup.exists()) return null

    readValidJson(target)?.let { return it }
    readValidJson(backup)?.let { return it }

    throw UnreadableDataException(fileName)
}
// Migration vers le chiffrement : si un fichier est encore en clair,
// on le relit, on le réécrit chiffré, puis on remplace sa copie de
// secours (.bak) en clair par une copie chiffrée.
// En cas de problème, on ne touche à rien : l'ancien fichier reste lisible.
@Synchronized
fun migrateDataToEncryption(context: Context) {
    listOf(NOTES_FILE, REMINDERS_FILE).forEach { name ->
        try {
            val target = File(context.filesDir, name)
            val backup = File(context.filesDir, "$name.bak")
            val targetPlain = target.exists() &&
                    !PsstCrypto.isEncrypted(target.readBytes())
            val backupPlain = backup.exists() &&
                    !PsstCrypto.isEncrypted(backup.readBytes())
            if (!targetPlain && !backupPlain) return@forEach

            val text = readFileSafely(context, name) ?: return@forEach
            writeFileSafely(context, name, text)

            // Vérification : le nouveau fichier se relit bien.
            val check = readMaybeEncrypted(target)
            if (check != text) return@forEach

            // La copie de secours devient la version chiffrée.
            target.copyTo(backup, overwrite = true)
            File(context.filesDir, "$name.tmp").delete()
        } catch (_: Exception) {
            // On réessaiera au prochain démarrage.
        }
    }
}

// Notes enregistrées, ou null si elles existent mais sont illisibles.
fun loadNotesOrNull(context: Context): List<NoteItem>? {
    return try {
        val content = readFileSafely(context, NOTES_FILE)
            ?: return emptyList()

        val array = JSONArray(content)
        val fallbackTime = System.currentTimeMillis()

        List(array.length()) { index ->
            val item = array.getJSONObject(index)
            val rawSpace = item.optString("space", Screen.Personal.name)
            val parsedSpace = try {
                Screen.valueOf(rawSpace)
            } catch (_: IllegalArgumentException) {
                Screen.Personal
            }

            NoteItem(
                id = item.getInt("id"),
                title = item.optString("title", ""),
                body = item.optString("body", ""),
                space = parsedSpace,
                updatedAt = item.optLong("updatedAt", fallbackTime),
                attachmentName = item.optString("attachmentName", "").ifBlank { null },
                attachmentPath = item.optString("attachmentPath", "").ifBlank { null },
                attachmentMimeType = item.optString("attachmentMimeType", "").ifBlank { null }
            )
        }
    } catch (_: Exception) {
        null
    }
}

// Attention : renvoie une liste vide si les notes sont illisibles.
// Au démarrage, checkDataHealth() vérifie cela avant tout.
private fun loadNotes(context: Context): List<NoteItem> =
    loadNotesOrNull(context) ?: emptyList()

private suspend fun saveNotes(
    context: Context,
    notes: List<NoteItem>
) {
    withContext(Dispatchers.IO) {
        val array = JSONArray()

        notes.forEach { note ->
            val item = JSONObject().apply {
                put("id", note.id)
                put("title", note.title)
                put("body", note.body)
                put("space", note.space.name)
                put("updatedAt", note.updatedAt)
                if (note.attachmentName != null) put("attachmentName", note.attachmentName)
                if (note.attachmentPath != null) put("attachmentPath", note.attachmentPath)
                if (note.attachmentMimeType != null) put("attachmentMimeType", note.attachmentMimeType)
            }
            array.put(item)
        }

        try {
            writeFileSafely(context, NOTES_FILE, array.toString())
        } catch (_: UnreadableDataException) {
            // Notes illisibles : on n'écrase rien.
        }
    }
}
// Rappels enregistrés, ou null s'ils existent mais sont illisibles.
fun loadRemindersOrNull(context: Context): List<ReminderItem>? {
    return try {
        val content = readFileSafely(context, REMINDERS_FILE)
            ?: return emptyList()

        val array = JSONArray(content)

        List(array.length()) { index ->
            val item = array.getJSONObject(index)

            val repeat = try {
                ReminderRepeat.valueOf(
                    item.optString("repeat", ReminderRepeat.NEVER.name)
                )
            } catch (_: IllegalArgumentException) {
                ReminderRepeat.NEVER
            }

            val daysArray = item.optJSONArray("repeatDays")
            val days = if (daysArray != null) {
                List(daysArray.length()) { dayIndex ->
                    daysArray.getInt(dayIndex)
                }
            } else {
                emptyList()
            }

            val noteId = if (
                item.isNull("linkedNoteId")
            ) {
                null
            } else {
                item.optInt("linkedNoteId")
            }

            val completedAt = if (
                item.isNull("completedAt")
            ) {
                null
            } else {
                item.optLong("completedAt")
            }

            ReminderItem(
                id = item.optString("id"),
                title = item.optString("title"),
                dueAt = item.optLong("dueAt"),
                repeat = repeat,
                repeatDays = days,
                linkedNoteId = noteId,
                createdAt = item.optLong("createdAt"),
                isCompleted = item.optBoolean("isCompleted", false),
                completedAt = completedAt
            )
        }
    } catch (_: Exception) {
        null
    }
}

// Attention : renvoie une liste vide si les rappels sont illisibles.
// Au démarrage, checkDataHealth() vérifie cela avant tout.
fun loadReminders(context: Context): List<ReminderItem> =
    loadRemindersOrNull(context) ?: emptyList()

// Vérifie que les notes et les rappels sont lisibles.
// Renvoie null si tout va bien, sinon une description du problème.
fun checkDataHealth(context: Context): DataProblem? {
    val notesBad = loadNotesOrNull(context) == null
    val remindersBad = loadRemindersOrNull(context) == null
    if (notesBad || remindersBad) {
        val kind = if (PsstCrypto.hasKey()) DataProblemKind.DAMAGED else DataProblemKind.KEY_LOST
        return DataProblem(kind, notes = notesBad, reminders = remindersBad)
    }

    // Plus de fichier, mais des fichiers abîmés mis de côté
    // par une ancienne version de PSST : on le signale aussi.
    fun lostEarlier(name: String): Boolean =
        !File(context.filesDir, name).exists() &&
                !File(context.filesDir, "$name.bak").exists() &&
                hasSetAsideFiles(context, name)

    val notesAside = lostEarlier(NOTES_FILE)
    val remindersAside = lostEarlier(REMINDERS_FILE)
    if (notesAside || remindersAside) {
        return DataProblem(DataProblemKind.SET_ASIDE, notes = notesAside, reminders = remindersAside)
    }
    return null
}

// « Repartir de zéro » : les fichiers concernés sont mis de côté
// (renommés, pas effacés), puis remplacés par des listes vides.
// Renvoie false si l'écriture a échoué.
fun resetUnreadableData(context: Context, problem: DataProblem): Boolean {
    return try {
        if (problem.notes) {
            setAsideDataFile(context, NOTES_FILE)
            writeFileSafely(context, NOTES_FILE, "[]")
        }
        if (problem.reminders) {
            setAsideDataFile(context, REMINDERS_FILE)
            writeFileSafely(context, REMINDERS_FILE, "[]")
        }
        true
    } catch (_: Exception) {
        false
    }
}
suspend fun saveReminders(
    context: Context,
    reminders: List<ReminderItem>
) {
    withContext(Dispatchers.IO) {
        val array = JSONArray()

        reminders.forEach { reminder ->
            val item = JSONObject().apply {
                put("id", reminder.id)
                put("title", reminder.title)
                put("dueAt", reminder.dueAt)
                put("repeat", reminder.repeat.name)

                val daysArray = JSONArray()
                reminder.repeatDays.forEach { day ->
                    daysArray.put(day)
                }
                put("repeatDays", daysArray)

                if (reminder.linkedNoteId != null) {
                    put("linkedNoteId", reminder.linkedNoteId)
                } else {
                    put("linkedNoteId", JSONObject.NULL)
                }

                put("createdAt", reminder.createdAt)
                put("isCompleted", reminder.isCompleted)

                if (reminder.completedAt != null) {
                    put("completedAt", reminder.completedAt)
                } else {
                    put("completedAt", JSONObject.NULL)
                }
            }

            array.put(item)
        }
        try {
            writeFileSafely(context, REMINDERS_FILE, array.toString())
        } catch (_: UnreadableDataException) {
            // Rappels illisibles : on n'écrase rien.
        }
    }
}
class MainActivity : ComponentActivity() {

    // Action demandée par un widget (nouvelle note ou nouveau rappel)
    private var widgetAction by mutableStateOf<String?>(null)

    // Verrouillage : vrai tant que le bon code n'a pas été tapé.
    private var isLocked by mutableStateOf(false)

    // Problème de lecture des données (null = tout va bien).
    private var dataProblem by mutableStateOf<DataProblem?>(null)
    // Moment où l'appli est passée en arrière-plan (0 = elle est visible).
    private var backgroundSince = 0L

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("psst_locked", isLocked)
    }

    // Quand le verrouillage est actif, l'aperçu de PSST dans l'écran
    // des applis récentes est masqué (Android 13 et plus).
    // Les captures d'écran restent possibles.
    private fun updateRecentsPreview() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            setRecentsScreenshotEnabled(!AppLock.isEnabled(this))
        }
    }

    override fun onResume() {
        super.onResume()
        updateRecentsPreview()
    }

    override fun onPause() {
        updateRecentsPreview()
        super.onPause()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            backgroundSince = android.os.SystemClock.elapsedRealtime()
        }
    }

    override fun onStart() {
        super.onStart()
        if (backgroundSince != 0L) {
            val away = android.os.SystemClock.elapsedRealtime() - backgroundSince
            if (away > AppLock.LOCK_DELAY_MS && AppLock.isEnabled(this)) {
                isLocked = true
            }
            backgroundSince = 0L
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        widgetAction = intent.action
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Avant tout : les données sont-elles lisibles ?
        // (Fait en premier, avant que quoi que ce soit ne puisse écrire.)
        dataProblem = checkDataHealth(this)

        clearOpenedAttachments(this)
        if (dataProblem == null) {
            // Chiffre une seule fois les anciens fichiers restés en clair.
            // Sans effet si tout est déjà chiffré.
            migrateDataToEncryption(this)
            val appContext = applicationContext
            Thread { migrateAttachmentsToEncryption(appContext) }.start()
        }

        if (savedInstanceState == null) {
            widgetAction = intent?.action
        }

        // Au démarrage, l'appli est verrouillée si un code est défini.
        isLocked = if (savedInstanceState == null) {
            AppLock.isEnabled(this)
        } else {
            savedInstanceState.getBoolean("psst_locked", false) && AppLock.isEnabled(this)
        }

        setContent {

            var showExactAlarmDialog by remember {
                mutableStateOf(false)
            }

            val notificationPermissionLauncher =
                rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) { }

            LaunchedEffect(Unit) {

                if (
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                    PackageManager.PERMISSION_GRANTED
                ) {
                    notificationPermissionLauncher.launch(
                        Manifest.permission.POST_NOTIFICATIONS
                    )
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val alarmManager =
                        getSystemService(AlarmManager::class.java)

                    if (!alarmManager.canScheduleExactAlarms()) {
                        showExactAlarmDialog = true
                    }
                }
            }

            val prefs = getSharedPreferences("psst_prefs", Context.MODE_PRIVATE)
            var themeMode by remember {
                mutableStateOf(prefs.getString("theme_mode", "AUTO") ?: "AUTO")
            }
            val useDark = when (themeMode) {
                "DARK" -> true
                "LIGHT" -> false
                else -> isSystemInDarkTheme()
            }

            PSSTTheme(darkTheme = useDark) {
                CompositionLocalProvider(
                    LocalPalette provides if (useDark) DarkPalette else LightPalette
                ) {

                    Box(modifier = Modifier.fillMaxSize()) {
                        val problem = dataProblem
                        if (problem != null) {
                            // Données illisibles : on explique au lieu d'afficher une appli vide.
                            DataProblemScreen(
                                problem = problem,
                                onRecheck = {
                                    dataProblem = checkDataHealth(this@MainActivity)
                                    dataProblem == null
                                }
                            )
                        } else {
                            PsstApp(
                                widgetAction = widgetAction,
                                onWidgetActionHandled = { widgetAction = null },
                                themeMode = themeMode,
                                onThemeModeChange = { newMode ->
                                    themeMode = newMode
                                    prefs.edit().putString("theme_mode", newMode).apply()
                                }
                            )
                        }

                        if (isLocked) {
                            if (AppLock.mode(this@MainActivity) == AppLock.MODE_BIOMETRIC) {
                                BiometricLockScreen(onUnlocked = { isLocked = false })
                            } else {
                                PinLockScreen(onUnlocked = { isLocked = false })
                            }
                        }
                    }

                    if (showExactAlarmDialog && !isLocked) {
                        AlertDialog(
                            onDismissRequest = {
                                showExactAlarmDialog = false
                            },
                            title = {
                                Text(stringResource(R.string.exact_alarm_title))
                            },
                            text = {
                                Text(
                                    stringResource(R.string.exact_alarm_text)
                                )
                            },
                            confirmButton = {
                                TextButton(
                                    onClick = {
                                        showExactAlarmDialog = false

                                        val intent = Intent(
                                            Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM
                                        ).apply {
                                            data = Uri.parse("package:$packageName")
                                        }

                                        startActivity(intent)
                                    }
                                ) {
                                    Text(stringResource(R.string.open_settings))
                                }
                            },
                            dismissButton = {
                                TextButton(
                                    onClick = {
                                        showExactAlarmDialog = false
                                    }
                                ) {
                                    Text(stringResource(R.string.later))
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PsstApp(
    widgetAction: String? = null,
    onWidgetActionHandled: () -> Unit = {},
    themeMode: String = "AUTO",
    onThemeModeChange: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val res = LocalResources.current
    var reminders by remember {
        mutableStateOf(loadReminders(context))
    }

    var currentScreen by remember { mutableStateOf(Screen.Home) }
    var searchQuery by remember { mutableStateOf("") }
    var openReminderFormOnStart by remember { mutableStateOf(false) }

    val notes = remember {
        mutableStateListOf<NoteItem>().apply {
            addAll(
                loadNotes(context).filterNot { note ->
                    note.title in listOf(
                        "Bienvenue dans PSST",
                        "Mes idées",
                        "Notes de réunion",
                        "Idées projet"
                    )
                }
            )
        }
    }

    val notesSnapshot = notes.toList()

    LaunchedEffect(notesSnapshot) {
        saveNotes(context, notesSnapshot)
    }

    var editingNoteId by remember { mutableStateOf<Int?>(null) }
    var isEditing by remember { mutableStateOf(false) }
    var draftTitle by remember { mutableStateOf("") }
    var draftBody by remember { mutableStateOf("") }
    var draftSpace by remember { mutableStateOf(Screen.Personal) }
    var draftAttachmentName by remember { mutableStateOf<String?>(null) }
    var draftAttachmentPath by remember { mutableStateOf<String?>(null) }
    var draftAttachmentMime by remember { mutableStateOf<String?>(null) }
    var attachmentMessage by remember { mutableStateOf<String?>(null) }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val imported = importAttachmentToLocal(context, uri)

            if (imported != null) {
                // On mémorise l'ancien fichier
                val oldAttachmentPath = draftAttachmentPath

                // On installe la nouvelle pièce jointe
                draftAttachmentName = imported.first
                draftAttachmentPath = imported.second
                draftAttachmentMime = imported.third
                attachmentMessage = null

                // On supprime l'ancienne copie seulement après le succès
                if (!oldAttachmentPath.isNullOrBlank()) {
                    deleteAttachmentFile(oldAttachmentPath)
                }
            } else {
                // L'ancienne pièce jointe reste intacte
                attachmentMessage = res.getString(R.string.attachment_import_failed)
            }
        }
    }

    fun openNewNote(space: Screen) {
        draftTitle = ""
        draftBody = ""
        draftSpace = space
        draftAttachmentName = null
        draftAttachmentPath = null
        draftAttachmentMime = null
        attachmentMessage = null
        editingNoteId = null
        isEditing = true
    }

    fun openExistingNote(note: NoteItem) {
        editingNoteId = note.id
        isEditing = true
        draftTitle = note.title
        draftBody = note.body
        draftSpace = note.space
        draftAttachmentName = note.attachmentName
        draftAttachmentPath = note.attachmentPath
        draftAttachmentMime = note.attachmentMimeType
        attachmentMessage = null
    }

    fun persistDraftNow() {
        val hasContent = draftTitle.isNotBlank() ||
                draftBody.isNotBlank() ||
                !draftAttachmentPath.isNullOrBlank()
        val now = System.currentTimeMillis()
        val currentId = editingNoteId

        if (currentId == null) {
            if (hasContent) {
                val newId = (notes.maxOfOrNull { it.id } ?: 0) + 1
                notes.add(
                    NoteItem(
                        id = newId,
                        title = draftTitle,
                        body = draftBody,
                        space = draftSpace,
                        updatedAt = now,
                        attachmentName = draftAttachmentName,
                        attachmentPath = draftAttachmentPath,
                        attachmentMimeType = draftAttachmentMime
                    )
                )
                editingNoteId = newId
            }
        } else {
            val index = notes.indexOfFirst { it.id == currentId }
            if (index != -1) {
                val existing = notes[index]
                val changed = existing.title != draftTitle ||
                        existing.body != draftBody ||
                        existing.space != draftSpace ||
                        existing.attachmentPath != draftAttachmentPath
                if (changed) {
                    notes[index] = existing.copy(
                        title = draftTitle,
                        body = draftBody,
                        space = draftSpace,
                        updatedAt = now,
                        attachmentName = draftAttachmentName,
                        attachmentPath = draftAttachmentPath,
                        attachmentMimeType = draftAttachmentMime
                    )
                }
            }
        }
    }

    fun closeEditor() {
        persistDraftNow()
        editingNoteId = null
        isEditing = false
    }

    // Ouverture directe depuis un widget de l'écran d'accueil
    LaunchedEffect(widgetAction) {
        when (widgetAction) {
            ACTION_NEW_NOTE -> {
                if (isEditing) closeEditor()
                currentScreen = Screen.Home
                openNewNote(Screen.Personal)
                onWidgetActionHandled()
            }
            ACTION_NEW_REMINDER -> {
                if (isEditing) closeEditor()
                openReminderFormOnStart = true
                currentScreen = Screen.Reminders
                onWidgetActionHandled()
            }
        }
    }

    if (isEditing) {
        LaunchedEffect(draftTitle, draftBody, draftSpace, draftAttachmentPath, isEditing) {
            if (!isEditing) return@LaunchedEffect
            val hasContent = draftTitle.isNotBlank() ||
                    draftBody.isNotBlank() ||
                    !draftAttachmentPath.isNullOrBlank()
            if (editingNoteId == null && !hasContent) return@LaunchedEffect

            delay(500L)
            persistDraftNow()
        }

        NoteEditorScreen(
            title = draftTitle,
            body = draftBody,
            space = draftSpace,
            attachmentName = draftAttachmentName,
            attachmentPath = draftAttachmentPath,
            attachmentMessage = attachmentMessage,
            canDelete = editingNoteId != null,
            onTitleChange = { draftTitle = it },
            onBodyChange = { draftBody = it },
            onSpaceChange = { draftSpace = it },
            onPickAttachment = {
                filePickerLauncher.launch(arrayOf("image/*", "application/pdf", "*/*"))
            },
            onOpenAttachment = {
                val path = draftAttachmentPath
                if (!path.isNullOrBlank()) {
                    val opened = openAttachmentFile(context, path, draftAttachmentMime)
                    if (!opened) {
                        attachmentMessage = res.getString(R.string.attachment_no_app)
                    }
                }
            },
            onRemoveAttachment = {
                deleteAttachmentFile(draftAttachmentPath)
                draftAttachmentName = null
                draftAttachmentPath = null
                draftAttachmentMime = null
                attachmentMessage = null
            },
            onBack = { closeEditor() },
            onDelete = {
                val targetId = editingNoteId
                if (targetId != null) {
                    val noteToDelete = notes.find { it.id == targetId }
                    deleteAttachmentFile(noteToDelete?.attachmentPath)
                    notes.removeAll { it.id == targetId }
                }
                deleteAttachmentFile(draftAttachmentPath)
                editingNoteId = null
                isEditing = false
            },
            onSave = { closeEditor() }
        )
    } else {
        when (currentScreen) {
            Screen.Home -> HomeScreen(
                notes = notes,
                reminders = reminders,
                searchQuery = searchQuery,
                onSearchQueryChange = { searchQuery = it },
                onOpenNote = { note -> openExistingNote(note) },
                onOpenPersonal = { currentScreen = Screen.Personal },
                onOpenProfessional = { currentScreen = Screen.Professional },
                onNewNote = { openNewNote(Screen.Personal) },
                onOpenReminders = {
                    currentScreen = Screen.Reminders
                },
                onNewReminder = {
                    openReminderFormOnStart = true
                    currentScreen = Screen.Reminders
                },
                onOpenSettings = { currentScreen = Screen.Settings }
            )

            Screen.Personal -> SpaceScreen(
                title = stringResource(R.string.space_personal),
                background = Sage,
                notes = notes
                    .filter { it.space == Screen.Personal }
                    .sortedByDescending { it.updatedAt },
                onBack = { currentScreen = Screen.Home },
                onOpenNote = { note -> openExistingNote(note) },
                onNewNote = { openNewNote(Screen.Personal) },
                onOpenReminders = { currentScreen = Screen.Reminders },
                onOpenSettings = { currentScreen = Screen.Settings }
            )

            Screen.Professional -> SpaceScreen(
                title = stringResource(R.string.space_professional),
                background = WarmGrey,
                notes = notes
                    .filter { it.space == Screen.Professional }
                    .sortedByDescending { it.updatedAt },
                onBack = { currentScreen = Screen.Home },
                onOpenNote = { note -> openExistingNote(note) },
                onNewNote = { openNewNote(Screen.Professional) },
                onOpenReminders = { currentScreen = Screen.Reminders },
                onOpenSettings = { currentScreen = Screen.Settings }
            )
            Screen.Reminders -> RemindersScreen(
                startWithNewReminder = openReminderFormOnStart,
                onStartHandled = { openReminderFormOnStart = false },
                onOpenSettings = { currentScreen = Screen.Settings },
                onOpenNotes = {
                    reminders = loadReminders(context)
                    currentScreen = Screen.Home
                },
                onOpenNote = { note ->
                    openExistingNote(note)
                }
            )
            Screen.Settings -> SettingsScreen(
                themeMode = themeMode,
                onThemeModeChange = onThemeModeChange,
                onOpenNotes = { currentScreen = Screen.Home },
                onOpenReminders = { currentScreen = Screen.Reminders }
            )
            }
        }
    }

@Composable
fun HomeScreen(
    notes: List<NoteItem>,
    reminders: List<ReminderItem>,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onOpenNote: (NoteItem) -> Unit,
    onOpenPersonal: () -> Unit,
    onOpenProfessional: () -> Unit,
    onNewNote: () -> Unit,
    onOpenReminders: () -> Unit = {},
    onNewReminder: () -> Unit = {},
    onOpenSettings: () -> Unit = {}
) {
    val trimmedQuery = searchQuery.trim()

    val filteredNotes = remember(notes, trimmedQuery) {
        val sorted = notes.sortedByDescending { it.updatedAt }
        if (trimmedQuery.isEmpty()) {
            sorted
        } else {
            sorted.filter { note ->
                note.title.contains(trimmedQuery, ignoreCase = true) ||
                        note.body.contains(trimmedQuery, ignoreCase = true)
            }
        }
    }

    val upcomingReminders = reminders
        .filter { !it.isCompleted }
        .sortedBy { it.dueAt }

    Scaffold(
        containerColor = Cream,
        bottomBar = {
            BottomBar(
                selectedTab = "Notes",
                onRemindersClick = onOpenReminders,
                onSettingsClick = onOpenSettings
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp)
                    .padding(top = 28.dp, bottom = 110.dp)
            ) {
                Text(
                    text = "PSST",
                    color = Forest,
                    fontSize = 25.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Serif,
                    letterSpacing = 2.5.sp,
                    style = MaterialTheme.typography.headlineMedium.copy(
                        shadow = Shadow(
                            color = Color(0x88343D32),
                            offset = Offset(2.5f, 3f),
                            blurRadius = 3.5f
                        )
                    )
                )

                Spacer(modifier = Modifier.height(20.dp))

                SearchBar(
                    query = searchQuery,
                    onQueryChange = onSearchQueryChange
                )

                if (trimmedQuery.isEmpty()) {
                    Spacer(modifier = Modifier.height(28.dp))
                    SectionTitle(title = stringResource(R.string.my_spaces))
                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        SpaceCard(
                            title = stringResource(R.string.space_personal),
                            background = Sage,
                            icon = Icons.Outlined.Person,
                            onClick = onOpenPersonal,
                            modifier = Modifier.weight(1f)
                        )

                        SpaceCard(
                            title = stringResource(R.string.space_professional),
                            background = WarmGrey,
                            icon = Icons.Outlined.WorkOutline,
                            onClick = onOpenProfessional,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(modifier = Modifier.height(30.dp))
                    SectionTitle(title = stringResource(R.string.my_reminders))
                    Spacer(modifier = Modifier.height(12.dp))

                    if (upcomingReminders.isEmpty()) {
                        Text(
                            text = stringResource(R.string.no_reminders_yet),
                            color = Color.Gray,
                            fontSize = 14.sp
                        )
                    } else {
                        upcomingReminders.forEach { reminder ->
                            ReminderCard(
                                title = reminder.title,
                                date = SimpleDateFormat(
                                    android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(), "ddMMyyyy") + " · HH:mm",
                                    Locale.getDefault()
                                ).format(Date(reminder.dueAt))
                            )

                            Spacer(modifier = Modifier.height(12.dp))
                        }
                    }
                }

                Spacer(modifier = Modifier.height(30.dp))

                val sectionLabel = if (trimmedQuery.isEmpty()) {
                    stringResource(R.string.my_notes)
                } else {
                    stringResource(R.string.search_results, filteredNotes.size)
                }

                SectionTitle(title = sectionLabel)
                Spacer(modifier = Modifier.height(12.dp))

                if (filteredNotes.isEmpty()) {
                    Text(
                        text = if (trimmedQuery.isEmpty()) {
                            stringResource(R.string.no_notes_yet)
                        } else {
                            stringResource(R.string.no_notes_match, trimmedQuery)
                        },
                        color = Color.Gray,
                        fontSize = 14.sp
                    )
                } else {
                    filteredNotes.forEach { note ->
                        NoteCard(
                            title = note.title.ifBlank { stringResource(R.string.untitled) },
                            preview = note.body,
                            space = note.space,
                            hasAttachment = note.hasAttachment,
                            updatedAt = note.updatedAt,
                            onClick = { onOpenNote(note) }
                        )

                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }
            }
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 22.dp, bottom = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Bouton Rappel
                Surface(
                    modifier = Modifier
                        .size(52.dp)
                        .clickable(onClick = onNewReminder),
                    shape = CircleShape,
                    color = Brass,
                    shadowElevation = 7.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.NotificationAdd,
                            contentDescription = stringResource(R.string.new_reminder),
                            tint = Color(0xFF263D32),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                // Bouton Nouvelle note
                Surface(
                    modifier = Modifier
                        .size(66.dp)
                        .clickable(onClick = onNewNote),
                    shape = CircleShape,
                    color = Forest,
                    shadowElevation = 9.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "+",
                            color = Cream,
                            fontSize = 38.sp,
                            fontWeight = FontWeight.Light
                        )
                    }
                }
            }
        }
    }
}


@Composable
private fun SpaceScreen(
    title: String,
    background: Color,
    notes: List<NoteItem>,
    onBack: () -> Unit,
    onOpenNote: (NoteItem) -> Unit,
    onNewNote: () -> Unit,
    onOpenReminders: () -> Unit = {},
    onOpenSettings: () -> Unit = {}
) {
    Scaffold(
        containerColor = Cream,
        bottomBar = {
            BottomBar(
                selectedTab = "Notes",
                onNotesClick = onBack,
                onRemindersClick = onOpenReminders,
                onSettingsClick = onOpenSettings
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp)
                    .padding(top = 24.dp, bottom = 110.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable(onClick = onBack)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = stringResource(R.string.back),
                        tint = Forest,
                        modifier = Modifier.size(20.dp)
                    )

                    Spacer(modifier = Modifier.width(6.dp))

                    Text(
                        text = stringResource(R.string.back),
                        color = Forest,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = background
                    ),
                    elevation = CardDefaults.cardElevation(
                        defaultElevation = 4.dp
                    )
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            text = title,
                            color = Forest,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = stringResource(R.string.space_notes_subtitle, title.lowercase()),
                            color = Ink,
                            fontSize = 13.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                Button(
                    onClick = onNewNote,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Accent
                    ),
                    shape = RoundedCornerShape(15.dp)
                ) {
                    Text(
                        text = stringResource(R.string.new_note_button),
                        color = OnAccent,
                        fontSize = 15.sp
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                if (notes.isEmpty()) {
                    Text(
                        text = stringResource(R.string.no_notes_yet),
                        color = Color.Gray,
                        fontSize = 14.sp
                    )
                } else {
                    notes.forEach { note ->
                        NoteCard(
                            title = note.title.ifBlank { stringResource(R.string.untitled) },
                            preview = note.body,
                            space = note.space,
                            hasAttachment = note.hasAttachment,
                            updatedAt = note.updatedAt,
                            onClick = { onOpenNote(note) }
                        )

                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }
            }
        }
    }
}
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RemindersScreen(
    startWithNewReminder: Boolean = false,
    onStartHandled: () -> Unit = {},
    onOpenNotes: () -> Unit,
    onOpenNote: (NoteItem) -> Unit,
    onOpenSettings: () -> Unit = {}
) {
    val appContext = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var reminderToDelete by remember { mutableStateOf<ReminderItem?>(null) }
    var showAddReminder by remember { mutableStateOf(false) }
    var showPsstDatePicker by remember { mutableStateOf(false) }
    var showPsstTimePicker by remember { mutableStateOf(false) }
    var showNotePicker by remember { mutableStateOf(false) }

    var editingReminder by remember {
        mutableStateOf<ReminderItem?>(null)
    }
    var reminderTitle by remember { mutableStateOf("") }
    var selectedRepeat by remember {
        mutableStateOf(ReminderRepeat.NEVER)
    }
    var selectedRepeatDays by remember {
        mutableStateOf(emptySet<Int>())
    }
    var reminders by remember {
        mutableStateOf(loadReminders(appContext))
    }
    var showCompletedReminders by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(emptySet<String>()) }
    var showBulkDeleteDialog by remember { mutableStateOf(false) }
    var notes by remember {
        mutableStateOf(loadNotes(appContext))
    }

    var selectedNoteId by remember {
        mutableStateOf<Int?>(null)
    }

    var selectedDateMillis by remember { mutableStateOf<Long?>(null) }
    var selectedHour by remember { mutableStateOf<Int?>(null) }
    var selectedMinute by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(startWithNewReminder) {
        if (startWithNewReminder) {
            reminderTitle = ""
            editingReminder = null
            selectedRepeat = ReminderRepeat.NEVER
            selectedRepeatDays = emptySet()
            selectedNoteId = null
            selectedDateMillis = Calendar.getInstance().timeInMillis
            selectedHour = 18
            selectedMinute = 0
            showAddReminder = true
            onStartHandled()
        }
    }

    val calendar = Calendar.getInstance()
    val selectedDateLabel = selectedDateMillis?.let { dateMillis ->
        val selectedCalendar = Calendar.getInstance().apply {
            timeInMillis = dateMillis
        }
        val todayCalendar = Calendar.getInstance()

        val dateText = SimpleDateFormat(
            android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(), "dMMMMyyyy"),
            Locale.getDefault()
        ).format(Date(dateMillis))

        if (
            selectedCalendar.get(Calendar.YEAR) == todayCalendar.get(Calendar.YEAR) &&
            selectedCalendar.get(Calendar.DAY_OF_YEAR) == todayCalendar.get(Calendar.DAY_OF_YEAR)
        ) {
            stringResource(R.string.date_today_dash, dateText)
        } else {
            dateText
        }
    } ?: stringResource(R.string.choose_date)

    val selectedTimeLabel =
        if (selectedHour != null && selectedMinute != null) {
            String.format("%02d:%02d", selectedHour, selectedMinute)
        } else {
            stringResource(R.string.choose_time)
        }

    Scaffold(
        containerColor = Cream,
        bottomBar = {
            BottomBar(
                selectedTab = "Rappels",
                onNotesClick = onOpenNotes,
                onSettingsClick = onOpenSettings
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp)
            ) {
                if (selectedIds.isEmpty()) {
                    Text(
                        text = stringResource(R.string.my_reminders),
                        color = Forest,
                        fontSize = 25.sp,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(36.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.cancel),
                            color = Forest,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable { selectedIds = emptySet() }
                        )

                        Text(
                            text = if (selectedIds.size == 1) {
                                stringResource(R.string.selected_one)
                            } else {
                                stringResource(R.string.selected_many, selectedIds.size)
                            },
                            color = Ink,
                            fontSize = 16.sp
                        )

                        Text(
                            text = stringResource(R.string.delete),
                            color = Color(0xFFB87570),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable { showBulkDeleteDialog = true }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))


                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    FilterChip(
                        selected = !showCompletedReminders,
                        onClick = { showCompletedReminders = false; selectedIds = emptySet() },
                        label = { Text(stringResource(R.string.upcoming)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Accent,
                            selectedLabelColor = OnAccent,
                            labelColor = Forest
                        )
                    )

                    FilterChip(
                        selected = showCompletedReminders,
                        onClick = { showCompletedReminders = true; selectedIds = emptySet() },
                        label = { Text(stringResource(R.string.completed)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Accent,
                            selectedLabelColor = OnAccent,
                            labelColor = Forest
                        )
                    )
                }

                val displayedReminders = reminders
                    .filter { it.isCompleted == showCompletedReminders }
                    .sortedBy { it.dueAt }

                if (displayedReminders.isEmpty()) {
                    Text(
                        text = if (showCompletedReminders) {
                            stringResource(R.string.no_completed_reminders)
                        } else {
                            stringResource(R.string.no_upcoming_reminders)
                        },
                        color = Color.Gray,
                        fontSize = 14.sp
                    )
                } else {
                    displayedReminders.forEach { reminder ->
                        val isSelected = reminder.id in selectedIds

                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f)
                            ) {
                                ReminderCard(
                                    title = reminder.title,
                                    date = SimpleDateFormat(
                                        android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(), "ddMMyyyy") + " · HH:mm",
                                        Locale.getDefault()
                                    ).format(Date(reminder.dueAt)),
                                    modifier = Modifier.combinedClickable(
                                        onClick = {
                                            if (selectedIds.isNotEmpty()) {
                                                selectedIds = if (isSelected) {
                                                    selectedIds - reminder.id
                                                } else {
                                                    selectedIds + reminder.id
                                                }
                                            } else {
                                                editingReminder = reminder
                                                reminderTitle = reminder.title
                                                selectedRepeat = reminder.repeat
                                                selectedRepeatDays =
                                                    reminder.repeatDays.toSet()
                                                selectedNoteId = reminder.linkedNoteId

                                                val reminderCalendar =
                                                    Calendar.getInstance().apply {
                                                        timeInMillis = reminder.dueAt
                                                    }

                                                selectedDateMillis =
                                                    reminderCalendar.timeInMillis
                                                selectedHour =
                                                    reminderCalendar.get(Calendar.HOUR_OF_DAY)
                                                selectedMinute =
                                                    reminderCalendar.get(Calendar.MINUTE)

                                                showAddReminder = true
                                            }
                                        },
                                        onLongClick = {
                                            selectedIds = selectedIds + reminder.id
                                        }
                                    )
                                )
                            }

                            if (selectedIds.isNotEmpty()) {
                                Checkbox(
                                    checked = isSelected,
                                    onCheckedChange = { checked ->
                                        selectedIds = if (checked) {
                                            selectedIds + reminder.id
                                        } else {
                                            selectedIds - reminder.id
                                        }
                                    },
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = Accent,
                                        checkmarkColor = OnAccent,
                                        uncheckedColor = Forest
                                    )
                                )
                            } else {
                                IconButton(
                                    onClick = {
                                        reminderToDelete = reminder
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = stringResource(R.string.delete_reminder),
                                        tint = Color(0xFFB87570)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }
            }
                Surface(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 22.dp, bottom = 18.dp)
                    .size(66.dp)
                    .clickable(
                        interactionSource = remember {
                            MutableInteractionSource()
                        },
                        indication = ripple(
                            bounded = true,
                            radius = 33.dp
                        )
                    ) {
                        reminderTitle = ""
                        editingReminder = null
                        selectedRepeat = ReminderRepeat.NEVER
                        selectedRepeatDays = emptySet()

                        selectedDateMillis = Calendar.getInstance().timeInMillis
                        selectedHour = 18
                        selectedMinute = 0

                        showAddReminder = true
                    },
                shape = CircleShape,
                color = Forest,
                shadowElevation = 9.dp
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "+",
                        color = Cream,
                        fontSize = 38.sp,
                        fontWeight = FontWeight.Light
                    )
                }
            }
        }
    }

    if (showAddReminder) {
        AlertDialog(
            onDismissRequest = {
                showAddReminder = false
            },
            containerColor = Cream,
            title = {
                Text(
                    text = if (editingReminder == null) {
                        stringResource(R.string.new_reminder)
                    } else {
                        stringResource(R.string.edit_reminder)
                    },
                    color = Forest,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    OutlinedTextField(
                        value = reminderTitle,
                        onValueChange = { reminderTitle = it },
                        label = {
                            Text(stringResource(R.string.reminder_what), color = Forest)
                        },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Forest,
                            unfocusedTextColor = Forest,
                            focusedBorderColor = Forest,
                            unfocusedBorderColor = Forest,
                            focusedLabelColor = Forest,
                            unfocusedLabelColor = Forest,
                            cursorColor = Forest
                        )
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Column(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TextButton(
                            onClick = {
                                showPsstDatePicker = true
                            },
                            contentPadding = PaddingValues(
                                horizontal = 0.dp,
                                vertical = 6.dp
                            )
                        ) {
                            Text(
                                stringResource(R.string.reminder_date, selectedDateLabel),
                                color = Forest
                            )
                        }

                        TextButton(
                            onClick = {
                                showPsstTimePicker = true
                            },
                            contentPadding = PaddingValues(
                                horizontal = 0.dp,
                                vertical = 6.dp
                            )
                        ) {
                            Text(
                                stringResource(R.string.reminder_time, selectedTimeLabel),
                                color = Forest
                            )
                        }
                    }
                    TextButton(
                        onClick = {
                            showNotePicker = true
                        },
                        contentPadding = PaddingValues(
                            horizontal = 0.dp,
                            vertical = 6.dp
                        )
                    ) {
                        val selectedNote = notes.firstOrNull {
                            it.id == selectedNoteId
                        }

                        Text(
                            text = stringResource(R.string.linked_note, selectedNote?.title ?: stringResource(R.string.linked_note_none)),
                            color = Forest,
                            modifier = Modifier.clickable {
                                if (selectedNote != null) {
                                    onOpenNote(selectedNote!!)
                                } else {
                                    showNotePicker = true
                                }
                            }
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = stringResource(R.string.repeat),
                        color = Forest,
                        fontWeight = FontWeight.SemiBold
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedRepeat == ReminderRepeat.NEVER,
                            onClick = {
                                selectedRepeat = ReminderRepeat.NEVER
                                selectedRepeatDays = emptySet()
                            },
                            label = { Text(stringResource(R.string.repeat_never)) },
                            colors = FilterChipDefaults.filterChipColors(
                                labelColor = Forest,
                                selectedLabelColor = Cream,
                                selectedContainerColor = Forest
                            )
                        )

                        FilterChip(
                            selected = selectedRepeat == ReminderRepeat.DAILY,
                            onClick = {
                                selectedRepeat = ReminderRepeat.DAILY
                                selectedRepeatDays = emptySet()
                            },
                            label = { Text(stringResource(R.string.repeat_daily)) },
                            colors = FilterChipDefaults.filterChipColors(
                                labelColor = Forest,
                                selectedLabelColor = Cream,
                                selectedContainerColor = Forest
                            )
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedRepeat == ReminderRepeat.CUSTOM_DAYS,
                            onClick = {
                                selectedRepeat = ReminderRepeat.CUSTOM_DAYS
                            },
                            label = { Text(stringResource(R.string.repeat_days)) },
                            colors = FilterChipDefaults.filterChipColors(
                                labelColor = Forest,
                                selectedLabelColor = Cream,
                                selectedContainerColor = Forest
                            )
                        )

                        FilterChip(
                            selected = selectedRepeat == ReminderRepeat.MONTHLY,
                            onClick = {
                                selectedRepeat = ReminderRepeat.MONTHLY
                                selectedRepeatDays = emptySet()
                            },
                            label = { Text(stringResource(R.string.repeat_monthly)) },
                            colors = FilterChipDefaults.filterChipColors(
                                labelColor = Forest,
                                selectedLabelColor = Cream,
                                selectedContainerColor = Forest
                            )
                        )
                    }

                    if (selectedRepeat == ReminderRepeat.CUSTOM_DAYS) {
                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = stringResource(R.string.which_days),
                            color = Forest,
                            fontWeight = FontWeight.Medium
                        )

                        val weekdays = listOf(
                            Calendar.MONDAY to stringResource(R.string.day_mon),
                            Calendar.TUESDAY to stringResource(R.string.day_tue),
                            Calendar.WEDNESDAY to stringResource(R.string.day_wed),
                            Calendar.THURSDAY to stringResource(R.string.day_thu),
                            Calendar.FRIDAY to stringResource(R.string.day_fri),
                            Calendar.SATURDAY to stringResource(R.string.day_sat),
                            Calendar.SUNDAY to stringResource(R.string.day_sun)
                        )

                        weekdays.chunked(4).forEach { group ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                group.forEach { (day, label) ->
                                    FilterChip(
                                        selected = day in selectedRepeatDays,
                                        onClick = {
                                            selectedRepeatDays =
                                                if (day in selectedRepeatDays) {
                                                    selectedRepeatDays - day
                                                } else {
                                                    selectedRepeatDays + day
                                                }
                                        },
                                        label = { Text(label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            labelColor = Forest,
                                            selectedLabelColor = Cream,
                                            selectedContainerColor = Forest
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = reminderTitle.isNotBlank() &&
                            selectedDateMillis != null &&
                            selectedHour != null &&
                            selectedMinute != null &&
                            (
                                    selectedRepeat != ReminderRepeat.CUSTOM_DAYS ||
                                            selectedRepeatDays.isNotEmpty()
                                    ),
                    onClick = {
                        val dueDate = Calendar.getInstance().apply {
                            timeInMillis = selectedDateMillis!!
                            set(Calendar.HOUR_OF_DAY, selectedHour!!)
                            set(Calendar.MINUTE, selectedMinute!!)
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                        }

                        val reminderToSave = editingReminder?.copy(
                            title = reminderTitle.trim(),
                            dueAt = dueDate.timeInMillis,
                            repeat = selectedRepeat,
                            repeatDays = selectedRepeatDays.toList(),
                            linkedNoteId = selectedNoteId
                        ) ?: ReminderItem(
                            title = reminderTitle.trim(),
                            dueAt = dueDate.timeInMillis,
                            repeat = selectedRepeat,
                            repeatDays = selectedRepeatDays.toList(),
                            linkedNoteId = selectedNoteId
                        )

                        reminders = if (editingReminder == null) {
                            reminders + reminderToSave
                        } else {
                            reminders.map {
                                if (it.id == reminderToSave.id) {
                                    reminderToSave
                                } else {
                                    it
                                }
                            }
                        }

                        coroutineScope.launch {
                            cancelReminder(appContext, reminderToSave)
                            saveReminders(appContext, reminders)
                            scheduleReminder(appContext, reminderToSave)
                        }

                        editingReminder = null
                        showAddReminder = false
                    }
                ) {
                    Text(stringResource(R.string.save), color = Forest)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showAddReminder = false
                    }
                ) {
                    Text(stringResource(R.string.cancel), color = Forest)
                }
            }
        )
    }
    if (showBulkDeleteDialog) {
        val count = selectedIds.size
        AlertDialog(
            onDismissRequest = {
                showBulkDeleteDialog = false
            },
            title = {
                Text(
                    if (count == 1) stringResource(R.string.delete_one_reminder_q)
                    else stringResource(R.string.delete_many_reminders_q, count)
                )
            },
            text = {
                Text(stringResource(R.string.action_permanent))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val toDelete = reminders.filter { it.id in selectedIds }
                        reminders = reminders.filter { it.id !in selectedIds }
                        val remaining = reminders

                        coroutineScope.launch {
                            toDelete.forEach { reminder ->
                                cancelReminder(appContext, reminder)
                            }
                            saveReminders(appContext, remaining)
                        }

                        selectedIds = emptySet()
                        showBulkDeleteDialog = false
                    }
                ) {
                    Text(stringResource(R.string.delete), color = Color(0xFFB87570))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showBulkDeleteDialog = false
                    }
                ) {
                    Text(stringResource(R.string.cancel), color = Forest)
                }
            }
        )
    }

    if (reminderToDelete != null) {
        AlertDialog(
            onDismissRequest = {
                reminderToDelete = null
            },
            title = {
                Text(stringResource(R.string.delete_this_reminder_q))
            },
            text = {
                Text(stringResource(R.string.action_permanent))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val reminder = reminderToDelete!!

                        reminders = reminders.filter {
                            it.id != reminder.id
                        }

                        coroutineScope.launch {
                            cancelReminder(appContext, reminder)
                            saveReminders(appContext, reminders)
                        }

                        reminderToDelete = null
                    }
                ) {
                    Text(stringResource(R.string.delete), color = Color(0xFFB87570))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        reminderToDelete = null
                    }
                ) {
                    Text(stringResource(R.string.cancel), color = Forest)
                }
            }
        )
    }
    if (showNotePicker) {
        AlertDialog(
            onDismissRequest = {
                showNotePicker = false
            },
            containerColor = Cream,
            title = {
                Text(
                    text = stringResource(R.string.link_note),
                    color = Forest,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(
                        rememberScrollState()
                    )
                ) {
                    TextButton(
                        onClick = {
                            selectedNoteId = null
                            showNotePicker = false
                        }
                    ) {
                        Text(
                            text = stringResource(R.string.no_link),
                            color = Forest
                        )
                    }

                    notes.forEach { note ->
                        TextButton(
                            onClick = {
                                selectedNoteId = note.id
                                showNotePicker = false
                            }
                        ) {
                            Text(
                                text = note.title.ifBlank { stringResource(R.string.untitled_note) },
                                color = Forest
                            )
                        }
                    }

                    if (notes.isEmpty()) {
                        Text(
                            text = stringResource(R.string.no_notes_yet_you),
                            color = Ink
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showNotePicker = false
                    }
                ) {
                    Text(stringResource(R.string.close), color = Forest)
                }
            }
        )
    }
    if (showPsstDatePicker) {
        PsstDatePickerDialog(
            initialDateMillis = selectedDateMillis
                ?: Calendar.getInstance().timeInMillis,
            onDismiss = {
                showPsstDatePicker = false
            },
            onDateSelected = { selectedDateMillis = it }
        )
    }

    if (showPsstTimePicker) {
        PsstTimePickerDialog(
            initialHour = selectedHour
                ?: Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
            initialMinute = selectedMinute
                ?: Calendar.getInstance().get(Calendar.MINUTE),
            onDismiss = {
                showPsstTimePicker = false
            },
            onTimeSelected = { hour, minute ->
                selectedHour = hour
                selectedMinute = minute
            }
        )
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PsstDatePickerDialog(
    initialDateMillis: Long,
    onDismiss: () -> Unit,
    onDateSelected: (Long) -> Unit
) {
    val dateState = rememberDatePickerState(
        initialSelectedDateMillis = initialDateMillis
    )

    ComposeDatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    dateState.selectedDateMillis?.let {
                        onDateSelected(it)
                    }
                    onDismiss()
                }
            ) {
                Text(
                    stringResource(R.string.ok),
                    color = Forest,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    stringResource(R.string.cancel),
                    color = Forest
                )
            }
        },
        colors = DatePickerDefaults.colors(
            containerColor = Cream,
            titleContentColor = Forest,
            headlineContentColor = Forest,
            weekdayContentColor = Forest,
            subheadContentColor = Forest,
            navigationContentColor = Forest,
            yearContentColor = Forest,
            currentYearContentColor = Forest,
            selectedYearContainerColor = Forest,
            selectedYearContentColor = Cream,
            dayContentColor = Ink,
            disabledDayContentColor = Color(0xFFB8B2A8),
            selectedDayContainerColor = Forest,
            selectedDayContentColor = Cream,
            todayContentColor = Forest,
            todayDateBorderColor = Brass
        )
    ) {
        DatePicker(
            state = dateState,
            showModeToggle = false,
            colors = DatePickerDefaults.colors(
                containerColor = Cream,
                titleContentColor = Forest,
                headlineContentColor = Forest,
                weekdayContentColor = Forest,
                subheadContentColor = Forest,
                navigationContentColor = Forest,
                yearContentColor = Forest,
                currentYearContentColor = Forest,
                selectedYearContainerColor = Forest,
                selectedYearContentColor = Cream,
                dayContentColor = Ink,
                disabledDayContentColor = Color(0xFFB8B2A8),
                selectedDayContainerColor = Forest,
                selectedDayContentColor = Cream,
                todayContentColor = Forest,
                todayDateBorderColor = Brass
            )
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PsstTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onTimeSelected: (Int, Int) -> Unit
) {
    val timeState = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMinute,
        is24Hour = true
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Cream,
        title = {
            Text(
                text = stringResource(R.string.choose_time),
                color = Forest,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            TimePicker(
                state = timeState,
                colors = TimePickerDefaults.colors(
                    clockDialColor = Sage,
                    selectorColor = Forest,
                    containerColor = Cream,
                    timeSelectorSelectedContainerColor = Forest,
                    timeSelectorSelectedContentColor = Cream,
                    timeSelectorUnselectedContainerColor = Sage,
                    timeSelectorUnselectedContentColor = Ink,
                    clockDialSelectedContentColor = Cream,
                    clockDialUnselectedContentColor = Ink
                )
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onTimeSelected(
                        timeState.hour,
                        timeState.minute
                    )
                    onDismiss()
                }
            ) {
                Text(stringResource(R.string.ok), color = Forest)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel), color = Forest)
            }
        }
    )
}

@Composable
private fun NoteEditorScreen(
    title: String,
    body: String,
    space: Screen,
    attachmentName: String?,
    attachmentPath: String?,
    attachmentMessage: String?,
    canDelete: Boolean,
    onTitleChange: (String) -> Unit,
    onBodyChange: (String) -> Unit,
    onSpaceChange: (Screen) -> Unit,
    onPickAttachment: () -> Unit,
    onOpenAttachment: () -> Unit,
    onRemoveAttachment: () -> Unit,
    onBack: () -> Unit,
    onDelete: () -> Unit,
    onSave: () -> Unit
) {
    var showDeleteDialog by remember { mutableStateOf(false) }
    val cursorColor = if (isSystemInDarkTheme()) {
        Color(0xFFC7D8C8)
    } else {
        Forest
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            containerColor = Cream,
            title = {
                Text(
                    text = stringResource(R.string.delete_this_note_q),
                    color = Ink,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.action_permanent),
                    color = Ink
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        onDelete()
                    }
                ) {
                    Text(
                        text = stringResource(R.string.delete),
                        color = Color(0xFF9E2A2B),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(
                        text = stringResource(R.string.cancel),
                        color = Forest
                    )
                }
            }
        )
    }

    Scaffold(
        containerColor = Cream,
        bottomBar = {
            Surface(
                color = Cream,
                shadowElevation = 8.dp
            ) {
                Button(
                    onClick = onSave,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp, vertical = 12.dp)
                        .height(54.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Accent,
                    ),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(
                        text = stringResource(R.string.done_editing),
                        color = OnAccent,
                        fontSize = 16.sp
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp)
                .padding(top = 24.dp, bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable(onClick = onBack)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = stringResource(R.string.back),
                        tint = Forest,
                        modifier = Modifier.size(20.dp)
                    )

                    Spacer(modifier = Modifier.width(6.dp))

                    Text(
                        text = stringResource(R.string.back),
                        color = Forest,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AttachFile,
                        contentDescription = stringResource(R.string.attachment_add),
                        tint = Forest,
                        modifier = Modifier
                            .size(24.dp)
                            .clickable(onClick = onPickAttachment)
                    )

                    if (canDelete) {
                        Text(
                            text = stringResource(R.string.delete),
                            color = Color(0xFF9E2A2B),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable { showDeleteDialog = true }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SpaceChip(
                    label = stringResource(R.string.space_personal),
                    selected = space == Screen.Personal,
                    selectedColor = Sage,
                    onClick = { onSpaceChange(Screen.Personal) },
                    modifier = Modifier.weight(1f)
                )

                SpaceChip(
                    label = stringResource(R.string.space_professional),
                    selected = space == Screen.Professional,
                    selectedColor = WarmGrey,
                    onClick = { onSpaceChange(Screen.Professional) },
                    modifier = Modifier.weight(1f)
                )
            }

            if (!attachmentPath.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(16.dp))

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = Surface,
                    shadowElevation = 2.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .weight(1f)
                                .clickable(onClick = onOpenAttachment)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AttachFile,
                                contentDescription = null,
                                tint = Color(0xFF263D32),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = attachmentName ?: stringResource(R.string.attachment),
                                color = Forest,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Text(
                            text = stringResource(R.string.attachment_remove),
                            color = Color(0xFF9E2A2B),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable(onClick = onRemoveAttachment)
                        )
                    }
                }
            }

            if (!attachmentMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = attachmentMessage,
                    color = Color(0xFF9E2A2B),
                    fontSize = 12.sp
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            CompositionLocalProvider(
                LocalTextSelectionColors provides TextSelectionColors(
                    handleColor = cursorColor,
                    backgroundColor = cursorColor.copy(alpha = 0.28f)
                )
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = onTitleChange,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(stringResource(R.string.note_title_placeholder)) },
                    textStyle = MaterialTheme.typography.titleLarge.copy(
                        color = Ink,
                        fontWeight = FontWeight.SemiBold
                    ),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Forest,
                        unfocusedBorderColor = Brass,
                        cursorColor = cursorColor,
                        focusedContainerColor = Surface,
                        unfocusedContainerColor = Surface
                    )
                )

                Spacer(modifier = Modifier.height(18.dp))

                OutlinedTextField(
                    value = body,
                    onValueChange = onBodyChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 260.dp),
                    placeholder = { Text(stringResource(R.string.note_body_placeholder)) },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = Ink
                    ),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Forest,
                        unfocusedBorderColor = Brass,
                        cursorColor = cursorColor,
                        focusedContainerColor = Surface,
                        unfocusedContainerColor = Surface
                    )
                )
            }
        }
    }
}

@Composable
private fun SpaceChip(
    label: String,
    selected: Boolean,
    selectedColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(40.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) selectedColor else Surface,
        shadowElevation = if (selected) 3.dp else 1.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                color = if (selected) Forest else Ink,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
            )
        }
    }
}

@Composable
fun SearchBar(
    query: String,
    onQueryChange: (String) -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp),
        shape = RoundedCornerShape(17.dp),
        color = Color.White,
        shadowElevation = 2.dp
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 17.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = stringResource(R.string.search),
                tint = Color(0xFF263D32),
                modifier = Modifier.size(24.dp)
            )

            Spacer(modifier = Modifier.width(12.dp))

            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = stringResource(R.string.search_placeholder),
                        color = Color.Gray,
                        fontSize = 14.sp
                    )
                }

                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(
                        color = Color(0xFF343630),
                        fontSize = 14.sp
                    ),
                    cursorBrush = SolidColor(Forest),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (query.isNotEmpty()) {
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.search_clear),
                    tint = Color(0xFF263D32),
                    modifier = Modifier
                        .size(20.dp)
                        .clickable { onQueryChange("") }
                )
            }
        }
    }
}

@Composable
fun SpaceCard(
    title: String,
    background: Color,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .height(132.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, Edge),
        colors = CardDefaults.cardColors(
            containerColor = background
        ),
        elevation = CardDefaults.cardElevation(
            defaultElevation = 5.dp
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(15.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Forest,
                modifier = Modifier.size(30.dp)
            )

            Text(
                text = title,
                color = Forest,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun SectionTitle(title: String) {
    Text(
        text = title,
        color = Ink,
        fontSize = 19.sp,
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
fun ReminderCard(
    title: String,
    date: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(17.dp),
        border = BorderStroke(1.dp, Edge),
        colors = CardDefaults.cardColors(
            containerColor = Surface
        ),
        elevation = CardDefaults.cardElevation(
            defaultElevation = 2.dp
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.Schedule,
                contentDescription = null,
                tint = Forest,
                modifier = Modifier.size(26.dp)
            )

            Spacer(modifier = Modifier.width(14.dp))

            Column {
                Text(
                    text = title,
                    color = Ink,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = date,
                    color = Color.Gray,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
fun NoteCard(
    title: String,
    preview: String,
    space: Screen,
    hasAttachment: Boolean = false,
    updatedAt: Long,
    onClick: () -> Unit
) {
    val cardColor = when (space) {
        Screen.Professional -> WarmGrey
        Screen.Personal, Screen.Home, Screen.Reminders, Screen.Settings -> Sage
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(17.dp),
        border = BorderStroke(1.dp, Edge),
        colors = CardDefaults.cardColors(
            containerColor = cardColor
        ),
        elevation = CardDefaults.cardElevation(
            defaultElevation = 3.dp
        )
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    color = Ink,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )

                if (hasAttachment) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.Outlined.AttachFile,
                        contentDescription = stringResource(R.string.attachment),
                        tint = Forest,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(7.dp))

            Text(
                text = preview,
                color = Ink,
                fontSize = 13.sp
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = formatNoteUpdatedAt(updatedAt, stringResource(R.string.date_today_at), stringResource(R.string.date_yesterday_at)),
                color = Color.Gray,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
fun BottomBar(
    selectedTab: String = "Notes",
    onNotesClick: () -> Unit = {},
    onRemindersClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {}
) {
    Surface(
        color = Cream,
        shadowElevation = 8.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            BottomItem(
                icon = Icons.Outlined.StickyNote2,
                label = stringResource(R.string.tab_notes),
                selected = selectedTab == "Notes",
                onClick = onNotesClick
            )

            BottomItem(
                icon = Icons.Outlined.Schedule,
                label = stringResource(R.string.tab_reminders),
                selected = selectedTab == "Rappels",
                onClick = onRemindersClick
            )

            BottomItem(
                icon = Icons.Outlined.Settings,
                label = stringResource(R.string.tab_settings),
                selected = selectedTab == "Réglages",
                onClick = onSettingsClick
            )
        }
    }
}
@Composable
fun BottomItem(
    icon: ImageVector,
    label: String,
    selected: Boolean = false,
    onClick: () -> Unit = {}
) {
    Column(
        modifier = Modifier.clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.height(34.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) Forest else Color.Gray,
                modifier = Modifier.size(26.dp)
            )
        }

        Spacer(modifier = Modifier.height(2.dp))

        Text(
            text = label,
            color = if (selected) Forest else Color.Gray,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
        )
    }
}
@Composable
private fun SettingsScreen(
    themeMode: String,
    onThemeModeChange: (String) -> Unit,
    onOpenNotes: () -> Unit,
    onOpenReminders: () -> Unit
) {
    Scaffold(
        containerColor = Cream,
        bottomBar = {
            BottomBar(
                selectedTab = "Réglages",
                onNotesClick = onOpenNotes,
                onRemindersClick = onOpenReminders
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp)
                .padding(top = 28.dp, bottom = 24.dp)
        ) {
            Text(
                text = stringResource(R.string.tab_settings),
                color = Forest,
                fontSize = 25.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(20.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(17.dp),
                colors = CardDefaults.cardColors(
                    containerColor = Surface
                ),
                elevation = CardDefaults.cardElevation(
                    defaultElevation = 2.dp
                )
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = stringResource(R.string.appearance),
                        color = Ink,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = stringResource(R.string.appearance_desc),
                        color = Color.Gray,
                        fontSize = 13.sp
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "LIGHT" to stringResource(R.string.theme_light),
                            "DARK" to stringResource(R.string.theme_dark),
                            "AUTO" to stringResource(R.string.theme_auto)
                        ).forEach { (mode, label) ->
                            FilterChip(
                                selected = themeMode == mode,
                                onClick = { onThemeModeChange(mode) },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Accent,
                                    selectedLabelColor = OnAccent,
                                    labelColor = Forest
                                )
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // ---------- Verrouillage ----------
            val lockContext = LocalContext.current
            val lockRes = LocalResources.current
            var lockMode by remember { mutableStateOf(AppLock.mode(lockContext)) }
            var showSetPinDialog by remember { mutableStateOf(false) }
            var showDisableLockDialog by remember { mutableStateOf(false) }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(17.dp),
                colors = CardDefaults.cardColors(
                    containerColor = Surface
                ),
                elevation = CardDefaults.cardElevation(
                    defaultElevation = 2.dp
                )
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = stringResource(R.string.lock),
                        color = Ink,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = stringResource(R.string.lock_desc),
                        color = Color.Gray,
                        fontSize = 13.sp
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = lockMode == AppLock.MODE_NONE,
                            onClick = {
                                when (lockMode) {
                                    AppLock.MODE_PIN -> showDisableLockDialog = true
                                    AppLock.MODE_BIOMETRIC -> {
                                        val activity = lockContext as? android.app.Activity
                                        if (activity != null) {
                                            AppLock.showSystemPrompt(
                                                activity = activity,
                                                title = lockRes.getString(R.string.lock_disable),
                                                subtitle = lockRes.getString(R.string.lock_confirm_fingerprint),
                                                phoneLockOnly = false,
                                                onSuccess = {
                                                    AppLock.disable(lockContext)
                                                    lockMode = AppLock.MODE_NONE
                                                    Toast.makeText(lockContext, lockRes.getString(R.string.lock_disabled_toast), Toast.LENGTH_SHORT).show()
                                                },
                                                onError = { msg ->
                                                    if (msg != null) Toast.makeText(lockContext, msg, Toast.LENGTH_LONG).show()
                                                }
                                            )
                                        }
                                    }
                                }
                            },
                            label = { Text(stringResource(R.string.lock_none)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Accent,
                                selectedLabelColor = OnAccent,
                                labelColor = Forest
                            )
                        )
                        FilterChip(
                            selected = lockMode == AppLock.MODE_PIN,
                            onClick = {
                                if (lockMode != AppLock.MODE_PIN) showSetPinDialog = true
                            },
                            label = { Text(stringResource(R.string.lock_pin)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Accent,
                                selectedLabelColor = OnAccent,
                                labelColor = Forest
                            )
                        )
                        FilterChip(
                            selected = lockMode == AppLock.MODE_BIOMETRIC,
                            onClick = {
                                if (lockMode != AppLock.MODE_BIOMETRIC) {
                                    val activity = lockContext as? android.app.Activity
                                    if (activity != null) {
                                        // On vérifie que l'empreinte marche avant de l'activer.
                                        AppLock.showSystemPrompt(
                                            activity = activity,
                                            title = lockRes.getString(R.string.fingerprint_enable),
                                            subtitle = lockRes.getString(R.string.fingerprint_touch_confirm),
                                            phoneLockOnly = false,
                                            onSuccess = {
                                                AppLock.setBiometric(lockContext)
                                                lockMode = AppLock.MODE_BIOMETRIC
                                                Toast.makeText(lockContext, lockRes.getString(R.string.fingerprint_enabled_toast), Toast.LENGTH_SHORT).show()
                                            },
                                            onError = { msg ->
                                                if (msg != null) Toast.makeText(lockContext, msg, Toast.LENGTH_LONG).show()
                                            }
                                        )
                                    }
                                }
                            },
                            label = { Text(stringResource(R.string.lock_fingerprint)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Accent,
                                selectedLabelColor = OnAccent,
                                labelColor = Forest
                            )
                        )
                    }

                    if (lockMode == AppLock.MODE_BIOMETRIC) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.fingerprint_fallback_desc),
                            color = Color.Gray,
                            fontSize = 12.sp
                        )
                    }

                    if (lockMode == AppLock.MODE_PIN) {
                        Spacer(modifier = Modifier.height(8.dp))
                        TextButton(
                            onClick = { showSetPinDialog = true },
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Text(text = stringResource(R.string.pin_change), color = Forest)
                        }
                    }
                }
            }

            if (showSetPinDialog) {
                SetPinDialog(
                    onDismiss = { showSetPinDialog = false },
                    onPinChosen = { pin ->
                        AppLock.setPin(lockContext, pin)
                        lockMode = AppLock.mode(lockContext)
                        showSetPinDialog = false
                        Toast.makeText(lockContext, lockRes.getString(R.string.pin_saved_toast), Toast.LENGTH_SHORT).show()
                    }
                )
            }

            if (showDisableLockDialog) {
                DisableLockDialog(
                    onDismiss = { showDisableLockDialog = false },
                    onDisabled = {
                        AppLock.disable(lockContext)
                        lockMode = AppLock.MODE_NONE
                        showDisableLockDialog = false
                        Toast.makeText(lockContext, lockRes.getString(R.string.lock_disabled_toast), Toast.LENGTH_SHORT).show()
                    }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            val settingsContext = LocalContext.current
            val settingsPrefs = remember {
                settingsContext.getSharedPreferences("psst_prefs", Context.MODE_PRIVATE)
            }
            var persistentReminders by remember {
                mutableStateOf(
                    settingsPrefs.getBoolean(PREF_PERSISTENT_REMINDERS, true)
                )
            }
            var hideOnLockScreen by remember {
                mutableStateOf(
                    settingsPrefs.getBoolean(PREF_HIDE_ON_LOCKSCREEN, true)
                )
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(17.dp),
                colors = CardDefaults.cardColors(
                    containerColor = Surface
                ),
                elevation = CardDefaults.cardElevation(
                    defaultElevation = 2.dp
                )
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = stringResource(R.string.notifications),
                        color = Ink,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.persistent_reminders),
                                color = Ink,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            )

                            Spacer(modifier = Modifier.height(2.dp))

                            Text(
                                text = stringResource(R.string.persistent_reminders_desc),
                                color = Color.Gray,
                                fontSize = 12.sp
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Switch(
                            checked = persistentReminders,
                            onCheckedChange = { enabled ->
                                persistentReminders = enabled
                                settingsPrefs.edit()
                                    .putBoolean(PREF_PERSISTENT_REMINDERS, enabled)
                                    .apply()
                            },
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = Accent,
                                checkedThumbColor = OnAccent
                            )
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.hide_on_lockscreen),
                                color = Ink,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            )

                            Spacer(modifier = Modifier.height(2.dp))

                            Text(
                                text = stringResource(R.string.hide_on_lockscreen_desc),
                                color = Color.Gray,
                                fontSize = 12.sp
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Switch(
                            checked = hideOnLockScreen,
                            onCheckedChange = { enabled ->
                                hideOnLockScreen = enabled
                                settingsPrefs.edit()
                                    .putBoolean(PREF_HIDE_ON_LOCKSCREEN, enabled)
                                    .apply()
                            },
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = Accent,
                                checkedThumbColor = OnAccent
                            )
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    TextButton(
                        onClick = {
                            val intent = Intent(
                                Settings.ACTION_APP_NOTIFICATION_SETTINGS
                            ).apply {
                                putExtra(
                                    Settings.EXTRA_APP_PACKAGE,
                                    settingsContext.packageName
                                )
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            settingsContext.startActivity(intent)
                        },
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.open_notification_settings),
                            color = Forest
                        )
                    }
                }
            }

            val backupContext = LocalContext.current
            val backupRes = LocalResources.current
            val backupScope = rememberCoroutineScope()

            // Mot de passe de la sauvegarde (gardé seulement le temps de l'export).
            var showExportPasswordDialog by remember { mutableStateOf(false) }
            var exportPassword by remember { mutableStateOf("") }
            var exportPasswordConfirm by remember { mutableStateOf("") }
            var pendingExportPassword by remember { mutableStateOf<String?>(null) }

            val exportLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.CreateDocument("application/octet-stream")
            ) { uri: Uri? ->
                val password = pendingExportPassword
                pendingExportPassword = null
                if (uri != null && password != null) {
                    Toast.makeText(
                        backupContext,
                        backupRes.getString(R.string.backup_in_progress),
                        Toast.LENGTH_SHORT
                    ).show()
                    backupScope.launch {
                        val ok = withContext(Dispatchers.IO) {
                            exportBackup(backupContext, uri, password)
                        }
                        Toast.makeText(
                            backupContext,
                            if (ok) backupRes.getString(R.string.backup_created) else backupRes.getString(R.string.backup_failed),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
            var pendingImport by remember { mutableStateOf<Uri?>(null) }
            var importNeedsPassword by remember { mutableStateOf(false) }
            var importPassword by remember { mutableStateOf("") }

            val importLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri: Uri? ->
                if (uri != null) {
                    importPassword = ""
                    importNeedsPassword = isPasswordProtectedBackup(backupContext, uri)
                    pendingImport = uri
                }
            }

            // Fenêtre : choisir le mot de passe de la sauvegarde.
            if (showExportPasswordDialog) {
                val tooShort = exportPassword.length < 8
                val different = exportPassword != exportPasswordConfirm
                AlertDialog(
                    onDismissRequest = { showExportPasswordDialog = false },
                    containerColor = Cream,
                    title = {
                        Text(
                            text = stringResource(R.string.backup_protect),
                            color = Ink,
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    text = {
                        Column {
                            Text(
                                text = stringResource(R.string.backup_protect_desc),
                                color = Ink
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            BackupPasswordField(
                                value = exportPassword,
                                onValueChange = { exportPassword = it },
                                label = stringResource(R.string.password_min)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            BackupPasswordField(
                                value = exportPasswordConfirm,
                                onValueChange = { exportPasswordConfirm = it },
                                label = stringResource(R.string.password_confirm)
                            )
                            if (exportPasswordConfirm.isNotEmpty() && different) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = stringResource(R.string.passwords_differ),
                                    color = Color(0xFF9E2A2B),
                                    fontSize = 13.sp
                                )
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(
                            enabled = !tooShort && !different,
                            onClick = {
                                pendingExportPassword = exportPassword
                                exportPassword = ""
                                exportPasswordConfirm = ""
                                showExportPasswordDialog = false
                                val day = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                                    .format(Date())
                                exportLauncher.launch(backupRes.getString(R.string.backup_file_name, day))
                            }
                        ) {
                            Text(
                                text = stringResource(R.string.continue_),
                                color = if (!tooShort && !different) Forest else Color.Gray,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = {
                            exportPassword = ""
                            exportPasswordConfirm = ""
                            showExportPasswordDialog = false
                        }) {
                            Text(stringResource(R.string.cancel), color = Forest)
                        }
                    }
                )
            }

            if (pendingImport != null) {
                AlertDialog(
                    onDismissRequest = { pendingImport = null },
                    containerColor = Cream,
                    title = {
                        Text(
                            text = stringResource(R.string.restore_backup_q),
                            color = Ink,
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    text = {
                        Column {
                            Text(
                                text = stringResource(R.string.restore_backup_q_desc),
                                color = Ink
                            )
                            if (importNeedsPassword) {
                                Spacer(modifier = Modifier.height(12.dp))
                                BackupPasswordField(
                                    value = importPassword,
                                    onValueChange = { importPassword = it },
                                    label = stringResource(R.string.backup_password)
                                )
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(
                            enabled = !importNeedsPassword || importPassword.isNotEmpty(),
                            onClick = {
                                val uri = pendingImport
                                val password = importPassword
                                pendingImport = null
                                importPassword = ""
                                if (uri != null) {
                                    Toast.makeText(
                                        backupContext,
                                        backupRes.getString(R.string.restore_in_progress),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    backupScope.launch {
                                        val result = withContext(Dispatchers.IO) {
                                            restoreBackup(backupContext, uri, password)
                                        }
                                        if (result == RestoreResult.OK) {
                                            Toast.makeText(
                                                backupContext,
                                                backupRes.getString(R.string.backup_restored),
                                                Toast.LENGTH_LONG
                                            ).show()
                                            (backupContext as? android.app.Activity)?.recreate()
                                        } else {
                                            val message = when (result) {
                                                RestoreResult.WRONG_PASSWORD ->
                                                    backupRes.getString(R.string.restore_wrong_password)
                                                RestoreResult.NEEDS_PASSWORD ->
                                                    backupRes.getString(R.string.restore_needs_password)
                                                else ->
                                                    backupRes.getString(R.string.restore_invalid)
                                            }
                                            Toast.makeText(
                                                backupContext,
                                                message,
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }
                                    }
                                }
                            }
                        ) {
                            Text(
                                text = stringResource(R.string.restore),
                                color = Color(0xFF9E2A2B),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { pendingImport = null }) {
                            Text(stringResource(R.string.cancel), color = Forest)
                        }
                    }
                )
            }
            Spacer(modifier = Modifier.height(12.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(17.dp),
                colors = CardDefaults.cardColors(
                    containerColor = Surface
                ),
                elevation = CardDefaults.cardElevation(
                    defaultElevation = 2.dp
                )
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = stringResource(R.string.backup),
                        color = Ink,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = stringResource(R.string.backup_desc),
                        color = Color.Gray,
                        fontSize = 13.sp
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Button(
                        onClick = {
                            exportPassword = ""
                            exportPasswordConfirm = ""
                            showExportPasswordDialog = true
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Accent
                        ),
                        shape = RoundedCornerShape(15.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.export_data),
                            color = OnAccent,
                            fontSize = 15.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedButton(
                        onClick = {
                            importLauncher.launch(arrayOf("*/*"))
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(15.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.restore_backup),
                            color = Forest,
                            fontSize = 15.sp
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            val aboutContext = LocalContext.current
            val versionName = remember {
                try {
                    aboutContext.packageManager
                        .getPackageInfo(aboutContext.packageName, 0)
                        .versionName ?: "1.0"
                } catch (_: Exception) {
                    "1.0"
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(17.dp),
                colors = CardDefaults.cardColors(
                    containerColor = Surface
                ),
                elevation = CardDefaults.cardElevation(
                    defaultElevation = 2.dp
                )
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = stringResource(R.string.about),
                        color = Ink,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = stringResource(R.string.about_version, versionName),
                        color = Ink,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    Text(
                        text = "Your private little reminder.",
                        color = Color.Gray,
                        fontSize = 12.sp
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = stringResource(R.string.privacy),
                        color = Ink,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = stringResource(R.string.privacy_desc),
                        color = Color.Gray,
                        fontSize = 12.sp
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = stringResource(R.string.encryption),
                        color = Ink,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = stringResource(R.string.encryption_desc),
                        color = Color.Gray,
                        fontSize = 12.sp
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = stringResource(R.string.encryption_backup_desc),
                        color = Color.Gray,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

// Champ de saisie d'un mot de passe (caractères masqués).
@Composable
private fun BackupPasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text(label) },
        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
            keyboardType = androidx.compose.ui.text.input.KeyboardType.Password
        ),
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = Ink),
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Forest,
            unfocusedBorderColor = Brass,
            focusedLabelColor = Forest,
            cursorColor = Forest,
            focusedContainerColor = Surface,
            unfocusedContainerColor = Surface
        )
    )
}

// ---------- Données illisibles ----------

// Écran affiché à la place de l'appli quand les notes ou les rappels
// ne peuvent pas être lus. Rien n'est effacé : l'utilisateur choisit
// entre restaurer une sauvegarde, réessayer, ou repartir de zéro.
@Composable
private fun DataProblemScreen(
    problem: DataProblem,
    onRecheck: () -> Boolean // revérifie ; vrai si tout est redevenu lisible
) {
    val context = LocalContext.current
    val res = LocalResources.current
    val scope = rememberCoroutineScope()

    var pendingImport by remember { mutableStateOf<Uri?>(null) }
    var importNeedsPassword by remember { mutableStateOf(false) }
    var importPassword by remember { mutableStateOf("") }
    var isWorking by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            importPassword = ""
            importNeedsPassword = isPasswordProtectedBackup(context, uri)
            pendingImport = uri
        }
    }

    val concerned = when {
        problem.notes && problem.reminders -> stringResource(R.string.concerned_both)
        problem.notes -> stringResource(R.string.concerned_notes)
        else -> stringResource(R.string.concerned_reminders)
    }

    val explanation = when (problem.kind) {
        DataProblemKind.KEY_LOST ->
            stringResource(R.string.problem_key_lost, concerned)
        DataProblemKind.DAMAGED ->
            stringResource(R.string.problem_corrupted, concerned)
        DataProblemKind.SET_ASIDE ->
            stringResource(R.string.problem_set_aside, concerned)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Cream)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
    ) {
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = stringResource(R.string.problem_title),
            color = Ink,
            fontSize = 24.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(text = explanation, color = Ink, fontSize = 15.sp)
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.problem_nothing_deleted),
            color = Ink,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.problem_best_fix),
            color = Ink,
            fontSize = 15.sp
        )

        Spacer(modifier = Modifier.height(28.dp))

        Button(
            onClick = { importLauncher.launch(arrayOf("*/*")) },
            enabled = !isWorking,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Accent,
                contentColor = OnAccent
            )
        ) {
            Text(if (isWorking) stringResource(R.string.restore_in_progress) else stringResource(R.string.restore_backup))
        }

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedButton(
            onClick = {
                if (!onRecheck()) Toast.makeText(
                    context,
                    res.getString(R.string.problem_still_unreadable),
                    Toast.LENGTH_SHORT
                ).show()
            },
            enabled = !isWorking,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, Brass)
        ) {
            Text(stringResource(R.string.retry), color = Forest)
        }

        Spacer(modifier = Modifier.height(24.dp))

        TextButton(
            onClick = { showResetDialog = true },
            enabled = !isWorking,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.problem_no_backup_reset), color = Color(0xFF9E2A2B))
        }
    }

    // Fenêtre : confirmer la restauration (et demander le mot de passe).
    if (pendingImport != null) {
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            containerColor = Cream,
            title = {
                Text(
                    text = stringResource(R.string.restore_this_backup_q),
                    color = Ink,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Column {
                    Text(
                        text = stringResource(R.string.restore_this_backup_desc),
                        color = Ink
                    )
                    if (importNeedsPassword) {
                        Spacer(modifier = Modifier.height(12.dp))
                        BackupPasswordField(
                            value = importPassword,
                            onValueChange = { importPassword = it },
                            label = stringResource(R.string.backup_password)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !importNeedsPassword || importPassword.isNotEmpty(),
                    onClick = {
                        val uri = pendingImport
                        val password = importPassword
                        pendingImport = null
                        importPassword = ""
                        if (uri != null) {
                            isWorking = true
                            scope.launch {
                                val result = withContext(Dispatchers.IO) {
                                    restoreBackup(context, uri, password)
                                }
                                isWorking = false
                                val message = when (result) {
                                    RestoreResult.OK -> res.getString(R.string.backup_restored)
                                    RestoreResult.WRONG_PASSWORD ->
                                        res.getString(R.string.restore_wrong_password)
                                    RestoreResult.NEEDS_PASSWORD ->
                                        res.getString(R.string.restore_needs_password)
                                    else -> res.getString(R.string.restore_invalid)
                                }
                                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                                if (result == RestoreResult.OK) onRecheck()
                            }
                        }
                    }
                ) {
                    Text(stringResource(R.string.restore), color = Forest, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingImport = null }) {
                    Text(stringResource(R.string.cancel), color = Forest)
                }
            }
        )
    }

    // Fenêtre : confirmer « repartir de zéro ».
    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            containerColor = Cream,
            title = {
                Text(
                    text = stringResource(R.string.reset_q),
                    color = Ink,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.reset_desc, concerned),
                    color = Ink
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showResetDialog = false
                    val ok = resetUnreadableData(context, problem)
                    if (ok) {
                        onRecheck()
                    } else {
                        Toast.makeText(
                            context,
                            res.getString(R.string.reset_failed),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }) {
                    Text(
                        text = stringResource(R.string.reset),
                        color = Color(0xFF9E2A2B),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text(stringResource(R.string.cancel), color = Forest)
                }
            }
        )
    }
}

// ---------- Verrouillage : écran de code ----------

@Composable
private fun PinLockScreen(onUnlocked: () -> Unit) {
    val context = LocalContext.current
    val res = LocalResources.current
    val pinLength = remember { AppLock.pinLength(context) }
    var entered by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var waitSeconds by remember { mutableStateOf(AppLock.remainingWaitSeconds(context)) }

    // Compte à rebours après trop d'erreurs.
    LaunchedEffect(waitSeconds) {
        if (waitSeconds > 0) {
            delay(1000)
            waitSeconds = AppLock.remainingWaitSeconds(context)
        }
    }

    // Le bouton Retour quitte l'appli au lieu de passer sous l'écran de code.
    val activity = context as? android.app.Activity
    androidx.activity.compose.BackHandler { activity?.moveTaskToBack(true) }

    fun press(key: String) {
        if (waitSeconds > 0) return
        if (key == "⌫") {
            entered = entered.dropLast(1)
            return
        }
        if (entered.length >= pinLength) return
        entered += key
        message = null
        if (entered.length == pinLength) {
            if (AppLock.checkPin(context, entered)) {
                entered = ""
                onUnlocked()
            } else {
                entered = ""
                waitSeconds = AppLock.remainingWaitSeconds(context)
                message = res.getString(R.string.pin_wrong)
            }
        }
    }

    // Surface plein écran : elle cache l'appli et bloque les appuis dessous.
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Cream
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = null,
                tint = Forest,
                modifier = Modifier.size(40.dp)
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "PSST",
                color = Forest,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = stringResource(R.string.pin_enter),
                color = Ink,
                fontSize = 15.sp
            )

            Spacer(modifier = Modifier.height(22.dp))

            // Points : un par chiffre du code.
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                repeat(pinLength) { index ->
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .background(
                                color = if (index < entered.length) Forest else Brass,
                                shape = CircleShape
                            )
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = when {
                    waitSeconds > 0 -> stringResource(R.string.too_many_attempts, waitSeconds)
                    message != null -> message!!
                    else -> " "
                },
                color = Color(0xFF9E2A2B),
                fontSize = 13.sp
            )

            Spacer(modifier = Modifier.height(20.dp))

            // Pavé numérique.
            listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9"),
                listOf("", "0", "⌫")
            ).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    row.forEach { key ->
                        if (key.isEmpty()) {
                            Spacer(modifier = Modifier.size(72.dp))
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .background(color = Surface, shape = CircleShape)
                                    .clickable { press(key) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = key,
                                    color = Ink,
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }

            TextButton(
                onClick = {
                    val fragmentActivity = context as? android.app.Activity
                    if (fragmentActivity != null) {
                        AppLock.showSystemPrompt(
                            activity = fragmentActivity,
                            title = res.getString(R.string.pin_forgot),
                            subtitle = res.getString(R.string.pin_forgot_subtitle),
                            phoneLockOnly = true,
                            onSuccess = {
                                AppLock.resetFailures(context)
                                entered = ""
                                Toast.makeText(
                                    context,
                                    res.getString(R.string.pin_change_reminder),
                                    Toast.LENGTH_LONG
                                ).show()
                                onUnlocked()
                            },
                            onError = { msg -> if (msg != null) message = msg }
                        )
                    }
                }
            ) {
                Text(text = stringResource(R.string.pin_forgot_q), color = Forest)
            }
        }
    }
}

// ---------- Verrouillage : écran empreinte ----------

@Composable
private fun BiometricLockScreen(onUnlocked: () -> Unit) {
    val context = LocalContext.current
    val res = LocalResources.current
    val fragmentActivity = context as? android.app.Activity
    var message by remember { mutableStateOf<String?>(null) }

    fun askFingerprint() {
        if (fragmentActivity == null) return
        AppLock.showSystemPrompt(
            activity = fragmentActivity,
            title = res.getString(R.string.open_psst),
            subtitle = res.getString(R.string.fingerprint_touch),
            phoneLockOnly = false,
            onSuccess = { onUnlocked() },
            onError = { msg -> message = msg }
        )
    }

    // La fenêtre d'empreinte s'ouvre toute seule.
    LaunchedEffect(Unit) {
        delay(300)
        askFingerprint()
    }

    // Le bouton Retour quitte l'appli au lieu de passer sous l'écran.
    androidx.activity.compose.BackHandler { fragmentActivity?.moveTaskToBack(true) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Cream
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = null,
                tint = Forest,
                modifier = Modifier.size(40.dp)
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "PSST",
                color = Forest,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = stringResource(R.string.psst_locked),
                color = Ink,
                fontSize = 15.sp
            )

            if (message != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = message!!,
                    color = Color(0xFF9E2A2B),
                    fontSize = 13.sp
                )
            }

            Spacer(modifier = Modifier.height(28.dp))

            Button(
                onClick = {
                    message = null
                    askFingerprint()
                },
                modifier = Modifier.height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Accent),
                shape = RoundedCornerShape(15.dp)
            ) {
                Text(text = stringResource(R.string.unlock), color = OnAccent, fontSize = 15.sp)
            }
        }
    }
}

// Champ pour taper un code (chiffres masqués).
@Composable
private fun PinField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(it.filter { c -> c.isDigit() }.take(8)) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text(label) },
        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
            keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword
        ),
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = Ink),
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Forest,
            unfocusedBorderColor = Brass,
            focusedLabelColor = Forest,
            cursorColor = Forest,
            focusedContainerColor = Surface,
            unfocusedContainerColor = Surface
        )
    )
}

// Fenêtre : choisir un nouveau code (4 à 8 chiffres, tapé deux fois).
@Composable
private fun SetPinDialog(
    onDismiss: () -> Unit,
    onPinChosen: (String) -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    val tooShort = pin.length < 4
    val different = pin != confirm

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Cream,
        title = {
            Text(text = stringResource(R.string.pin_choose), color = Ink, fontWeight = FontWeight.SemiBold)
        },
        text = {
            Column {
                Text(
                    text = stringResource(R.string.pin_choose_desc),
                    color = Ink
                )
                Spacer(modifier = Modifier.height(12.dp))
                PinField(value = pin, onValueChange = { pin = it }, label = stringResource(R.string.lock_pin))
                Spacer(modifier = Modifier.height(8.dp))
                PinField(value = confirm, onValueChange = { confirm = it }, label = stringResource(R.string.pin_confirm))
                if (confirm.isNotEmpty() && different) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.pins_differ),
                        color = Color(0xFF9E2A2B),
                        fontSize = 13.sp
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !tooShort && !different,
                onClick = { onPinChosen(pin) }
            ) {
                Text(
                    text = stringResource(R.string.save),
                    color = if (!tooShort && !different) Forest else Color.Gray,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel), color = Forest)
            }
        }
    )
}

// Fenêtre : désactiver le verrouillage (le code actuel est demandé).
@Composable
private fun DisableLockDialog(
    onDismiss: () -> Unit,
    onDisabled: () -> Unit
) {
    val context = LocalContext.current
    val res = LocalResources.current
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Cream,
        title = {
            Text(text = stringResource(R.string.lock_disable), color = Ink, fontWeight = FontWeight.SemiBold)
        },
        text = {
            Column {
                Text(text = stringResource(R.string.pin_type_current), color = Ink)
                Spacer(modifier = Modifier.height(12.dp))
                PinField(value = pin, onValueChange = { pin = it; error = null }, label = stringResource(R.string.pin_current))
                if (error != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(text = error!!, color = Color(0xFF9E2A2B), fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = pin.isNotEmpty(),
                onClick = {
                    if (AppLock.checkPin(context, pin)) {
                        onDisabled()
                    } else {
                        pin = ""
                        val wait = AppLock.remainingWaitSeconds(context)
                        error = if (wait > 0) res.getString(R.string.too_many_attempts, wait)
                        else res.getString(R.string.pin_wrong_dot)
                    }
                }
            ) {
                Text(text = stringResource(R.string.disable), color = Forest, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel), color = Forest)
            }
        }
    )
}
