package com.speed.flotante

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.view.View

/** Círculo con un número; todo se escala con el tamaño de la vista. */
class BubbleView(context: Context, private val isLimit: Boolean) : View(context) {

    var text = "–"
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }

    override fun onDraw(canvas: Canvas) {
        val r = width / 2f
        paint.color = if (isLimit) Color.rgb(200, 16, 30) else Color.WHITE
        canvas.drawCircle(r, r, r, paint)
        paint.color = if (isLimit) Color.WHITE else Color.rgb(25, 25, 25)
        canvas.drawCircle(r, r, r * if (isLimit) 0.8f else 0.94f, paint)
        paint.color = if (isLimit) Color.BLACK else Color.WHITE
        paint.textSize = r * if (text.length > 2) 0.8f else 1f
        canvas.drawText(text, r, r - (paint.ascent() + paint.descent()) / 2, paint)
    }
}
