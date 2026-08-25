package com.abw3laa.wfix

import android.graphics.Bitmap
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.abw3laa.wfix.core.MainViewModel
import com.abw3laa.wfix.data.AppSettings
import com.abw3laa.wfix.data.PendingAction
import com.abw3laa.wfix.data.UserProfile
import com.abw3laa.wfix.data.WFixOperation
import com.abw3laa.wfix.data.WFixUiState
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import com.google.zxing.common.BitMatrix

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { WFixApp() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WFixApp(vm: MainViewModel = viewModel()) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(state.status) {
        if (state.status.isNotBlank()) snackbar.showSnackbar(state.status)
    }

    val tabs = listOf("الرئيسية", "الإعدادات", "التعليمات")
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("w-fix", fontWeight = FontWeight.Bold)
                        Text("أداة صيانة Android عبر USB‑C", style = MaterialTheme.typography.labelSmall)
                    }
                },
                actions = { Icon(Icons.Default.Build, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
            )
        },
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { index, title ->
                    NavigationBarItem(
                        selected = tab == index,
                        onClick = { tab = index },
                        icon = {
                            Icon(
                                when (index) {
                                    0 -> Icons.Default.Build
                                    1 -> Icons.Default.Settings
                                    else -> Icons.Default.Description
                                },
                                contentDescription = title
                            )
                        },
                        label = { Text(title) }
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Surface(modifier = Modifier.fillMaxSize().padding(padding), color = Color(0xFFF7F8FC)) {
            when (tab) {
                0 -> DashboardScreen(state, vm)
                1 -> SettingsScreen(state, vm)
                else -> GuideScreen()
            }
        }
    }

    state.pendingConfirmation?.let { action ->
        val message = when (action) {
            PendingAction.FULL_UNINSTALL -> "سيُحذف WhatsApp مع بياناته بالكامل. لا يمكن التراجع عن ذلك. تأكد من وجود نسخة احتياطية."
            PendingAction.RESTORE_BACKUP -> "ستبدأ استعادة ملف النسخة على الهاتف المتحكَّم به. قد تظهر نافذة تأكيد على الهاتف نفسه."
            PendingAction.REBOOT -> "سيُعاد تشغيل الهاتف المتحكَّم به الآن."
        }
        AlertDialog(
            onDismissRequest = vm::cancelPendingAction,
            title = { Text("تأكيد العملية") },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = vm::confirmPendingAction) { Text("متابعة") } },
            dismissButton = { TextButton(onClick = vm::cancelPendingAction) { Text("إلغاء") } }
        )
    }
}

