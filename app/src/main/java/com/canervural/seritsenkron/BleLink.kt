package com.canervural.seritsenkron

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log

/** Serit ile tek BLE baglantisi. Koparsa 2 sn sonra yeniden baglanir. */
@SuppressLint("MissingPermission")
class BleLink(
    private val ctx: Context,
    private val address: String,
    private val onState: (String) -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var gatt: BluetoothGatt? = null
    @Volatile private var char: BluetoothGattCharacteristic? = null
    @Volatile private var closed = false

    val isReady: Boolean get() = char != null

    fun connect() {
        if (closed) return
        val adapter = (ctx.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
        if (adapter == null || !adapter.isEnabled) {
            onState("Bluetooth kapali")
            retry()
            return
        }
        onState("Seride baglaniliyor...")
        val dev = adapter.getRemoteDevice(address)
        gatt = dev.connectGatt(ctx, false, callback, BluetoothDevice.TRANSPORT_LE)
    }

    private fun retry() {
        if (!closed) main.postDelayed({ connect() }, 2000)
    }

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                g.discoverServices()
            } else {
                char = null
                g.close()
                if (gatt === g) gatt = null
                onState("Baglanti koptu, tekrar deneniyor")
                retry()
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            var c = g.getService(Oc21.SERVICE)?.getCharacteristic(Oc21.WRITE_CHAR)
            if (c == null) {
                // Yedek: ilk yazilabilir karakteristik
                c = g.services.flatMap { it.characteristics }.firstOrNull {
                    it.properties and (BluetoothGattCharacteristic.PROPERTY_WRITE or
                        BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0
                }
            }
            if (c == null) {
                onState("Yazilabilir karakteristik bulunamadi")
                g.disconnect()
                return
            }
            char = c
            write(Oc21.POWER_ON)
            // Seridin kendi parlakligini sona cek; ayari renk tarafinda yapiyoruz
            main.postDelayed({ write(Oc21.brightness(100)) }, 200)
            onState("Şerit bağlı")
        }
    }

    /** Mesgulse false doner; o kare atlanir. */
    fun write(data: ByteArray): Boolean {
        val g = gatt ?: return false
        val c = char ?: return false
        return try {
            if (Build.VERSION.SDK_INT >= 33) {
                g.writeCharacteristic(c, data, BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE) ==
                    BluetoothStatusCodes.SUCCESS
            } else {
                @Suppress("DEPRECATION")
                run {
                    c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                    c.value = data
                    g.writeCharacteristic(c)
                }
            }
        } catch (e: Exception) {
            Log.w("BleLink", "write", e)
            false
        }
    }

    fun close() {
        closed = true
        main.removeCallbacksAndMessages(null)
        char = null
        gatt?.let {
            it.disconnect()
            it.close()
        }
        gatt = null
    }
}
