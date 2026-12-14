package com.example.sysmon

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Typeface
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.widget.ScrollView
import android.widget.TextView
import java.io.File

class MainActivity : Activity() {
    private lateinit var tv: TextView
    private val h = Handler(Looper.getMainLooper())
    private var lastCpu = Process.getElapsedCpuTime()
    private var lastT = SystemClock.elapsedRealtime()

    private val tick = object : Runnable {
        override fun run() {
            tv.text = build()
            h.postDelayed(this, 1000)
        }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        tv = TextView(this).apply {
            textSize = 16f
            typeface = Typeface.MONOSPACE
            setPadding(48, 96, 48, 48)
            setTextColor(Color.parseColor("#E3EEEC"))
        }
        val sv = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#0F1716"))
            addView(tv)
        }
        setContentView(sv)
    }

    override fun onResume() { super.onResume(); h.post(tick) }
    override fun onPause() { super.onPause(); h.removeCallbacks(tick) }

    private fun bar(f: Double, n: Int = 24): String {
        val k = (f.coerceIn(0.0, 1.0) * n).toInt()
        return "█".repeat(k) + "░".repeat(n - k)
    }

    private fun gb(b: Long) = "%.1f GB".format(b / 1073741824.0)

    private fun build(): String {
        val sb = StringBuilder("Monitor de sistema\n\n")

        val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        val used = mi.totalMem - mi.availMem
        val f = used.toDouble() / mi.totalMem
        sb.append("RAM\n${bar(f)} ${"%.0f".format(f * 100)}%\n")
        sb.append("${gb(used)} de ${gb(mi.totalMem)}\n\n")

        val now = Process.getElapsedCpuTime()
        val t = SystemClock.elapsedRealtime()
        val cores = Runtime.getRuntime().availableProcessors()
        val cpuApp = (now - lastCpu).toDouble() / maxOf(1L, t - lastT) / cores
        lastCpu = now; lastT = t
        sb.append("CPU usada por esta app: ${"%.1f".format(cpuApp * 100)}%\n")
        sb.append("(Android no permite leer la CPU total)\n\n")

        sb.append("Temperaturas\n")
        val bat = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val bt = bat?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) ?: -1
        if (bt >= 0) sb.append("Batería: ${"%.1f".format(bt / 10.0)} °C\n")

        var zones = 0
        File("/sys/class/thermal").listFiles()
            ?.filter { it.name.startsWith("thermal_zone") }
            ?.sortedBy { it.name }
            ?.forEach { z ->
                try {
                    val type = File(z, "type").readText().trim()
                    var v = File(z, "temp").readText().trim().toDouble()
                    if (v > 1000) v /= 1000.0
                    if (v in 1.0..130.0) {
                        sb.append("$type: ${"%.1f".format(v)} °C\n")
                        zones++
                    }
                } catch (e: Exception) { }
            }
        if (zones == 0) {
            sb.append("Sensores de CPU/GPU no accesibles en este teléfono.\n")
        }

        if (Build.VERSION.SDK_INT >= 29) {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            val estado = when (pm.currentThermalStatus) {
                0 -> "Normal"
                1 -> "Ligero"
                2 -> "Moderado"
                3 -> "Severo"
                4 -> "Crítico"
                else -> "Emergencia"
            }
            sb.append("\nEstado térmico: $estado\n")
        }
        return sb.toString()
