package com.ffroot.overlay

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.net.LocalSocket
import android.net.LocalSocketAddress
import android.os.Build
import android.os.IBinder
import android.util.DisplayMetrics
import android.view.*
import android.widget.*
import java.io.DataInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.math.abs

class FloatingMenuService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var espView: EspOverlayView
    private lateinit var menuRoot: LinearLayout
    private lateinit var bubbleBtn: TextView
    private var macroBtn: TextView? = null

    private val running = AtomicBoolean(true)
    private var targetPkg = "com.dts.freefireth"
    private var daemonProcess: Process? = null
    private var initialized = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        targetPkg = intent?.getStringExtra("TARGET_PKG") ?: "com.dts.freefireth"
        startForegroundNotification()
        if (!initialized) {
            initialized = true
            setupOverlay()
            startRootDaemon()
            startSocketReader()
        }
        return START_STICKY
    }

    private fun startForegroundNotification() {
        val channelId = "ff_root_esp"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(channelId, "DripRoot Overlay", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
        val notif = Notification.Builder(this, channelId)
            .setContentTitle("DripRoot ESP Aktif")
            .setContentText("Target: $targetPkg")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(101, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(101, notif)
        }
    }

    private fun overlayType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE

    private fun setupOverlay() {
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        espView = EspOverlayView(this)
        val espParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            espParams.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        windowManager.addView(espView, espParams)

        bubbleBtn = TextView(this).apply {
            text = "DC"
            setTextColor(Color.WHITE)
            textSize = 14f
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.argb(220, 25, 25, 30))
                setStroke(4, Color.parseColor("#C832FF"))
            }
        }
        val bubbleParams = WindowManager.LayoutParams(
            120, 120,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 80
            y = 180
        }
        attachDrag(bubbleBtn, bubbleParams) {
            menuRoot.visibility = if (menuRoot.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        }
        windowManager.addView(bubbleBtn, bubbleParams)

        menuRoot = buildDripMenu()
        val menuParams = WindowManager.LayoutParams(
            680,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = 140
        }
        windowManager.addView(menuRoot, menuParams)
    }

    private fun buildDripMenu(): LinearLayout {
        val bg = GradientDrawable().apply {
            setColor(Color.argb(235, 18, 18, 22))
            setStroke(4, Color.parseColor("#C832FF"))
            cornerRadius = 8f
        }

        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = bg
            setPadding(24, 16, 24, 24)

            val header = TextView(context).apply {
                text = "DRIPCLIENT [ROOT]"
                setTextColor(Color.WHITE)
                textSize = 15f
                gravity = Gravity.CENTER
                setPadding(0, 8, 0, 12)
                setBackgroundColor(Color.parseColor("#A020F0"))
            }
            addView(header)

            addView(sectionLabel("MISC"))
            addView(menuCheckbox("Back Jump", espView.config.backJump) {
                espView.config.backJump = it
                syncMacroTrigger()
            })
            addView(menuCheckbox("Inverted Ice", espView.config.invertedIce) {
                espView.config.invertedIce = it
                syncMacroTrigger()
            })

            addView(sectionLabel("ESP"))
            addView(menuCheckbox("Esp Line", espView.config.espLine) { espView.config.espLine = it })
            addView(menuCheckbox("Esp Box", espView.config.espBox) { espView.config.espBox = it })
            addView(menuCheckbox("Esp Name", espView.config.espName) { espView.config.espName = it })
            addView(menuCheckbox("Esp Health", espView.config.espHealth) { espView.config.espHealth = it })
            addView(menuCheckbox("Esp Distance", espView.config.espDistance) { espView.config.espDistance = it })

            val colorLabel = TextView(context).apply {
                text = "Esp Color: 0"
                setTextColor(Color.WHITE)
                textSize = 12f
                setPadding(0, 10, 0, 2)
            }
            addView(colorLabel)
            addView(SeekBar(context).apply {
                max = 4
                progress = espView.config.colorIndex
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                        espView.config.colorIndex = p
                        colorLabel.text = "Esp Color: $p"
                    }
                    override fun onStartTrackingTouch(sb: SeekBar?) {}
                    override fun onStopTrackingTouch(sb: SeekBar?) {}
                })
            })

            val cfgLabel = TextView(context).apply {
                text = "Esp Config: 2.00"
                setTextColor(Color.WHITE)
                textSize = 12f
                setPadding(0, 8, 0, 2)
            }
            addView(cfgLabel)
            addView(SeekBar(context).apply {
                max = 30
                progress = 10
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                        val v = 1.0f + (p / 10f)
                        espView.config.strokeScale = v
                        cfgLabel.text = "Esp Config: %.2f".format(v)
                    }
                    override fun onStartTrackingTouch(sb: SeekBar?) {}
                    override fun onStopTrackingTouch(sb: SeekBar?) {}
                })
            })

            addView(Button(context).apply {
                text = "HIDE MENU"
                setTextColor(Color.WHITE)
                setBackgroundColor(Color.parseColor("#6A1B9A"))
                setOnClickListener { menuRoot.visibility = View.GONE }
            })
        }
    }

    private fun sectionLabel(title: String) = TextView(this).apply {
        text = title
        setTextColor(Color.parseColor("#D580FF"))
        textSize = 13f
        setPadding(0, 12, 0, 4)
    }

    private fun menuCheckbox(label: String, initial: Boolean, onToggle: (Boolean) -> Unit) =
        CheckBox(this).apply {
            text = label
            isChecked = initial
            setTextColor(Color.WHITE)
            textSize = 13f
            setOnCheckedChangeListener { _, isChecked -> onToggle(isChecked) }
        }

    private fun syncMacroTrigger() {
        val needMacro = espView.config.backJump || espView.config.invertedIce
        if (needMacro && macroBtn == null) {
            macroBtn = TextView(this).apply {
                text = "ICE/JMP"
                setTextColor(Color.WHITE)
                textSize = 11f
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    setColor(Color.argb(190, 160, 32, 240))
                    cornerRadius = 20f
                }
            }
            val p = WindowManager.LayoutParams(
                150, 90,
                overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.BOTTOM or Gravity.END
                x = 120
                y = 260
            }
            attachDrag(macroBtn!!, p) { executeRootMacro() }
            windowManager.addView(macroBtn, p)
        } else if (!needMacro && macroBtn != null) {
            windowManager.removeView(macroBtn)
            macroBtn = null
        }
    }

    private fun executeRootMacro() {
        // Sesuaikan koordinat X/Y dengan posisi tombol HUD Free Fire di HP kamu
        thread {
            val cmds = StringBuilder()
            if (espView.config.backJump) {
                cmds.append("input swipe 1400 540 1900 540 45; input tap 2180 620;")
            }
            if (espView.config.invertedIce) {
                cmds.append("input tap 350 860; input swipe 1400 540 1400 760 40; input tap 2050 840;")
            }
            if (cmds.isNotEmpty()) {
                try {
                    Runtime.getRuntime().exec(arrayOf("su", "-c", cmds.toString())).waitFor()
                } catch (_: Exception) {}
            }
        }
    }

    private fun attachDrag(view: View, params: WindowManager.LayoutParams, onClick: () -> Unit) {
        var initX = 0; var initY = 0
        var touchX = 0f; var touchY = 0f
        var moved = false
        view.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initX = params.x; initY = params.y
                    touchX = event.rawX; touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 8 || abs(dy) > 8) moved = true
                    params.x = initX + dx
                    params.y = initY + dy
                    windowManager.updateViewLayout(view, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) onClick()
                    true
                }
                else -> false
            }
        }
    }

    private fun startRootDaemon() {
        val dm = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(dm)
        val w = maxOf(dm.widthPixels, dm.heightPixels)
        val h = minOf(dm.widthPixels, dm.heightPixels)

        val daemonSrc = "${applicationInfo.nativeLibraryDir}/libffdaemon.so"
        val daemonDst = "/data/local/tmp/ffdaemon"

        thread {
            try {
                Runtime.getRuntime().exec(arrayOf("su", "-c", "pkill -f $daemonDst")).waitFor()
                val cmd = "cp -f '$daemonSrc' $daemonDst && chmod 755 $daemonDst && $daemonDst $targetPkg $w $h"
                daemonProcess = Runtime.getRuntime().exec(arrayOf("su", "-c", cmd))
            } catch (_: Exception) {}
        }
    }

    private fun startSocketReader() {
        thread {
            val packetSize = 4 + (64 * 61)
            val raw = ByteArray(packetSize)
            val nameBuf = ByteArray(32)

            while (running.get()) {
                try {
                    val socket = LocalSocket()
                    socket.connect(
                        LocalSocketAddress("ff_root_esp_sock", LocalSocketAddress.Namespace.ABSTRACT)
                    )
                    val input = DataInputStream(socket.inputStream)

                    while (running.get()) {
                        input.readFully(raw)
                        val bb = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
                        val count = bb.int.coerceIn(0, 64)
                        val list = ArrayList<EnemyEntity>(count)

                        for (i in 0 until count) {
                            val hx = bb.float
                            val hy = bb.float
                            val fx = bb.float
                            val fy = bb.float
                            val hp = bb.float
                            val maxHp = bb.float
                            val dist = bb.float
                            val valid = bb.get()
                            bb.get(nameBuf)

                            if (valid.toInt() == 1) {
                                val nullIdx = nameBuf.indexOf(0.toByte()).let { if (it < 0) 32 else it }
                                val name = String(nameBuf, 0, nullIdx, Charsets.UTF_8)
                                list.add(EnemyEntity(hx, hy, fx, fy, hp, maxHp, dist, name))
                            }
                        }
                        espView.updateEntities(list)
                    }
                    socket.close()
                } catch (_: Exception) {
                    espView.updateEntities(emptyList())
                    Thread.sleep(500)
                }
            }
        }
    }

    override fun onDestroy() {
        running.set(false)
        daemonProcess?.destroy()
        try { Runtime.getRuntime().exec(arrayOf("su", "-c", "pkill -f /data/local/tmp/ffdaemon")) } catch (_: Exception) {}
        try { windowManager.removeView(espView) } catch (_: Exception) {}
        try { windowManager.removeView(menuRoot) } catch (_: Exception) {}
        try { windowManager.removeView(bubbleBtn) } catch (_: Exception) {}
        macroBtn?.let { try { windowManager.removeView(it) } catch (_: Exception) {} }
        super.onDestroy()
    }
}
