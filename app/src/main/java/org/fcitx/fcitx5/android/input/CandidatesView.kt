/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2024-2025 Fcitx5 for Android Contributors
 */

package org.fcitx.fcitx5.android.input

import android.annotation.SuppressLint
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Typeface
import android.view.MotionEvent
import androidx.constraintlayout.widget.ConstraintLayout
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.ViewTreeObserver.OnGlobalLayoutListener
import android.view.ViewTreeObserver.OnPreDrawListener
import android.view.WindowInsets
import android.widget.TextView
import android.widget.LinearLayout
import android.view.Gravity
import androidx.annotation.Size
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.core.FcitxEvent
import org.fcitx.fcitx5.android.daemon.FcitxConnection
import org.fcitx.fcitx5.android.daemon.launchOnReady
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.data.theme.Theme
import org.fcitx.fcitx5.android.input.candidates.floating.PagedCandidatesUi
import org.fcitx.fcitx5.android.input.preedit.PreeditUi
import splitties.dimensions.dp
import splitties.views.dsl.constraintlayout.below
import splitties.views.dsl.constraintlayout.bottomOfParent
import splitties.views.dsl.constraintlayout.lParams
import splitties.views.dsl.constraintlayout.matchConstraints
import splitties.views.dsl.constraintlayout.startOfParent
import splitties.views.dsl.constraintlayout.topOfParent
import splitties.views.dsl.core.add
import splitties.views.dsl.core.withTheme
import splitties.views.dsl.core.wrapContent
import splitties.views.padding
import kotlin.math.roundToInt

