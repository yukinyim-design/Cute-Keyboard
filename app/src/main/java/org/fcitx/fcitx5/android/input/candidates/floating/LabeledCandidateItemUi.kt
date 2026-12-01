/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2024 Fcitx5 for Android Contributors
 */

package org.fcitx.fcitx5.android.input.candidates.floating

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.style.TypefaceSpan
import android.widget.TextView
import androidx.core.text.buildSpannedString
import androidx.core.text.color
import org.fcitx.fcitx5.android.core.CandidateWord
import org.fcitx.fcitx5.android.data.theme.Theme
import splitties.views.dsl.core.Ui
import splitties.views.dsl.core.textView

class LabeledCandidateItemUi(
    override val ctx: Context,
    val theme: Theme,
    setupTextView: TextView.() -> Unit
) : Ui {

    override val root = textView {
        setupTextView(this)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    fun update(candidate: CandidateWord, active: Boolean) {
        val labelFg = Color.rgb(156, 101, 67)
        val fg = Color.rgb(113, 68, 42)
        val altFg = Color.rgb(147, 103, 75)
        root.text = buildSpannedString {
            color(labelFg) {
                val start = length
                append(candidate.label)
                if (length > start) {
                    setSpan(TypefaceSpan("sans-serif-medium"), start, length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
            }
            color(fg) {
                append(candidate.text)
            }
            if (candidate.comment.isNotBlank()) {
                if (candidate.spaceBetweenComment) {
                    append(" ")
                }
                color(altFg) {
                    append(candidate.comment)
                }
            }
        }
        val bg = if (active) Color.rgb(250, 213, 193) else Color.TRANSPARENT
        root.background = GradientDrawable().apply {
            setColor(bg)
            cornerRadius = 10f * ctx.resources.displayMetrics.density
        }
    }
}
