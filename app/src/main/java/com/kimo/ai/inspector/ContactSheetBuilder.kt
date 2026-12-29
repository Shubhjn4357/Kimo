package com.kimo.ai.inspector

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Stitches up to 12 sampled video frames into a compact 4×3 (360×640 portrait) numbered contact sheet
 * JPEG so Gemini can visually inspect temporal flow, subject framing, cuts, and lighting in 1 call.
 */
object ContactSheetBuilder {

    const val SHEET_WIDTH = 360
    const val SHEET_HEIGHT = 640
    const val COLUMNS = 4
    const val ROWS = 3
    const val MAX_CELLS = COLUMNS * ROWS

    data class SheetFrameInput(
        val index: Int,
        val timestampMs: Long,
        val bitmap: Bitmap,
        val isShotBoundary: Boolean = false
    )

    fun buildContactSheet(
        frames: List<SheetFrameInput>,
        outputFile: File? = null
    ): Bitmap {
        val sheet = Bitmap.createBitmap(SHEET_WIDTH, SHEET_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        canvas.drawColor(Color.parseColor("#0A0A0A"))

        val cellW = SHEET_WIDTH.toFloat() / COLUMNS
        val cellH = SHEET_HEIGHT.toFloat() / ROWS
        val pad = 3f

        val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = Color.parseColor("#C81912")
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 11f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }

        frames.take(MAX_CELLS).forEachIndexed { slot, item ->
            val col = slot % COLUMNS
            val row = slot / COLUMNS
            val left = col * cellW + pad
            val top = row * cellH + pad
            val right = (col + 1) * cellW - pad
            val bottom = (row + 1) * cellH - pad
            val dst = RectF(left, top, right, bottom)

            if (!item.bitmap.isRecycled) {
                val src = computeCenterCropRect(
                    srcW = item.bitmap.width,
                    srcH = item.bitmap.height,
                    targetAspect = (right - left) / (bottom - top).coerceAtLeast(1f)
                )
                canvas.drawBitmap(item.bitmap, src, dst, bitmapPaint)
            }

            if (item.isShotBoundary) {
                canvas.drawRect(dst, borderPaint)
            }

            val label = String.format(
                Locale.US,
                "#%d %.1fs",
                item.index,
                item.timestampMs / 1000f
            )
            val textW = textPaint.measureText(label)
            badgeBgPaint.color = if (item.isShotBoundary) {
                Color.argb(225, 200, 25, 18)
            } else {
                Color.argb(200, 10, 10, 10)
            }
            val badgeRect = RectF(left + 2f, top + 2f, left + textW + 10f, top + 18f)
            canvas.drawRoundRect(badgeRect, 3f, 3f, badgeBgPaint)
            canvas.drawText(label, left + 6f, top + 14f, textPaint)
        }

        if (outputFile != null) {
            outputFile.parentFile?.mkdirs()
            runCatching {
                FileOutputStream(outputFile).use { fos ->
                    sheet.compress(Bitmap.CompressFormat.JPEG, 86, fos)
                }
            }
        }
        return sheet
    }

    private fun computeCenterCropRect(srcW: Int, srcH: Int, targetAspect: Float): Rect {
        if (srcW <= 0 || srcH <= 0) return Rect(0, 0, 1, 1)
        val srcAspect = srcW.toFloat() / srcH.toFloat()
        return if (srcAspect > targetAspect) {
            val cropW = (srcH * targetAspect).roundToInt().coerceIn(1, srcW)
            val x0 = (srcW - cropW) / 2
            Rect(x0, 0, x0 + cropW, srcH)
        } else {
            val cropH = (srcW / targetAspect).roundToInt().coerceIn(1, srcH)
            val y0 = (srcH - cropH) / 2
            Rect(0, y0, srcW, y0 + cropH)
        }
    }
}
