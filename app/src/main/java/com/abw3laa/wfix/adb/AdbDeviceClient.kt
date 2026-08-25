package com.abw3laa.wfix.adb

import com.tananaev.adblib.AdbConnection
import com.tananaev.adblib.AdbStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AdbDeviceClient(private val connection: AdbConnection) : AutoCloseable {
    suspend fun inspect(): DeviceInspection = withContext(Dispatchers.IO) {
        val props = mapOf(
            "manufacturer" to run("getprop ro.product.manufacturer"),
            "model" to run("getprop ro.product.model"),
            "android" to run("getprop ro.build.version.release"),
            "sdk" to run("getprop ro.build.version.sdk"),
            "serial" to run("getprop ro.serialno")
        )
        val packageDump = run("dumpsys package com.whatsapp", tolerateFailure = true)
        DeviceInspection(
            manufacturer = props["manufacturer"].cleanValue(),
            model = props["model"].cleanValue(),
            androidVersion = props["android"].cleanValue(),
            sdk = props["sdk"].cleanValue().toIntOrNull(),
            serial = props["serial"].cleanValue(),
            whatsappInstalled = packageDump.contains("Package [com.whatsapp]"),
            whatsappPackageDump = packageDump
        )
    }

    suspend fun run(command: String, tolerateFailure: Boolean = false): String = withContext(Dispatchers.IO) {
        val stream = connection.open("shell:$command")
        val output = ByteArrayOutputStream()
        try {
            while (true) {
                val chunk = stream.read()
                output.write(chunk)
            }
        } catch (closed: IOException) {
            if (!tolerateFailure && output.size() == 0 && closed.message != "Stream closed") {
                throw closed
            }
        } finally {
            runCatching { stream.close() }
        }
        output.toString(StandardCharsets.UTF_8.name()).trim()
    }

    suspend fun uninstall(packageName: String, keepData: Boolean): CommandResult = withContext(Dispatchers.IO) {
        val safePackage = requirePackageName(packageName)
        val option = if (keepData) " -k" else ""
        val result = run("pm uninstall$option $safePackage", tolerateFailure = true)
        CommandResult(
            success = result.equals("Success", ignoreCase = true),
            output = result,
            message = if (result.equals("Success", ignoreCase = true)) "تمت إزالة الحزمة بنجاح" else result.ifBlank { "فشل أمر الإزالة" }
        )
    }

    suspend fun installApk(
        apk: InputStream,
        packageName: String,
        allowDowngradeRetry: Boolean = true,
        onProgress: (Long, Long?) -> Unit = { _, _ -> }
    ): CommandResult = withContext(Dispatchers.IO) {
        val safePackage = requirePackageName(packageName)
        val remote = "/data/local/tmp/wfix-${System.currentTimeMillis()}.apk"
        try {
            pushRawFile(apk, remote, onProgress)
            val normal = run("pm install -r $remote", tolerateFailure = true)
            if (normal.equals("Success", ignoreCase = true)) {
                return@withContext CommandResult(true, normal, "تم تثبيت التطبيق بنجاح")
            }

            if (allowDowngradeRetry && looksLikeVersionOrCompatibilityFailure(normal)) {
                val retry = run("pm install -r -d $remote", tolerateFailure = true)
                if (retry.equals("Success", ignoreCase = true)) {
                    return@withContext CommandResult(
                        true,
                        "$normal\nRetry with -d: $retry",
                        "تم التثبيت بعد السماح بخفض versionCode"
                    )
                }
                return@withContext CommandResult(
                    false,
                    "$normal\nRetry with -d: $retry",
                    explainInstallFailure(normal, retry)
                )
            }
            CommandResult(false, normal, explainInstallFailure(normal, null))
        } finally {
            runCatching { run("rm -f $remote", tolerateFailure = true) }
        }
    }

    suspend fun backupAb(
        packageName: String,
        output: OutputStream,
        onBytes: (Long) -> Unit = {}
    ): CommandResult = withContext(Dispatchers.IO) {
        val safePackage = requirePackageName(packageName)
        val stream = connection.open("backup: -apk -obb $safePackage")
        var total = 0L
        try {
            while (true) {
                val chunk = stream.read()
                output.write(chunk)
                total += chunk.size
                onBytes(total)
            }
        } catch (closed: IOException) {
            if (closed.message != "Stream closed" && total == 0L) {
                return@withContext CommandResult(false, closed.message.orEmpty(), "تعذر بدء النسخ الاحتياطي")
            }
        } finally {
            runCatching { output.flush() }
            runCatching { stream.close() }
        }
        CommandResult(total > 0L, "bytes=$total", if (total > 0) "اكتملت النسخة الاحتياطية .ab" else "لم يُرجع الهاتف ملفًا")
    }

    suspend fun restoreAb(
        input: InputStream,
        onBytes: (Long) -> Unit = {}
    ): CommandResult = withContext(Dispatchers.IO) {
        val stream = connection.open("restore:")
        val buffer = ByteArray(32 * 1024)
        var total = 0L
        try {
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (count == 0) continue
                stream.write(buffer.copyOf(count))
                total += count
                onBytes(total)
            }
            stream.close()
        } catch (error: Exception) {
            runCatching { stream.close() }
            return@withContext CommandResult(false, error.message.orEmpty(), "تعذر استعادة النسخة الاحتياطية")
        } finally {
            input.close()
        }
        CommandResult(total > 0L, "bytes=$total", if (total > 0) "اكتملت عملية الاستعادة؛ راجع شاشة الهاتف" else "ملف النسخة فارغ")
    }

    suspend fun reboot(): CommandResult = withContext(Dispatchers.IO) {
        val result = run("reboot", tolerateFailure = true)
        CommandResult(true, result, "أُرسل أمر إعادة التشغيل")
    }

    private suspend fun pushRawFile(
        input: InputStream,
        remote: String,
        onProgress: (Long, Long?) -> Unit
    ) {
        val stream: AdbStream = connection.open("shell:cat > $remote")
        val buffer = ByteArray(32 * 1024)
        var total = 0L
        try {
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (count == 0) continue
                stream.write(buffer.copyOf(count))
                total += count
                onProgress(total, null)
            }
        } finally {
            input.close()
            runCatching { stream.close() }
        }
    }

    override fun close() { runCatching { connection.close() } }

    private fun requirePackageName(packageName: String): String {
        require(Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+").matches(packageName)) {
            "Invalid Android package name"
        }
        return packageName
    }

    private fun String?.cleanValue(): String = this.orEmpty().lineSequence().lastOrNull().orEmpty().trim()

    private fun looksLikeVersionOrCompatibilityFailure(output: String): Boolean {
        val text = output.uppercase()
        return listOf(
            "VERSION_DOWNGRADE",
            "UPDATE_INCOMPATIBLE",
            "SIGNATURE",
            "INCOMPATIBLE",
            "OLDER SDK",
            "NO MATCHING ABIS"
        ).any(text::contains)
    }

    private fun explainInstallFailure(first: String, retry: String?): String {
        val all = listOfNotNull(first, retry).joinToString("\n")
        val upper = all.uppercase()
        return when {
            "VERSION_DOWNGRADE" in upper -> "الإصدار المراد تثبيته أقدم من الموجود. استخدم نسخة أحدث أو احذف الحزمة بالكامل بعد أخذ نسخة احتياطية."
            "SIGNATURE" in upper || "UPDATE_INCOMPATIBLE" in upper -> "شهادة توقيع النسخة لا تطابق النسخة الموجودة. لا يمكن تحديثها فوقها؛ يلزم حذف الحزمة أو استخدام APK موقّع بالشهادة نفسها."
            "UNKNOWN SOURCES" in upper || "INSTALL_PARSE_FAILED" in upper -> "ملف APK غير صالح أو التثبيت من المصدر غير مسموح على الهاتف المتحكَّم به."
            "OLDER SDK" in upper -> "التطبيق لا يدعم إصدار Android الموجود على الهاتف."
            "NO MATCHING ABIS" in upper -> "معمارية APK لا تطابق معمارية الهاتف. استخدم APK universal أو نسخة ABI مناسبة."
            else -> all.ifBlank { "فشل التثبيت دون رسالة واضحة من Package Manager" }
        }
    }
}

data class DeviceInspection(
    val manufacturer: String,
    val model: String,
    val androidVersion: String,
    val sdk: Int?,
    val serial: String,
    val whatsappInstalled: Boolean,
    val whatsappPackageDump: String
)

data class CommandResult(
    val success: Boolean,
    val output: String,
    val message: String
)
