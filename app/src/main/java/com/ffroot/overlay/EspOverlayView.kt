package com.ffroot.overlay

import android.content.Context
import android.graphics.*
import android.view.View
import kotlin.math.abs
import kotlin.math.max

data class EspConfig(
    var espLine: Boolean = true,
    var espBox: Boolean = true,
    var espName: Boolean = true,
    var espHealth: Boolean = true,
    var espDistance: Boolean = true,
    var backJump: Boolean = false,
    var invertedIce: Boolean = false,
    var colorIndex: Int = 0,
    var strokeScale: Float = 2.0f
)

data class EnemyEntity(
    val headX: Float,
    val headY: Float,
    val footX: Float,
    val footY: Float,
    val hp: Float,
    val maxHp: Float,
    val distance: Float,
    val name: String
)

class EspOverlayView(context: Context) : View(context) {

    val config = EspConfig()

    @Volatile
    private var enemies: List<EnemyEntity> = emptyList()

    private val palette = intArrayOf(
        Color.parseColor("#C832FF"), // 0: Ungu DRIPCLIENT
        Color.parseColor("#FF2E4C"), // 1: Merah
        Color.parseColor("#00E5FF"), // 2: Cyan
        Color.parseColor("#39FF14"), // 3: Hijau Neon
        Color.parseColor("#FFD600")  // 4: Kuning
    )

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val hpBgPaint = Paint().apply {
        color = Color.argb(180, 20, 20, 20)
        style = Paint.Style.FILL
    }
    private val hpFillPaint = Paint().apply {
        style = Paint.Style.FILL
    }
    private val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val nameBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(150, 15, 15, 20)
        style = Paint.Style.FILL
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }

    fun updateEntities(list: List<EnemyEntity>) {
        enemies = list
        postInvalidateOnAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val list = enemies
        if (list.isEmpty()) return

        val mainColor = palette[config.colorIndex.coerceIn(0, palette.lastIndex)]
        val strokeW = max(1.5f, config.strokeScale * 1.4f)

        linePaint.color = mainColor
        linePaint.strokeWidth = strokeW * 0.8f
        boxPaint.color = mainColor
        boxPaint.strokeWidth = strokeW
        badgeBgPaint.color = mainColor
        textPaint.textSize = 24f + (config.strokeScale * 2f)

        val topCenterX = width / 2f

        for (e in list) {
            val boxHeight = max(20f, abs(e.footY - e.headY))
            val boxWidth = boxHeight * 0.52f
            val left = e.headX - boxWidth / 2f
            val right = e.headX + boxWidth / 2f
            val top = e.headY
            val bottom = e.footY

            if (config.espLine) {
                canvas.drawLine(topCenterX, 0f, e.headX, top, linePaint)
            }

            if (config.espBox) {
                canvas.drawRect(left, top, right, bottom, boxPaint)
            }

            if (config.espHealth) {
                val hpRatio = (e.hp / max(1f, e.maxHp)).coerceIn(0f, 1f)
                val barWidth = 6f
                val barLeft = right + 5f
                val barRight = barLeft + barWidth
                canvas.drawRect(barLeft, top, barRight, bottom, hpBgPaint)

                val filledTop = bottom - (boxHeight * hpRatio)
                hpFillPaint.color = when {
                    hpRatio > 0.6f -> Color.parseColor("#2BFF55")
                    hpRatio > 0.3f -> Color.parseColor("#FFC400")
                    else -> Color.parseColor("#FF2E2E")
                }
                canvas.drawRect(barLeft, filledTop, barRight, bottom, hpFillPaint)
            }

            if (config.espName || config.espDistance) {
                val distText = "${e.distance.toInt()}"
                val nameText = if (e.name.isNotBlank()) e.name else "Enemy"
                val labelY = top - 12f

                val distW = if (config.espDistance) textPaint.measureText(distText) + 14f else 0f
                val nameW = if (config.espName) textPaint.measureText(nameText) + 16f else 0f
                val totalW = distW + nameW
                val startX = e.headX - totalW / 2f
                val bgTop = labelY - textPaint.textSize
                val bgBottom = labelY + 6f

                var cursorX = startX
                if (config.espDistance) {
                    canvas.drawRect(cursorX, bgTop, cursorX + distW, bgBottom, badgeBgPaint)
                    canvas.drawText(distText, cursorX + 7f, labelY, textPaint)
                    cursorX += distW
                }
                if (config.espName) {
                    canvas.drawRect(cursorX, bgTop, cursorX + nameW, bgBottom, nameBgPaint)
                    canvas.drawText(nameText, cursorX + 8f, labelY, textPaint)
                }
            }
        }
    }
}