@SuppressLint("ViewConstructor")
class CandidatesView(
    service: FcitxInputMethodService,
    fcitx: FcitxConnection,
    theme: Theme
) : BaseInputView(service, fcitx, theme) {

    private val ctx = context.withTheme(R.style.Theme_InputViewTheme)

    private val candidatesPrefs = AppPrefs.getInstance().candidates
    private val orientation by candidatesPrefs.orientation
    private val windowMinWidth by candidatesPrefs.windowMinWidth
    private val windowPadding by candidatesPrefs.windowPadding
    private val windowRadius by candidatesPrefs.windowRadius
    private val fontSize by candidatesPrefs.fontSize
    private val itemPaddingVertical by candidatesPrefs.itemPaddingVertical
    private val itemPaddingHorizontal by candidatesPrefs.itemPaddingHorizontal

    private val skinScale by candidatesPrefs.cuteSkinScale
    private val petScale by candidatesPrefs.cutePetScale
    private val keepIdleMascot by candidatesPrefs.cuteKeepIdleMascot
    private val scale get() = skinScale / 100f
    private fun scaledDp(value: Int) = dp((value * scale).roundToInt())
    private val mascot = MilkTeaMascotView(ctx).apply { id = View.generateViewId() }
    private lateinit var textColumn: LinearLayout
    private var editorActive = false
    private var idleMascot = false
    private val panelBand = GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM,
        intArrayOf(Color.rgb(255, 248, 234), Color.rgb(250, 222, 187))
    ).apply {
        cornerRadius = scaledDp(windowRadius.coerceAtLeast(26)).toFloat()
        setStroke(scaledDp(1).coerceAtLeast(1), Color.rgb(235, 184, 145))
    }

    private fun wordPill(radius: Int) = GradientDrawable().apply {
        setColor(Color.rgb(255, 250, 242))
        cornerRadius = scaledDp(radius).toFloat()
        setStroke(scaledDp(1).coerceAtLeast(1), Color.rgb(241, 205, 177))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (idleMascot) return
        val bandHeight = (candidatesUi.root.height + paddingBottom * 2).coerceAtLeast(scaledDp(42))
        panelBand.setBounds(0, (height - bandHeight).coerceAtLeast(0), width, height)
        panelBand.draw(canvas)
    }

    fun animatePhysicalKey(keyCode: Int) { mascot.pressKey(keyCode) }
    fun observeMascotPointer(event: MotionEvent) { mascot.observePointer(event) }

    private var inputPanel = FcitxEvent.InputPanelEvent.Data()
    private var paged = FcitxEvent.PagedCandidateEvent.Data.Empty

    /**
     * horizontal, bottom, top
     */
    private val anchorPosition = floatArrayOf(0f, 0f, 0f)
    private val parentSize = floatArrayOf(0f, 0f)

    private var shouldUpdatePosition = false

    /**
     * layout update may or may not cause [CandidatesView]'s size [onSizeChanged],
     * in either case, we should reposition it
     */
    private val layoutListener = OnGlobalLayoutListener {
        shouldUpdatePosition = true
    }

    /**
     * [CandidatesView]'s position is calculated based on it's size,
     * so we need to recalculate the position after layout,
     * and before any actual drawing to avoid flicker
     */
    private val preDrawListener = OnPreDrawListener {
        if (shouldUpdatePosition) {
            updatePosition()
        }
        true
    }

    private val touchEventReceiverWindow = TouchEventReceiverWindow(this)

    private val setupTextView: TextView.() -> Unit = {
        textSize = fontSize * scale
        setTextColor(Color.rgb(117, 72, 43))
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        val v = scaledDp(itemPaddingVertical)
        val h = scaledDp(itemPaddingHorizontal)
        setPadding(h, v, h, v)
    }

    private val preeditUi = PreeditUi(ctx, theme, setupTextView)

    private val candidatesUi = PagedCandidatesUi(
        ctx, theme, setupTextView,
        onCandidateClick = { index -> fcitx.launchOnReady { it.select(index) } },
        onCandidateAction = { index, text, view -> showCandidateActionMenu(index, text, view) },
        onPrevPage = { fcitx.launchOnReady { it.offsetCandidatePage(-1) } },
        onNextPage = { fcitx.launchOnReady { it.offsetCandidatePage(1) } }
    )

    override fun onStartHandleFcitxEvent() {
        val inputPanelData = fcitx.runImmediately { inputPanelCached }
        handleFcitxEvent(FcitxEvent.InputPanelEvent(inputPanelData))
    }

    override fun handleFcitxEvent(it: FcitxEvent<*>) {
        when (it) {
            is FcitxEvent.InputPanelEvent -> {
                inputPanel = it.data
                updateUi()
            }
            is FcitxEvent.PagedCandidateEvent -> {
                paged = it.data
                updateUi()
            }
            else -> {}
        }
    }

    private fun evaluateVisibility(): Boolean {
        return inputPanel.preedit.isNotEmpty() ||
                paged.candidates.isNotEmpty() ||
                inputPanel.auxUp.isNotEmpty() ||
                inputPanel.auxDown.isNotEmpty()
    }

    fun setEditorActive(active: Boolean) {
        editorActive = active
        updateUi()
    }

    private fun updateUi() {
        preeditUi.update(inputPanel)
        preeditUi.root.visibility = if (preeditUi.visible) VISIBLE else GONE
        candidatesUi.update(paged, orientation)
        val hasWords = evaluateVisibility()
        idleMascot = editorActive && !hasWords && keepIdleMascot
        textColumn.visibility = if (idleMascot) GONE else VISIBLE
        invalidate()
        if (editorActive && (hasWords || idleMascot)) {
            visibility = VISIBLE
            shouldUpdatePosition = true
            requestLayout()
        } else {
            visibility = INVISIBLE
        }
    }

    private var bottomInsets = 0

    private fun updatePosition() {
        if (visibility != VISIBLE) {
            // skip unnecessary updates
            return
        }
        val (parentWidth, parentHeight) = parentSize
        if (!parentWidth.isFinite() || !parentHeight.isFinite() || parentWidth <= 0 || parentHeight <= 0) {
            // panic, bail
            translationX = 0f
            translationY = 0f
            return
        }
        val (rawHorizontal, rawBottom, rawTop) = anchorPosition
        val horizontal = if (rawHorizontal.isFinite()) rawHorizontal else 0f
        val bottom = if (rawBottom.isFinite()) rawBottom else parentHeight
        val top = if (rawTop.isFinite()) rawTop else bottom
        val w: Int = width
        val h: Int = height
        if (w <= 0 || h <= 0) return
        val selfWidth = w.toFloat()
        val selfHeight = h.toFloat()
        val tX: Float = if (layoutDirection == LAYOUT_DIRECTION_RTL) {
            val rtlOffset = parentWidth - horizontal
            if (rtlOffset + selfWidth > parentWidth) selfWidth - parentWidth else -rtlOffset
        } else {
            if (horizontal + selfWidth > parentWidth) parentWidth - selfWidth else horizontal
        }
        val bottomLimit = parentHeight - bottomInsets
        if (idleMascot) {
            // Compact idle mascot stays away from the text, at the lower right of the editor.
            translationX = if (layoutDirection == LAYOUT_DIRECTION_RTL) 0f else (parentWidth - selfWidth - scaledDp(12)).coerceAtLeast(0f)
            translationY = (bottomLimit - selfHeight - scaledDp(12)).coerceAtLeast(0f)
            touchEventReceiverWindow.showAt(translationX.roundToInt(), translationY.roundToInt(), w, h)
            shouldUpdatePosition = false
            return
        }
        val bottomSpace = bottomLimit - bottom
        // move CandidatesView above cursor anchor, only when
        val tY: Float = if (
            bottom + selfHeight > bottomLimit   // bottom space is not enough
            && top > bottomSpace                // top space is larger than bottom
        ) top - selfHeight else bottom
        translationX = if (layoutDirection == LAYOUT_DIRECTION_RTL) tX else tX.coerceAtLeast(0f)
        translationY = tY.coerceIn(0f, (bottomLimit - selfHeight).coerceAtLeast(0f))
        // update touchEventReceiverWindow's position after CandidatesView's
        touchEventReceiverWindow.showAt(translationX.roundToInt(), translationY.roundToInt(), w, h)
        shouldUpdatePosition = false
    }

    fun updateCursorAnchor(@Size(4) anchor: FloatArray, @Size(2) parent: FloatArray) {
        val (horizontal, bottom, _, top) = anchor
        val (parentWidth, parentHeight) = parent
        anchorPosition[0] = horizontal
        anchorPosition[1] = bottom
        anchorPosition[2] = top
        parentSize[0] = parentWidth
        parentSize[1] = parentHeight
        updatePosition()
    }

    /**
     * Anchor candidates view to bottom-left corner, takes navbar bottom insets into consideration.
     * Should only be used when [CursorAnchorInfo][android.view.inputmethod.CursorAnchorInfo] is invalid
     */
    fun updateCursorAnchor(@Size(2) parent: FloatArray) {
        val (parentWidth, parentHeight) = parent
        val bottom = parentHeight - bottomInsets
        anchorPosition[0] = 0f
        anchorPosition[1] = bottom
        anchorPosition[2] = bottom
        parentSize[0] = parentWidth
        parentSize[1] = parentHeight
        updatePosition()
    }

    init {
        // invisible by default
        visibility = INVISIBLE

        minWidth = scaledDp(windowMinWidth)
        padding = scaledDp(windowPadding.coerceAtLeast(6))
        // The puppy sits above the bottom pill, like the approved V0.9 design.
        setWillNotDraw(false)
        clipToOutline = false
        preeditUi.root.background = wordPill(14)
        candidatesUi.root.background = wordPill(22)
        candidatesUi.root.setPadding(scaledDp(3), scaledDp(2), scaledDp(3), scaledDp(2))
        val petFactor = scale * petScale / 100f
        val availableDp = context.resources.configuration.screenWidthDp.coerceAtLeast(160)
        val petWidth = (150 * petFactor).roundToInt().coerceAtMost((availableDp * 0.38f).roundToInt())
        val petHeight = (petWidth * 104f / 150f).roundToInt()
        val textWidth = (475 * scale).roundToInt()
            .coerceAtMost((availableDp - petWidth - 36).coerceAtLeast(64))
        // Measure the text and artwork as separate children, avoiding a wrap-content
        // dependency cycle between the candidate list and the mascot.
        textColumn = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            addView(preeditUi.root, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = scaledDp(3)
                marginStart = scaledDp(8)
            })
            addView(candidatesUi.root, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            addView(textColumn, LinearLayout.LayoutParams(dp(textWidth), ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(mascot, LinearLayout.LayoutParams(dp(petWidth), dp(petHeight)).apply {
                marginStart = scaledDp(4)
            })
        }
        add(row, lParams(wrapContent, wrapContent) {
            topOfParent()
            startOfParent()
            bottomOfParent()
        })

        isFocusable = false
        layoutParams = ViewGroup.LayoutParams(wrapContent, wrapContent)
    }

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            bottomInsets = getNavBarBottomInset(insets)
        }
        return insets
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        viewTreeObserver.addOnGlobalLayoutListener(layoutListener)
        viewTreeObserver.addOnPreDrawListener(preDrawListener)
    }

    override fun setVisibility(visibility: Int) {
        if (visibility != VISIBLE) {
            touchEventReceiverWindow.dismiss()
        }
        super.setVisibility(visibility)
    }

    override fun onDetachedFromWindow() {
        viewTreeObserver.removeOnPreDrawListener(preDrawListener)
        viewTreeObserver.removeOnGlobalLayoutListener(layoutListener)
        touchEventReceiverWindow.dismiss()
        super.onDetachedFromWindow()
    }
}
