package com.abw3laa.wfix.core

import android.app.Application
import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.abw3laa.wfix.adb.AdbDeviceClient
import com.abw3laa.wfix.adb.UsbAdbCandidate
import com.abw3laa.wfix.adb.UsbAdbTransport
import com.abw3laa.wfix.data.AppSettings
import com.abw3laa.wfix.data.PendingAction
import com.abw3laa.wfix.data.SettingsRepository
import com.abw3laa.wfix.data.TargetDevice
import com.abw3laa.wfix.data.UserProfile
import com.abw3laa.wfix.data.WFixOperation
import com.abw3laa.wfix.data.WFixUiState
import androidx.documentfile.provider.DocumentFile
import com.tananaev.adblib.AdbAuthenticationFailedException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = SettingsRepository(application)
    private val transport = UsbAdbTransport(application)
    private var pendingRestoreUri: Uri? = null
    private val _uiState = MutableStateFlow(
        WFixUiState(profile = repository.profile.value, settings = repository.settings.value)
    )
    val uiState: StateFlow<WFixUiState> = _uiState.asStateFlow()

    fun scanPhone() = execute("فحص الهاتف") {
        val candidate = findCandidateOrRequestPermission() ?: return@execute null
        if (!transport.hasPermission(candidate)) {
            status("تم العثور على الهاتف، بانتظار موافقة USB. وافق على الرسالة ثم اضغط الفحص مرة أخرى.")
            return@execute null
        }
        withClient(candidate) { client ->
            val info = client.inspect()
            val target = TargetDevice(
                usbName = candidate.device.deviceName,
                manufacturer = info.manufacturer,
                model = info.model,
                androidVersion = info.androidVersion,
                sdk = info.sdk,
                serial = info.serial
            )
            _uiState.update { it.copy(device = target) }
            "${target.displayName} — Android ${target.androidVersion} (API ${target.sdk ?: "?"}); WhatsApp=${info.whatsappInstalled}"
        }
    }

    fun uninstallKeepData() = execute("إلغاء تثبيت WhatsApp مع إبقاء البيانات") {
        val result = withConnectedClient { it.uninstall(packageName(), keepData = true) }
        result.message
    }

    fun requestFullUninstall() {
        _uiState.update { it.copy(pendingConfirmation = PendingAction.FULL_UNINSTALL) }
    }

    fun requestReboot() {
        _uiState.update { it.copy(pendingConfirmation = PendingAction.REBOOT) }
    }

    fun confirmPendingAction() {
        val action = _uiState.value.pendingConfirmation ?: return
        _uiState.update { it.copy(pendingConfirmation = null) }
        when (action) {
            PendingAction.FULL_UNINSTALL -> execute("إلغاء تثبيت WhatsApp مع بياناته") {
                withConnectedClient { it.uninstall(packageName(), keepData = false) }.message
            }
            PendingAction.REBOOT -> execute("إعادة تشغيل الهاتف") {
                withConnectedClient { it.reboot() }.message
            }
            PendingAction.RESTORE_BACKUP -> pendingRestoreUri?.let(::confirmRestore)
        }
    }

    fun cancelPendingAction() {
        pendingRestoreUri = null
        _uiState.update { it.copy(pendingConfirmation = null) }
    }

    fun installWhatsApp(old: Boolean = false) = execute(if (old) "تثبيت old WhatsApp" else "تثبيت WhatsApp") {
        val asset = if (old) "payload/old-WhatsApp.apk" else "payload/WhatsApp.apk"
        if (!assetExists(asset)) {
            return@execute "لم يتم تضمين $asset. ضع APK في artifacts/whatsapp ثم أعد تشغيل workflow البناء."
        }
        val result = withConnectedClient { client ->
            getApplication<Application>().assets.open(asset).use { input ->
                client.installApk(input, packageName(), allowDowngradeRetry = true) { done, _ ->
                    _uiState.update { it.copy(progress = null, status = "تم رفع $done بايت…") }
                }
            }
        }
        result.message
    }

    fun backupAb() = execute("أخذ نسخة احتياطية .ab") {
        val file = createBackupFile()
            ?: return@execute "اختر مجلدًا للنسخ من الإعدادات أو سيُستخدم مجلد التطبيق تلقائيًا."
        val resolver = getApplication<Application>().contentResolver
        val output = resolver.openOutputStream(file.uri)
            ?: return@execute "تعذر الكتابة في مجلد النسخ المحدد."
        output.use { stream ->
            withConnectedClient { client ->
                client.backupAb(packageName(), stream) { bytes ->
                    _uiState.update { it.copy(progress = null, status = "استُلم $bytes بايت… افتح شاشة الهاتف وأكّد النسخ إن طُلب.") }
                }
            }
        }
        _uiState.update { it.copy(backupFileName = file.name) }
        "تم حفظ ${file.name}"
    }

    fun requestRestore(uri: Uri) {
        pendingRestoreUri = uri
        _uiState.update { it.copy(pendingConfirmation = PendingAction.RESTORE_BACKUP, backupFileName = uri.toString()) }
    }

    fun confirmRestore(uri: Uri) {
        _uiState.update { it.copy(pendingConfirmation = null) }
        execute("استعادة النسخة الاحتياطية") {
            val resolver = getApplication<Application>().contentResolver
            val input = resolver.openInputStream(uri) ?: return@execute "تعذر فتح ملف النسخة."
            input.use { stream -> withConnectedClient { it.restoreAb(stream) { bytes ->
                _uiState.update { state -> state.copy(progress = null, status = "أُرسل $bytes بايت… أكمل التأكيد على الهاتف إن ظهر.") }
            } }.message }
        }
    }

    fun chooseBackupDirectory(uri: Uri) {
        val flags = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching { getApplication<Application>().contentResolver.takePersistableUriPermission(uri, flags) }
        repository.saveSettings(_uiState.value.settings.copy(backupDirectory = uri))
        _uiState.update { it.copy(settings = repository.settings.value, status = "تم حفظ مجلد النسخ") }
    }

    fun saveProfile(profile: UserProfile) {
        repository.saveProfile(profile)
        _uiState.update { it.copy(profile = profile, status = "تم حفظ معلومات QR") }
    }

    fun saveSettings(settings: AppSettings) {
        repository.saveSettings(settings)
        _uiState.update { it.copy(settings = settings, status = "تم حفظ الإعدادات") }
    }

    fun clearLogs() { _uiState.update { it.copy(logs = emptyList()) } }

    private fun findCandidateOrRequestPermission(): UsbAdbCandidate? {
        val candidate = transport.candidates().firstOrNull()
        if (candidate == null) {
            status("لم يُعثر على واجهة ADB. تحقق من كابل OTG، وضع USB Host، وتفعيل USB Debugging.")
            return null
        }
        if (!transport.hasPermission(candidate)) transport.requestPermission(candidate)
        return candidate
    }

    private suspend fun <T> withConnectedClient(block: suspend (AdbDeviceClient) -> T): T {
        val candidate = transport.candidates().firstOrNull()
            ?: throw IllegalStateException("لم يُعثر على هاتف متحكَّم به عبر USB")
        if (!transport.hasPermission(candidate)) {
            transport.requestPermission(candidate)
            throw IllegalStateException("وافق على إذن USB ثم أعد المحاولة")
        }
        val connection = transport.openConnection(candidate)
        try {
            connection.connect(30, TimeUnit.SECONDS, false)
            return block(AdbDeviceClient(connection))
        } catch (error: AdbAuthenticationFailedException) {
            throw IllegalStateException("الهاتف لم يوافق على مفتاح ADB. افتح الهاتف واختر السماح دائمًا ثم أعد المحاولة.", error)
        } finally {
            runCatching { connection.close() }
        }
    }

    private suspend fun <T> withClient(candidate: UsbAdbCandidate, block: suspend (AdbDeviceClient) -> T): T {
        val connection = transport.openConnection(candidate)
        try {
            connection.connect(30, TimeUnit.SECONDS, false)
            return block(AdbDeviceClient(connection))
        } finally {
            runCatching { connection.close() }
        }
    }

    private fun execute(label: String, operation: suspend () -> String?) {
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, progress = null, status = "$label…") }
            log("بدء: $label")
            try {
                val result = operation()
                result?.let { log(it); status(it) }
            } catch (error: Exception) {
                val message = error.message ?: "خطأ غير معروف"
                log("خطأ: $message")
                status(message)
            } finally {
                _uiState.update { it.copy(isBusy = false, progress = null) }
            }
        }
    }

    private fun createBackupFile(): DocumentFile? {
        val app = getApplication<Application>()
        val directory = _uiState.value.settings.backupDirectory?.let { DocumentFile.fromTreeUri(app, it) }
            ?: DocumentFile.fromFile(app.getExternalFilesDir("wfix/backups")?.apply { mkdirs() } ?: return null)
        val fileName = "whatsapp-${SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())}.ab"
        return directory.createFile("application/octet-stream", fileName)
    }

    private fun assetExists(path: String): Boolean = getApplication<Application>().assets.list(path.substringBeforeLast('/'))
        ?.contains(path.substringAfterLast('/')) == true

    private fun packageName() = _uiState.value.settings.whatsappPackage.ifBlank { "com.whatsapp" }

    private fun log(message: String) {
        val stamp = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        _uiState.update { it.copy(logs = (it.logs + "[$stamp] $message").takeLast(200)) }
    }

    private fun status(message: String) { _uiState.update { it.copy(status = message) } }
}
