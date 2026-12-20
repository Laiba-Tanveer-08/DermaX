package com.example.dermax.ui.common

import android.view.View
import androidx.appcompat.widget.TooltipCompat

/**
 * Long-press any view to see a short explanation of what it shows.
 * isLongClickable = true is needed, otherwise plain TextViews / Images ignore the long-press.
 */
fun View.tip(text: String) {
    isLongClickable = true
    TooltipCompat.setTooltipText(this, text)
}