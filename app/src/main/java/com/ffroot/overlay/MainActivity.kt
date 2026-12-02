package com.ffroot.overlay

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity() {

    private lateinit var statusText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 100)
            }
        }

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 80, 48, 48)
        }

        statusText = TextView(this).apply {
            text = "Status Root: Memeriksa KernelSU..."
            textSize = 15f
            setPadding(0, 0, 0, 32)
        }
        layout.addView(statusText)

        val pkgGroup = RadioGroup(this).apply {
            addView(RadioButton(context).apply {
                id = 1; text = "Free Fire (com.dts.freefireth)"; isChecked = true
            })
            addView(RadioButton(context).apply {
                id = 2; text = "Free Fire MAX (com.dts.freefiremax)"
            })
        }
        layout.addView(pkgGroup)

        val startBtn = Button(this).apply {
            text = "START OVERLAY & DAEMON"
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                    startActivity(intent)
                    Toast.makeText(context, "Aktifkan izin Display over other apps dulu", Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                val pkg = if (pkgGroup.checkedRadioButtonId == 2)
                    "com.dts.freefiremax" else "com.dts.freefireth"
                val svc = Intent(this@MainActivity, FloatingMenuService::class.java).apply {
                    putExtra("TARGET_PKG", pkg)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(svc)
                } else {
                    startService(svc)
                }
                Toast.makeText(context, "Overlay aktif. Buka Free Fire.", Toast.LENGTH_SHORT).show()
            }
        }
        layout.addView(startBtn)

        val stopBtn = Button(this).apply {
            text = "STOP OVERLAY"
            setOnClickListener {
                stopService(Intent(this@MainActivity, FloatingMenuService::class.java))
            }
        }
        layout.addView(stopBtn)

        setContentView(layout)
        checkKernelSU()
    }

    private fun checkKernelSU() {
        thread {
            val ok = try {
                val p = Runtime.getRuntime().exec(arrayOf("su", "-c", "id"))
                val out = p.inputStream.bufferedReader().readText()
                p.waitFor()
                out.contains("uid=0")
            } catch (_: Exception) {
                false
            }
            runOnUiThread {
                statusText.text = if (ok)
                    "Status Root: GRANTED (KernelSU uid=0)"
                else
                    "Status Root: DITOLAK — Buka KernelSU Manager > Superuser dan aktifkan izin untuk DripRoot ESP."
            }
        }
    }
}
