package com.abw3laa.wfix.data

import android.net.Uri

/** معلومات الجهاز المتحكَّم به بعد الفحص. */
data class TargetDevice(
    val usbName: String,
    val manufacturer: String = "",
    val model: String = "",
    val androidVersion: String = "",
    val sdk: Int? = null,
    val serial: String = "",
    val adbAuthorized: Boolean = true
) {
    val displayName: String
        get() = listOf(manufacturer, model).filter { it.isNotBlank() }.joinToString(" ")
            .ifBlank { usbName }
}

data class UserProfile(
    val name: String = "",
    val phone: String = "",
    val email: String = "",
    val address: String = "",
    val website: String = "",
    val note: String = ""
) {
    fun toQrPayload(): String = buildString {
        appendLine("w-fix profile")
        if (name.isNotBlank()) appendLine("N:$name")
        if (phone.isNotBlank()) appendLine("TEL:$phone")
        if (email.isNotBlank()) appendLine("EMAIL:$email")
        if (address.isNotBlank()) appendLine("ADR:$address")
        if (website.isNotBlank()) appendLine("URL:$website")
        if (note.isNotBlank()) appendLine("NOTE:$note")
    }.trim()
}

data class AppSettings(
    val whatsappPackage: String = "com.whatsapp",
    val backupDirectory: Uri? = null,
    val rememberLastTab: Boolean = true,
    val showAdvancedLogs: Boolean = true
)

data class OperationResult(
    val success: Boolean,
    val message: String,
    val output: String = "",
    val errorCode: String? = null
)

data class WFixUiState(
    val isBusy: Boolean = false,
    val progress: Float? = null,
    val status: String = "جاهز. وصّل الهاتف المتحكَّم به عبر USB‑C ثم اضغط فحص الهاتف.",
    val logs: List<String> = emptyList(),
    val device: TargetDevice? = null,
    val profile: UserProfile = UserProfile(),
    val settings: AppSettings = AppSettings(),
    val backupFileName: String? = null,
    val pendingConfirmation: PendingAction? = null
)

enum class PendingAction {
    FULL_UNINSTALL,
    RESTORE_BACKUP,
    REBOOT
}

enum class WFixOperation(val label: String) {
    INSPECT("فحص الهاتف"),
    UNINSTALL_KEEP_DATA("إلغاء تثبيت WhatsApp مع إبقاء البيانات"),
    UNINSTALL_WITH_DATA("إلغاء تثبيت WhatsApp مع بياناته"),
    INSTALL_WHATSAPP("تثبيت WhatsApp"),
    INSTALL_OLD_WHATSAPP("تثبيت old WhatsApp"),
    BACKUP_AB("أخذ نسخة احتياطية .ab"),
    RESTORE_AB("استعادة النسخة الاحتياطية"),
    REBOOT("إعادة تشغيل الهاتف")
}
