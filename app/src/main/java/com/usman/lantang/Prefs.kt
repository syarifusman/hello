package com.usman.lantang

import android.content.Context
import android.content.SharedPreferences
import kotlin.math.roundToInt

/** Penyimpanan pengaturan sederhana yang dipakai bersama oleh Activity dan Service. */
object Prefs {
    const val FILE = "lantang"
    const val KEY_GAIN_DB = "gain_db"
    const val KEY_RUNNING = "running"
    const val KEY_STATUS = "status"

    /** Batas atas penguatan. 15 dB ≈ 5,6× daya; lebih dari ini berisiko merusak speaker. */
    const val MAX_DB = 15f
    const val DEFAULT_DB = 6f

    fun sp(c: Context): SharedPreferences = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun gainDb(c: Context): Float = sp(c).getFloat(KEY_GAIN_DB, DEFAULT_DB).coerceIn(0f, MAX_DB)
    fun gainMb(c: Context): Int = (gainDb(c) * 100f).roundToInt()   // millibel
    fun setGainDb(c: Context, db: Float) = sp(c).edit().putFloat(KEY_GAIN_DB, db).apply()

    fun isRunning(c: Context) = sp(c).getBoolean(KEY_RUNNING, false)
    fun setRunning(c: Context, v: Boolean) = sp(c).edit().putBoolean(KEY_RUNNING, v).apply()

    fun status(c: Context): String = sp(c).getString(KEY_STATUS, "") ?: ""
    fun setStatus(c: Context, s: String) = sp(c).edit().putString(KEY_STATUS, s).apply()
}
