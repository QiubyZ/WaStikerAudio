package com.qiubyz.wastikeraudio

import android.content.Context
import android.graphics.Typeface
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.android.material.button.MaterialButton
import kotlin.math.roundToInt

/** Tiny helpers so the screens can be built in code without XML layouts. */
object Ui {
    fun dp(ctx: Context, v: Int): Int = (v * ctx.resources.displayMetrics.density).roundToInt()

    fun page(ctx: Context): Pair<ScrollView, LinearLayout> {
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            val p = dp(ctx, 16)
            setPadding(p, p, p, p)
        }
        val scroll = ScrollView(ctx).apply { addView(root) }
        return scroll to root
    }

    fun label(ctx: Context, text: CharSequence, sp: Float = 15f, bold: Boolean = false): TextView =
        TextView(ctx).apply {
            this.text = text
            textSize = sp
            if (bold) setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(ctx, 6), 0, dp(ctx, 6))
        }

    fun button(ctx: Context, text: String, onClick: () -> Unit): MaterialButton =
        MaterialButton(ctx).apply {
            this.text = text
            setOnClickListener { onClick() }
        }

    fun edit(ctx: Context, hint: String, text: String = "", decimal: Boolean = false): EditText =
        EditText(ctx).apply {
            this.hint = hint
            setText(text)
            setSingleLine()
            if (decimal) {
                inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            }
        }
}
