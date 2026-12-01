package com.usman.lantang

import android.Manifest
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.materialswitch.MaterialSwitch
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var txtGain: TextView
    private lateinit var txtWarn: TextView
    private lateinit var txtStatus: TextView
    private lateinit var seek: SeekBar
    private lateinit var swBoost: MaterialSwitch

    // Penggeser memakai langkah 0,5 dB: 0..30 → 0..15 dB
    private val steps = (Prefs.MAX_DB * 2).toInt()

    private val notifPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { startBoost() }

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == Prefs.KEY_STATUS || key == Prefs.KEY_RUNNING) runOnUiThread { refreshStatus() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        txtGain = findViewById(R.id.txtGain)
        txtWarn = findViewById(R.id.txtWarn)
        txtStatus = findViewById(R.id.txtStatus)
        seek = findViewById(R.id.seekGain)
        swBoost = findViewById(R.id.swBoost)

        seek.max = steps
        seek.progress = (Prefs.gainDb(this) * 2).toInt()
        showGain(Prefs.gainDb(this))

        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar, p: Int, fromUser: Boolean) {
                val db = p / 2f
                showGain(db)
                if (fromUser) {
                    Prefs.setGainDb(this@MainActivity, db)
                    if (Prefs.isRunning(this@MainActivity)) sendToService(BoostService.ACTION_UPDATE)
                }
            }
            override fun onStartTrackingTouch(sb: SeekBar) {}
            override fun onStopTrackingTouch(sb: SeekBar) {}
        })

        swBoost.setOnCheckedChangeListener { _, checked ->
            if (checked == Prefs.isRunning(this)) return@setOnCheckedChangeListener
            if (checked) requestThenStart() else stopBoost()
        }

        findViewById<Button>(R.id.btnPreset).setOnClickListener { setPreset(8f) }
        findViewById<Button>(R.id.btnPresetMax).setOnClickListener { setPreset(12f) }

        findViewById<Button>(R.id.btnMaxVolume).setOnClickListener {
            val am = getSystemService(AudioManager::class.java)
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            am.setStreamVolume(AudioManager.STREAM_MUSIC, max, AudioManager.FLAG_SHOW_UI)
        }
    }

    override fun onStart() {
        super.onStart()
        Prefs.sp(this).registerOnSharedPreferenceChangeListener(prefListener)
        refreshStatus()
    }

    override fun onStop() {
        Prefs.sp(this).unregisterOnSharedPreferenceChangeListener(prefListener)
        super.onStop()
    }

    private fun setPreset(db: Float) {
        seek.progress = (db * 2).toInt()
        showGain(db)
        Prefs.setGainDb(this, db)
        if (Prefs.isRunning(this)) sendToService(BoostService.ACTION_UPDATE)
    }

    private fun showGain(db: Float) {
        txtGain.text = String.format(Locale("id", "ID"), "+%.1f dB", db)
        txtWarn.text = when {
            db > 10f -> getString(R.string.warn_high)
            db > 6f -> getString(R.string.warn_mid)
            else -> getString(R.string.warn_low)
        }
        val color = when {
            db > 10f -> R.color.warn_red
            db > 6f -> R.color.warn_amber
            else -> R.color.ok_green
        }
        txtWarn.setTextColor(ContextCompat.getColor(this, color))
    }

    private fun refreshStatus() {
        val running = Prefs.isRunning(this)
        if (swBoost.isChecked != running) swBoost.isChecked = running
        val s = Prefs.status(this)
        txtStatus.text = if (s.isBlank()) getString(R.string.status_off) else s
    }

    private fun requestThenStart() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            startBoost()
        }
    }

    private fun startBoost() {
        try {
            ContextCompat.startForegroundService(
                this, Intent(this, BoostService::class.java).setAction(BoostService.ACTION_START)
            )
            Toast.makeText(this, R.string.toast_on, Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            swBoost.isChecked = false
            Toast.makeText(this, getString(R.string.toast_fail, e.message), Toast.LENGTH_LONG).show()
        }
    }

    private fun stopBoost() {
        sendToService(BoostService.ACTION_STOP)
        Toast.makeText(this, R.string.toast_off, Toast.LENGTH_SHORT).show()
    }

    private fun sendToService(action: String) {
        val i = Intent(this, BoostService::class.java).setAction(action)
        if (action == BoostService.ACTION_STOP) startService(i)
        else ContextCompat.startForegroundService(this, i)
    }
}
