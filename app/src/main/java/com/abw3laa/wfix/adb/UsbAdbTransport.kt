package com.abw3laa.wfix.adb

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import com.tananaev.adblib.AdbBase64
import com.tananaev.adblib.AdbConnection
import com.tananaev.adblib.AdbCrypto
import java.io.File
import java.io.IOException

const val ACTION_USB_PERMISSION = "com.abw3laa.wfix.USB_PERMISSION"

data class UsbAdbCandidate(
    val device: UsbDevice,
    val adbInterface: UsbInterface,
    val inputEndpoint: UsbEndpoint,
    val outputEndpoint: UsbEndpoint
)

class UsbAdbTransport(private val context: Context) {
    private val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager

    fun candidates(): List<UsbAdbCandidate> = usbManager.deviceList.values.mapNotNull { device ->
        val adbInterface = (0 until device.interfaceCount)
            .map(device::getInterface)
            .firstOrNull { intf ->
                intf.interfaceClass == 0xff &&
                    intf.interfaceSubclass == 0x42 &&
                    intf.interfaceProtocol == 0x01
            } ?: return@mapNotNull null

        val input = (0 until adbInterface.endpointCount)
            .map(adbInterface::getEndpoint)
            .firstOrNull { it.direction == 0x80 && it.type == 2 }
            ?: return@mapNotNull null
        val output = (0 until adbInterface.endpointCount)
            .map(adbInterface::getEndpoint)
            .firstOrNull { it.direction == 0x00 && it.type == 2 }
            ?: return@mapNotNull null

        UsbAdbCandidate(device, adbInterface, input, output)
    }

    fun requestPermission(candidate: UsbAdbCandidate) {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            candidate.device.deviceId,
            Intent(ACTION_USB_PERMISSION).setPackage(context.packageName),
            flags
        )
        usbManager.requestPermission(candidate.device, pendingIntent)
    }

    fun hasPermission(candidate: UsbAdbCandidate): Boolean = usbManager.hasPermission(candidate.device)

    @Throws(IOException::class)
    fun openConnection(candidate: UsbAdbCandidate): AdbConnection {
        if (!hasPermission(candidate)) throw IOException("USB permission has not been granted")
        val deviceConnection = usbManager.openDevice(candidate.device)
            ?: throw IOException("Android could not open the USB device")

        if (!deviceConnection.claimInterface(candidate.adbInterface, true)) {
            deviceConnection.close()
            throw IOException("Could not claim the ADB USB interface")
        }

        return try {
            val socket = UsbAdbSocket(deviceConnection, candidate.inputEndpoint, candidate.outputEndpoint)
            AdbConnection.create(socket, loadOrCreateKeys())
        } catch (error: Exception) {
            deviceConnection.close()
            throw IOException("Could not initialize ADB over USB", error)
        }
    }

    private fun loadOrCreateKeys(): AdbCrypto {
        val keyDirectory = File(context.filesDir, "adb-keys").apply { mkdirs() }
        val privateKey = File(keyDirectory, "adbkey")
        val publicKey = File(keyDirectory, "adbkey.pub")
        val base64 = AdbBase64 { bytes ->
            android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
        }

        return if (privateKey.exists() && publicKey.exists()) {
            AdbCrypto.loadAdbKeyPair(base64, privateKey, publicKey)
        } else {
            AdbCrypto.generateAdbKeyPair(base64).also { it.saveAdbKeyPair(privateKey, publicKey) }
        }
    }
}
