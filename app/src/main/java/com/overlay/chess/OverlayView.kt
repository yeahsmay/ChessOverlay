package com.overlay.chess

import android.content.Context
import android.graphics.*
import android.view.View

class OverlayView(ctx: Context) : View(ctx) {
    private val paints = listOf(
        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#00E5FF"); strokeWidth = 18f; style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND },
        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FFC400"); strokeWidth = 14f; style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND },
        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FF4081"); strokeWidth = 12f; style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    )
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textSize = 32f; isFakeBoldText = true
        setShadowLayer(4f, 0f, 0f, Color.BLACK)
    }
    private val debugPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.GREEN; textSize = 40f; isFakeBoldText = true
        setShadowLayer(4f, 0f, 0f, Color.BLACK)
    }

    var boardX = 0f; var boardY = 0f; var cellSize = 0f
    var moves: List<String> = emptyList()
    var labels: List<String> = emptyList()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawText("OVERLAY ACTIVE", 50f, 100f, debugPaint)
        if (cellSize <= 0f) return

        moves.forEachIndexed { i, mv ->
            if (i >= paints.size || mv.length < 4) return@forEachIndexed
            drawArrow(canvas, mv, paints[i])
        }
        labels.forEachIndexed { i, txt ->
            if (i >= moves.size || moves[i].length < 4) return@forEachIndexed
            val tx = boardX + (moves[i][2] - 'a') * cellSize + cellSize / 2
            val ty = boardY + (8 - (moves[i][3] - '0')) * cellSize
            canvas.drawText(txt, tx - 30f, ty - 8f, textPaint)
        }
    }

    private fun drawArrow(canvas: Canvas, move: String, paint: Paint) {
        val fx = boardX + (move[0] - 'a') * cellSize + cellSize / 2
        val fy = boardY + (8 - (move[1] - '0')) * cellSize + cellSize / 2
        val tx = boardX + (move[2] - 'a') * cellSize + cellSize / 2
        val ty = boardY + (8 - (move[3] - '0')) * cellSize + cellSize / 2

        canvas.drawLine(fx, fy, tx, ty, paint)
        val ang = Math.atan2((ty - fy).toDouble(), (tx - fx).toDouble())
        val hx = tx - (cellSize * 0.5 * Math.cos(ang)).toFloat()
        val hy = ty - (cellSize * 0.5 * Math.sin(ang)).toFloat()
        val head = Paint(paint).apply { style = Paint.Style.FILL }
        val path = Path().apply {
            moveTo(tx, ty)
            lineTo(hx - (cellSize * 0.2 * Math.sin(ang)).toFloat(), hy + (cellSize * 0.2 * Math.cos(ang)).toFloat())
            lineTo(hx + (cellSize * 0.2 * Math.sin(ang)).toFloat(), hy - (cellSize * 0.2 * Math.cos(ang)).toFloat())
            close()
        }
        canvas.drawPath(path, head)
    }
}
