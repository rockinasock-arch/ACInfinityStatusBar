package com.example.acinfinitystatusbar

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.core.graphics.drawable.IconCompat

object StatusIconGenerator {

    fun createTextIcon(text: String): IconCompat {
        val size = 96
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            textSize = when {
                text.length <= 2 -> 64f
                text.length == 3 -> 52f
                else -> 42f
            }
        }

        val fontMetrics = paint.fontMetrics
        val yOffset = (size / 2f) - ((fontMetrics.ascent + fontMetrics.descent) / 2f)

        canvas.drawText(text, size / 2f, yOffset, paint)
        return IconCompat.createWithBitmap(bitmap)
    }
}
