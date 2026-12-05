package com.canervural.seritsenkron

import java.util.UUID

/**
 * OC21 / duoCo Strip (wl.smartled.duoco.rgb) BLE protokolu.
 * Her komut 9 bayt: 7E .. .. .. .. .. .. .. EF
 * Mac uzerinde oc21_test.py ile dogrulandi.
 */
object Oc21 {
    val SERVICE: UUID = UUID.fromString("0000fff0-0000-1000-8000-00805f9b34fb")
    val WRITE_CHAR: UUID = UUID.fromString("0000fff3-0000-1000-8000-00805f9b34fb")

    private fun frame(vararg b: Int) = ByteArray(b.size) { b[it].toByte() }

    val POWER_ON: ByteArray = frame(0x7E, 0x04, 0x04, 0xF0, 0x00, 0x01, 0xFF, 0x00, 0xEF)
    val POWER_OFF: ByteArray = frame(0x7E, 0x04, 0x04, 0x00, 0x00, 0x00, 0xFF, 0x00, 0xEF)

    fun color(r: Int, g: Int, b: Int): ByteArray =
        frame(0x7E, 0x00, 0x05, 0x03, r, g, b, 0x00, 0xEF)

    /** 0-100 */
    fun brightness(pct: Int): ByteArray =
        frame(0x7E, 0x04, 0x01, pct.coerceIn(0, 100), 0x01, 0xFF, 0xFF, 0x00, 0xEF)
}