@Composable
private fun DashboardScreen(state: WFixUiState, vm: MainViewModel) {
    val restorePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(vm::requestRestore)
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(Modifier.height(8.dp)) }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text("حالة الاتصال", fontWeight = FontWeight.Bold)
                            Text(state.device?.let { "متصل: ${it.displayName.ifBlank { it.usbName }}" } ?: "غير متصل")
                        }
                        OutlinedButton(enabled = !state.isBusy, onClick = vm::scanPhone) { Text("فحص") }
                    }
                    state.device?.let { device ->
                        Divider()
                        Text("Android ${device.androidVersion} • API ${device.sdk ?: "؟"}")
                        Text("Serial: ${device.serial.ifBlank { "غير متاح" }}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        item {
            if (state.isBusy) {
                if (state.progress == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                else LinearProgressIndicator({ state.progress }, Modifier.fillMaxWidth())
            }
            Text(state.status, Modifier.padding(vertical = 6.dp), style = MaterialTheme.typography.bodyMedium)
        }
        item { Text("عمليات WhatsApp", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium) }
        item {
            OperationButton(Icons.Default.Delete, WFixOperation.UNINSTALL_KEEP_DATA.label, !state.isBusy, vm::uninstallKeepData)
        }
        item {
            OperationButton(Icons.Default.Delete, WFixOperation.UNINSTALL_WITH_DATA.label, !state.isBusy, vm::requestFullUninstall)
        }
        item {
            OperationButton(Icons.Default.InstallMobile, WFixOperation.INSTALL_WHATSAPP.label, !state.isBusy) { vm.installWhatsApp(false) }
        }
        item {
            OperationButton(Icons.Default.InstallMobile, WFixOperation.INSTALL_OLD_WHATSAPP.label, !state.isBusy) { vm.installWhatsApp(true) }
        }
        item { Text("النسخ والاستعادة", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium) }
        item {
            OperationButton(Icons.Default.Storage, WFixOperation.BACKUP_AB.label, !state.isBusy, vm::backupAb)
        }
        item {
            OperationButton(Icons.Default.Storage, WFixOperation.RESTORE_AB.label, !state.isBusy) {
                restorePicker.launch(arrayOf("application/octet-stream", "application/x-android-backup", "*/*"))
            }
        }
        item { Text("النظام", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium) }
        item {
            OperationButton(Icons.Default.RestartAlt, WFixOperation.REBOOT.label, !state.isBusy, vm::requestReboot)
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF111827))) {
                Column(Modifier.padding(14.dp)) {
                    Text("سجل العملية", color = Color.White, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    if (state.logs.isEmpty()) Text("لا توجد عمليات بعد", color = Color(0xFFCBD5E1))
                    else state.logs.takeLast(8).forEach { Text(it, color = Color(0xFFE2E8F0), style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun OperationButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().height(52.dp),
        shape = RoundedCornerShape(14.dp)
    ) {
        Icon(icon, contentDescription = null)
        Spacer(Modifier.width(10.dp))
        Text(label)
    }
}

@Composable
private fun SettingsScreen(state: WFixUiState, vm: MainViewModel) {
    var profile by remember(state.profile) { mutableStateOf(state.profile) }
    var settings by remember(state.settings) { mutableStateOf(state.settings) }
    var showQr by rememberSaveable { mutableStateOf(false) }
    val directoryPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let(vm::chooseBackupDirectory)
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("الإعدادات", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("معلوماتي كما في تطبيق QR", style = MaterialTheme.typography.titleMedium)
        ProfileField("الاسم", profile.name) { profile = profile.copy(name = it) }
        ProfileField("رقم الهاتف", profile.phone) { profile = profile.copy(phone = it) }
        ProfileField("البريد الإلكتروني", profile.email) { profile = profile.copy(email = it) }
        ProfileField("العنوان", profile.address) { profile = profile.copy(address = it) }
        ProfileField("رابط الموقع", profile.website) { profile = profile.copy(website = it) }
        ProfileField("ملاحظة", profile.note, singleLine = false) { profile = profile.copy(note = it) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { vm.saveProfile(profile) }) { Text("حفظ المعلومات") }
            OutlinedButton(onClick = { showQr = !showQr }) { Text(if (showQr) "إخفاء QR" else "عرض QR") }
        }
        if (showQr) QrCard(profile.toQrPayload())

        Divider(Modifier.padding(vertical = 8.dp))
        Text("اتصال وملفات", style = MaterialTheme.typography.titleMedium)
        ProfileField("اسم الحزمة المستهدفة", settings.whatsappPackage) {
            settings = settings.copy(whatsappPackage = it)
        }
        Text("المسار الافتراضي داخل التطبيق: Android/data/com.abw3laa.wfix/files/wfix/backups", style = MaterialTheme.typography.bodySmall)
        Text("لإنشاء مجلد ظاهر للمستخدم، اختر مجلدًا يدويًا:", style = MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick = { directoryPicker.launch(null) }) { Text("اختيار مجلد النسخ") }
        Text(settings.backupDirectory?.toString() ?: "لم يتم اختيار مجلد خارجي", style = MaterialTheme.typography.bodySmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("عرض السجل التفصيلي", Modifier.weight(1f))
            Switch(checked = settings.showAdvancedLogs, onCheckedChange = { settings = settings.copy(showAdvancedLogs = it) })
        }
        Button(onClick = { vm.saveSettings(settings) }, modifier = Modifier.fillMaxWidth()) { Text("حفظ الإعدادات") }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun ProfileField(label: String, value: String, singleLine: Boolean = true, onValueChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 3
    )
}

@Composable
private fun QrCard(payload: String) {
    val bitmap = remember(payload) { createQrBitmap(payload) }
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            bitmap?.let { Image(it.asImageBitmap(), contentDescription = "QR", Modifier.size(230.dp)) }
                ?: Text("أدخل معلومات لإنشاء QR")
            Spacer(Modifier.height(8.dp))
            Text(payload, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        }
    }
}

private fun createQrBitmap(payload: String): Bitmap? = runCatching {
    val matrix: BitMatrix = MultiFormatWriter().encode(payload, BarcodeFormat.QR_CODE, 640, 640)
    Bitmap.createBitmap(matrix.width, matrix.height, Bitmap.Config.RGB_565).apply {
        for (x in 0 until matrix.width) for (y in 0 until matrix.height) {
            setPixel(x, y, if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
        }
    }
}.getOrNull()

@Composable
private fun GuideScreen() {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("تعليمات الاستخدام", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("1. وصّل الهاتفين بكابل USB‑C يدعم OTG ونقل البيانات. الهاتف المتحكِّم يجب أن يدعم USB Host.")
        Text("2. في الهاتف المتحكَّم به فعّل Developer options ثم USB debugging، وافتح قفل الشاشة.")
        Text("3. وافق على نافذة RSA واختر السماح دائمًا لهذا الكمبيوتر/الهاتف. لا يمكن للتطبيق تجاوز هذا الإذن.")
        Text("4. ضع ملفي WhatsApp.apk وold-WhatsApp.apk في artifacts/whatsapp قبل تشغيل workflow البناء.")
        Text("5. إذا رفض الهاتف التثبيت، اقرأ سبب Package Manager في السجل: قد يكون اختلاف التوقيع، خفض versionCode، ABI، minSdk، أو منع المصدر.")
        Text("6. في Android 8 وما بعده قد تحتاج إلى السماح لمصدر التثبيت الذي يبدأ العملية. افتح الإعداد الذي يقترحه النظام بدل تعطيل الحماية بالكامل.")
        Text("7. النسخ بصيغة .ab قد لا يعمل على Android الحديث؛ يجب تأكيد العملية على الهاتف، وقد تحتاج إلى استخدام النسخ الرسمي داخل WhatsApp.")
        Text("المبدأ الأمني: w-fix ينفذ أوامر ADB بعد موافقة المستخدم فقط، ولا يحاول تجاوز قفل الشاشة أو سياسات إدارة الجهاز أو حماية التوقيع.")
    }
}
