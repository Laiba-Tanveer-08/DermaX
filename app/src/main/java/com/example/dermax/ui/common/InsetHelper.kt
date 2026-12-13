package com.example.dermax.ui.common

import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding

fun View.applyTopSystemBarInset(extraTopDp: Int = 6) {
    val extraPx = (extraTopDp * resources.displayMetrics.density).toInt()
    val initialTop = paddingTop
    ViewCompat.setOnApplyWindowInsetsListener(this) { v, insets ->
        val top = insets.getInsets(WindowInsetsCompat.Type.systemBars()).top
        v.updatePadding(top = initialTop + top + extraPx)
        insets
    }
    ViewCompat.requestApplyInsets(this)
}

fun View.applyBottomSystemBarInset(extraBottomDp: Int = 18) {
    val extraPx = (extraBottomDp * resources.displayMetrics.density).toInt()
    val initialBottom = paddingBottom
    ViewCompat.setOnApplyWindowInsetsListener(this) { v, insets ->
        val bottom = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom
        v.updatePadding(bottom = initialBottom + bottom + extraPx)
        insets
    }
    ViewCompat.requestApplyInsets(this)
}
