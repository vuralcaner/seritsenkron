package com.canervural.seritsenkron

import android.content.Context

object Prefs {
    private fun sp(ctx: Context) = ctx.getSharedPreferences("serit", Context.MODE_PRIVATE)

    fun address(ctx: Context): String? = sp(ctx).getString("address", null)
    fun name(ctx: Context): String? = sp(ctx).getString("name", null)

    fun save(ctx: Context, address: String, name: String) {
        sp(ctx).edit().putString("address", address).putString("name", name).apply()
    }

    /** Renk parlaklik carpani, yuzde (100 = ekranla ayni). */
    fun gain(ctx: Context): Int = sp(ctx).getInt("gain", 130)
    fun setGain(ctx: Context, v: Int) = sp(ctx).edit().putInt("gain", v.coerceIn(50, 300)).apply()

    /** TV acilinca / ekran uyaninca otomatik baslat. */
    fun autoStart(ctx: Context): Boolean = sp(ctx).getBoolean("auto", true)
    fun setAutoStart(ctx: Context, v: Boolean) = sp(ctx).edit().putBoolean("auto", v).apply()

    /** Kullanici "Durdur"a bastiysa otomatik baslatma yapilmaz (tekrar Baslat'a basana kadar). */
    fun userStopped(ctx: Context): Boolean = sp(ctx).getBoolean("stopped", false)
    fun setUserStopped(ctx: Context, v: Boolean) = sp(ctx).edit().putBoolean("stopped", v).apply()
}
