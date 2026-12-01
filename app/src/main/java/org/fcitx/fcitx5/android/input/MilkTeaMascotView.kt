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
import androidx.core.graphics.PathParser
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import org.fcitx.fcitx5.android.R
import kotlin.math.min

/** Visual effects only: no input text is collected, stored or transmitted. */
class MilkTeaMascotView(context: Context) : View(context) {
    private val bitmap = requireNotNull(BitmapFactory.decodeResource(resources, R.drawable.milk_tea_puppy_art))
    private val motionBitmap = requireNotNull(BitmapFactory.decodeResource(resources, R.drawable.milk_tea_keyboard_motion))
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    // Geometry and raster artwork are taken directly from the approved V0.9 preview.
    private val keyRects = mapOf(
        KeyEvent.KEYCODE_Q to RectF(266f, 216f, 290f, 228f),
        KeyEvent.KEYCODE_W to RectF(237f, 219f, 261f, 231f),
        KeyEvent.KEYCODE_E to RectF(237f, 219f, 261f, 231f),
        KeyEvent.KEYCODE_R to RectF(205f, 221f, 229f, 233f),
        KeyEvent.KEYCODE_T to RectF(173f, 222f, 197f, 234f),
        KeyEvent.KEYCODE_Y to RectF(173f, 222f, 197f, 234f),
        KeyEvent.KEYCODE_U to RectF(141f, 222f, 165f, 234f),
        KeyEvent.KEYCODE_I to RectF(110f, 220f, 134f, 232f),
        KeyEvent.KEYCODE_O to RectF(110f, 220f, 134f, 232f),
        KeyEvent.KEYCODE_P to RectF(81f, 217f, 105f, 229f),
        KeyEvent.KEYCODE_A to RectF(263f, 203f, 287f, 215f),
        KeyEvent.KEYCODE_S to RectF(232f, 204f, 256f, 216f),
        KeyEvent.KEYCODE_D to RectF(200f, 205f, 224f, 217f),
        KeyEvent.KEYCODE_F to RectF(200f, 205f, 224f, 217f),
        KeyEvent.KEYCODE_G to RectF(173f, 206f, 197f, 218f),
        KeyEvent.KEYCODE_H to RectF(146f, 205f, 170f, 217f),
        KeyEvent.KEYCODE_J to RectF(146f, 205f, 170f, 217f),
        KeyEvent.KEYCODE_K to RectF(118f, 204f, 142f, 216f),
        KeyEvent.KEYCODE_L to RectF(89f, 202f, 113f, 214f),
        KeyEvent.KEYCODE_Z to RectF(253f, 190f, 277f, 202f),
        KeyEvent.KEYCODE_X to RectF(224f, 190f, 248f, 202f),
        KeyEvent.KEYCODE_C to RectF(197f, 190f, 221f, 202f),
        KeyEvent.KEYCODE_V to RectF(173f, 190f, 197f, 202f),
        KeyEvent.KEYCODE_B to RectF(151f, 190f, 175f, 202f),
        KeyEvent.KEYCODE_N to RectF(125f, 190f, 149f, 202f),
        KeyEvent.KEYCODE_M to RectF(100f, 190f, 124f, 202f),
        KeyEvent.KEYCODE_SPACE to RectF(168f, 190f, 202f, 201f)
    )
    private val headPath = requireNotNull(PathParser.createPathFromPathData("M52 124 Q51 103 72 94 L83 86 Q96 54 132 46 Q142 35 156 35 Q173 22 191 32 Q205 26 218 31 Q230 15 244 28 L252 38 Q267 39 282 49 Q303 62 313 94 Q342 103 341 129 Q342 139 334 147 Q332 168 308 171 Q290 176 273 163 L262 169 Q244 160 232 168 L221 183 Q187 190 157 183 L152 173 Q134 158 119 165 L105 174 Q96 165 91 165 Q77 171 67 164 Q52 158 56 143 Q49 135 52 124Z"))
    private val keyboardPath = requireNotNull(PathParser.createPathFromPathData("M99 184 Q72 187 61 211 Q49 235 57 253 Q65 271 100 277 Q143 283 187 282 Q253 283 291 271 Q314 264 315 244 Q315 219 301 202 Q288 187 269 184Z"))
    private val leftPawPath = requireNotNull(PathParser.createPathFromPathData("M103 183 Q107 166 121 164 Q140 159 151 173 Q161 183 155 195 Q151 202 143 200 Q136 207 129 201 Q122 206 116 201 Q104 201 103 190Z"))
    private val rightPawPath = requireNotNull(PathParser.createPathFromPathData("M220 182 Q225 166 239 165 Q254 161 267 171 Q277 182 273 194 Q270 201 260 200 Q254 207 247 202 Q239 207 233 201 Q221 200 220 189Z"))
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
        val mapped = when (code) {
            in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 ->
                KeyEvent.KEYCODE_A + ("PQWERTYUIO"[code - KeyEvent.KEYCODE_0] - 'A')
            KeyEvent.KEYCODE_DEL -> KeyEvent.KEYCODE_P
            KeyEvent.KEYCODE_ENTER -> KeyEvent.KEYCODE_L
            else -> code
        }
        val rect = keyRects[mapped] ?: return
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
        val pixelScale = resources.displayMetrics.density.coerceAtLeast(1f)
        mouseX = (mouseX + (x - (lastX ?: x)) / pixelScale * 0.65f).coerceIn(-12f, 12f)
        mouseY = (mouseY + (y - (lastY ?: y)) / pixelScale * 0.65f).coerceIn(-8f, 8f)
        lastX = x
        lastY = y
        mouseButtons = if (action == MotionEvent.ACTION_UP) 0 else event.buttonState
        removeCallbacks(resetMouse)
        postDelayed(resetMouse, 600L)
        invalidate()
    }

    private fun fill(canvas: Canvas, rect: RectF, radius: Float, color: Int) {
        paint.style = Paint.Style.FILL
        paint.color = color
        canvas.drawRoundRect(rect, radius, radius, paint)
    }

    private fun drawClippedArt(canvas: Canvas, path: Path, art: android.graphics.Bitmap, dx: Float = 0f, dy: Float = 0f) {
        canvas.save()
        canvas.translate(dx, dy)
        canvas.clipPath(path)
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        canvas.drawBitmap(art, null, RectF(0f, 0f, 440f, 300f), paint)
        canvas.restore()
    }

    private fun drawStar(canvas: Canvas, x: Float, y: Float, r: Float) {
        val star = Path().apply {
            moveTo(x, y - r); lineTo(x + r * .30f, y - r * .30f)
            lineTo(x + r, y); lineTo(x + r * .30f, y + r * .30f)
            lineTo(x, y + r); lineTo(x - r * .30f, y + r * .30f)
            lineTo(x - r, y); lineTo(x - r * .30f, y - r * .30f); close()
        }
        paint.style = Paint.Style.FILL
        paint.color = Color.rgb(255, 219, 151)
        canvas.drawPath(star, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = .8f
        paint.color = Color.rgb(223, 151, 78)
        canvas.drawPath(star, paint)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val scale = min(width / 210f, height / 150f)
        if (scale <= 0f) return
        canvas.save()
        canvas.translate((width - 210f * scale) / 2f, (height - 150f * scale) / 2f)
        canvas.scale(scale, scale)
        val key = activeKey
        val bob = if (key != null) -1f else 0f
        // Render the original approved image crops at their exact preview coordinates.
        canvas.save()
        canvas.translate(-5f, -2f + bob)
        canvas.scale(.51f, .51f)
        drawClippedArt(canvas, headPath, bitmap)
        drawClippedArt(canvas, keyboardPath, if (key != null) motionBitmap else bitmap)
        key?.let {
            fill(canvas, it, 5f, 0xCFFFF0AD.toInt())
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.6f
            paint.color = Color.rgb(224, 127, 74)
            canvas.drawRoundRect(it, 5f, 5f, paint)
        }
        val left = key != null && key.centerX() < 185f
        val right = key != null && !left
        val leftDx = if (left) (key!!.centerX() - 130f).coerceIn(-53f, 50f) * .8f else 0f
        val rightDx = if (right) (key!!.centerX() - 247f).coerceIn(-55f, 48f) * .8f else 0f
        val leftDy = if (left) (key!!.centerY() - 182f).coerceIn(0f, 48f) * .75f else 0f
        val rightDy = if (right) (key!!.centerY() - 182f).coerceIn(0f, 48f) * .75f else 0f
        drawClippedArt(canvas, leftPawPath, bitmap, leftDx, leftDy)
        drawClippedArt(canvas, rightPawPath, bitmap, rightDx, rightDy)
        canvas.restore()

        drawStar(canvas, 13f, 30f, 8f)
        drawStar(canvas, 12f, 59f, 5f)
        drawStar(canvas, 194f, 28f, 8f)
        drawStar(canvas, 189f, 51f, 5f)

        // Mouse at the right, rounded shell, both buttons face the puppy (180 degrees).
        canvas.save()
        canvas.translate(mouseX, mouseY)
        val mouse = RectF(167f, 99f, 195f, 139f)
        val clip = Path().apply { addRoundRect(mouse, 14f, 14f, Path.Direction.CW) }
        fill(canvas, mouse, 14f, Color.rgb(246, 214, 177))
        canvas.save()
        canvas.clipPath(clip)
        fill(canvas, RectF(167f, 121f, 181f, 139f), 0f,
            if ((mouseButtons and MotionEvent.BUTTON_SECONDARY) != 0) Color.rgb(245, 155, 132) else Color.rgb(255, 247, 233))
        fill(canvas, RectF(181f, 121f, 195f, 139f), 0f,
            if ((mouseButtons and MotionEvent.BUTTON_PRIMARY) != 0) Color.rgb(245, 155, 132) else Color.rgb(255, 247, 233))
        canvas.restore()
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.color = Color.rgb(116, 69, 38)
        canvas.drawRoundRect(mouse, 14f, 14f, paint)
        canvas.drawLine(168f, 121f, 194f, 121f, paint)
        canvas.drawLine(181f, 121f, 181f, 138f, paint)
        fill(canvas, RectF(179f, 123f, 183f, 130f), 2f, Color.rgb(193, 144, 107))
        paint.color = Color.rgb(218, 150, 136)
        canvas.drawOval(RectF(177f, 109f, 185f, 115f), paint)
        for (i in 0..2) canvas.drawCircle(177f + i * 4f, 106f, 1.5f, paint)
        if (mouseButtons != 0 || mouseX != 0f || mouseY != 0f) {
            val paw = RectF(160f, 114f, 182f, 135f)
            fill(canvas, paw, 10f, Color.rgb(255, 249, 239))
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.5f
            paint.color = Color.rgb(116, 69, 38)
            canvas.drawRoundRect(paw, 10f, 10f, paint)
        }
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
