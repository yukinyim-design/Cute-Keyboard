/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * Milk tea mascot: local artwork and transient visual feedback only.
 */
package org.fcitx.fcitx5.android.input

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import org.fcitx.fcitx5.android.R
import kotlin.math.min

/** Visual effects only: no input text is collected, stored or transmitted. */
class MilkTeaMascotView(context: Context) : View(context) {
    private val bitmap = BitmapFactory.decodeResource(resources, R.drawable.milk_tea_puppy)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val keyRows = listOf("QWERTYUIOP", "ASDFGHJKL", "ZXCVBNM")
    private var activeKey: RectF? = null
    private var mouseX = 0f
    private var mouseY = 0f
    private var mouseButtons = 0
    private var lastX: Float? = null
    private var lastY: Float? = null
    private val resetKey = Runnable { activeKey = null; invalidate() }
    private val resetMouse = Runnable { mouseX = 0f; mouseY = 0f; mouseButtons = 0; lastX = null; lastY = null; invalidate() }

    init {
        isFocusable = false
        isClickable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun pressKey(code: Int) {
        val char = when (code) {
            in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z -> ('A'.code + code - KeyEvent.KEYCODE_A).toChar()
            in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> "PQWERTYUIO"[code - KeyEvent.KEYCODE_0]
            else -> null
        }
        var rect: RectF? = null
        if (char != null) {
            for ((row, letters) in keyRows.withIndex()) {
                val index = letters.indexOf(char)
                if (index >= 0) {
                    // The miniature keyboard is facing the puppy, so the columns are reversed.
                    val x = 104f - index * 8.0f - row * 2.5f
                    val y = 85f - row * 6.4f
                    rect = RectF(x - 4.5f, y - 3.2f, x + 4.5f, y + 3.2f)
                    break
                }
            }
        }
        if (code == KeyEvent.KEYCODE_SPACE) rect = RectF(56f, 70f, 81f, 75f)
        if (code == KeyEvent.KEYCODE_DEL || code == KeyEvent.KEYCODE_ENTER) rect = RectF(24f, 80f, 35f, 87f)
        if (rect == null) return
        activeKey = rect
        removeCallbacks(resetKey)
        postDelayed(resetKey, 140L)
        invalidate()
    }

    /** Only mouse events delivered to the existing candidate window are available. */
    fun observePointer(event: MotionEvent) {
        if (!event.isFromSource(InputDevice.SOURCE_MOUSE)) return
        val action = event.actionMasked
        if (action == MotionEvent.ACTION_HOVER_EXIT || action == MotionEvent.ACTION_CANCEL) {
            resetMouse.run()
            return
        }
        val x = event.x
        val y = event.y
        mouseX = ((x - (lastX ?: x)) * 0.12f).coerceIn(-4f, 4f)
        mouseY = ((y - (lastY ?: y)) * 0.12f).coerceIn(-3f, 3f)
        lastX = x
        lastY = y
        mouseButtons = if (action == MotionEvent.ACTION_UP) 0 else event.buttonState
        removeCallbacks(resetMouse)
        postDelayed(resetMouse, 180L)
        invalidate()
    }

    private fun fill(canvas: Canvas, rect: RectF, radius: Float, color: Int) {
        paint.style = Paint.Style.FILL
        paint.color = color
        canvas.drawRoundRect(rect, radius, radius, paint)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val scale = min(width / 164f, height / 114f)
        if (scale <= 0f) return
        canvas.save()
        canvas.translate((width - 164f * scale) / 2f, (height - 114f * scale) / 2f)
        canvas.scale(scale, scale)
        val bob = if (activeKey != null) -1.5f else 0f
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        if (bitmap != null) {
            canvas.drawBitmap(bitmap, null, RectF(0f, bob, 134f, 114f + bob), paint)
        } else {
            paint.textSize = 48f
            canvas.drawText("🐶", 30f, 65f + bob, paint)
            fill(canvas, RectF(18f, 70f, 122f, 99f), 10f, Color.rgb(246, 214, 177))
        }
        activeKey?.let { key ->
            val r = RectF(key)
            r.offset(0f, bob)
            fill(canvas, r, 3f, 0xCFFF9A72.toInt())
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 0.8f
            paint.color = Color.rgb(196, 102, 60)
            canvas.drawRoundRect(r, 3f, 3f, paint)
        }
        // Rounded mouse, on the right side, rotated 180 degrees from the viewer.
        canvas.save()
        canvas.translate(mouseX, mouseY)
        val mouse = RectF(137f, 76f, 160f, 107f)
        val clip = Path().apply { addRoundRect(mouse, 11.5f, 11.5f, Path.Direction.CW) }
        fill(canvas, mouse, 11.5f, Color.rgb(246, 214, 177))
        canvas.save()
        canvas.clipPath(clip)
        fill(canvas, RectF(137f, 91f, 148.5f, 107f), 0f,
            if ((mouseButtons and MotionEvent.BUTTON_SECONDARY) != 0) Color.rgb(245, 155, 132) else Color.rgb(255, 247, 233))
        fill(canvas, RectF(148.5f, 91f, 160f, 107f), 0f,
            if ((mouseButtons and MotionEvent.BUTTON_PRIMARY) != 0) Color.rgb(245, 155, 132) else Color.rgb(255, 247, 233))
        canvas.restore()
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.5f
        paint.color = Color.rgb(116, 69, 38)
        canvas.drawRoundRect(mouse, 11.5f, 11.5f, paint)
        canvas.drawLine(138f, 91f, 159f, 91f, paint)
        canvas.drawLine(148.5f, 91f, 148.5f, 106f, paint)
        fill(canvas, RectF(146.5f, 93f, 150.5f, 98f), 2f, Color.rgb(193, 144, 107))
        paint.color = Color.rgb(218, 150, 136)
        canvas.drawOval(RectF(145f, 84f, 152f, 89f), paint)
        for (i in 0..2) canvas.drawCircle(144.5f + i * 3.8f, 82f, 1.4f, paint)
        canvas.restore()
        canvas.restore()
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(resetKey)
        removeCallbacks(resetMouse)
        activeKey = null
        mouseButtons = 0
        super.onDetachedFromWindow()
    }
}
