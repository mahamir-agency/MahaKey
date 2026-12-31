package com.mahamir.mahakey

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Small programmatic UI helpers for the settings screens (platform views only). */
object Ui {
    val NAVY = Color.parseColor("#071A2B")
    val SURFACE = Color.parseColor("#0B2438")
    val CARD = Color.parseColor("#102C42")
    val CYAN = Color.parseColor("#22E5E8")
    val CYAN_SECONDARY = Color.parseColor("#18C9D4")
    val WHITE = Color.WHITE
    val MUTED = Color.parseColor("#9FB6C8")
    val DANGER = Color.parseColor("#FF4D5E")

    fun dp(ctx: Context, v: Int): Int = (v * ctx.resources.displayMetrics.density).toInt()

    fun screen(ctx: Context, titleText: String): Pair<ScrollView, LinearLayout> {
        val root = ScrollView(ctx).apply { setBackgroundColor(NAVY); isFillViewport = true }
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(ctx, 20), dp(ctx, 24), dp(ctx, 20), dp(ctx, 32))
        }
        root.addView(col, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val title = TextView(ctx).apply {
            text = titleText
            textSize = 24f
            setTextColor(WHITE)
            typeface = Typeface.DEFAULT_BOLD
        }
        col.addView(title)
        col.addView(space(ctx, 12))
        return root to col
    }

    fun logo(ctx: Context, sizeDp: Int = 92): android.widget.ImageView =
        android.widget.ImageView(ctx).apply {
            setImageResource(R.drawable.ic_mahakey_logo)
            contentDescription = ctx.getString(R.string.logo_desc)
            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(dp(ctx, sizeDp), dp(ctx, sizeDp)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(ctx, 12)
            }
        }

    fun space(ctx: Context, dp: Int): View = View(ctx).apply {
        layoutParams = LinearLayout.LayoutParams(1, dp(ctx, dp))
    }

    fun label(ctx: Context, text: String, size: Float = 16f, color: Int = WHITE, bold: Boolean = false): TextView =
        TextView(ctx).apply {
            this.text = text
            textSize = size
            setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
            setLineSpacing(0f, 1.15f)
        }

    fun sectionHeader(ctx: Context, text: String): TextView = label(ctx, text, 14f, CYAN, true).apply {
        setPadding(0, dp(ctx, 16), 0, dp(ctx, 6))
    }

    fun divider(ctx: Context): View = View(ctx).apply {
        setBackgroundColor(Color.parseColor("#1C3D57"))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 1)).apply {
            topMargin = dp(ctx, 6); bottomMargin = dp(ctx, 6)
        }
    }

    fun button(ctx: Context, text: String, primary: Boolean = false, onClick: () -> Unit): Button =
        Button(ctx).apply {
            this.text = text
            isAllCaps = false
            textSize = 15f
            setTextColor(if (primary) NAVY else WHITE)
            background = GradientDrawable().apply {
                cornerRadius = dp(ctx, 12).toFloat()
                setColor(if (primary) CYAN else Color.parseColor("#12314A"))
            }
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 48)).apply {
                topMargin = dp(ctx, 8)
            }
        }

    fun textButton(ctx: Context, text: String, color: Int = CYAN, onClick: () -> Unit): TextView =
        label(ctx, text, 14f, color, true).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(ctx, 0), dp(ctx, 10), dp(ctx, 0), dp(ctx, 10))
            setOnClickListener { onClick() }
        }

    fun row(ctx: Context, left: View, right: View): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(left, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addView(right, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }
}
