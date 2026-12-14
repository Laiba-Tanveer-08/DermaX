package com.example.dermax.ui.common

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View

/**
 * Draws the soft aqua-mint & warm blush-peach pastel mesh background with subtle
 * botanical leaves and 4-point sparkles matching the DermaX reference design.
 */
class PastelMeshView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    enum class Preset {
        HOME, SCAN, RESULT, ROUTINE
    }

    var preset: Preset = Preset.HOME
        set(value) {
            field = value
            rebuildShaders()
            invalidate()
        }

    private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val blobPaints = mutableListOf<Triple<Paint, Float, Float>>() // paint, cxRatio, cyRatio
    private val sparklePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val leafPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private data class BlobSpec(
        val cx: Float,
        val cy: Float,
        val radiusFactor: Float,
        val centerColor: Int,
        val edgeColor: Int
    )

    private fun specsForPreset(): Pair<IntArray, List<BlobSpec>> {
        return when (preset) {
            Preset.HOME -> Pair(
                intArrayOf(
                    Color.parseColor("#FDF1EA"),
                    Color.parseColor("#EBF7F4"),
                    Color.parseColor("#CFEFE8")
                ),
                listOf(
                    // Warm peach glow top-left
                    BlobSpec(0.18f, 0.14f, 0.65f, Color.parseColor("#E6FDE2D4"), Color.parseColor("#00FDE2D4")),
                    // Soft aqua-mint right-top behind leaves
                    BlobSpec(0.88f, 0.22f, 0.55f, Color.parseColor("#C8CBECE5"), Color.parseColor("#00CBECE5")),
                    // Rich aqua-mint left-mid & bottom wash
                    BlobSpec(0.15f, 0.58f, 0.62f, Color.parseColor("#D8BEEAE1"), Color.parseColor("#00BEEAE1")),
                    BlobSpec(0.80f, 0.72f, 0.72f, Color.parseColor("#E6C6EDE5"), Color.parseColor("#00C6EDE5")),
                    // Soft blush under hero card
                    BlobSpec(0.42f, 0.44f, 0.48f, Color.parseColor("#88FCE0D2"), Color.parseColor("#00FCE0D2"))
                )
            )
            Preset.SCAN -> Pair(
                intArrayOf(
                    Color.parseColor("#DCF3EE"),
                    Color.parseColor("#CCEBE4"),
                    Color.parseColor("#E3F5F0")
                ),
                listOf(
                    // Central cool aqua glow behind face circle
                    BlobSpec(0.50f, 0.32f, 0.58f, Color.parseColor("#D8B8E5DC"), Color.parseColor("#00B8E5DC")),
                    // Left & right aqua highlights
                    BlobSpec(0.12f, 0.56f, 0.55f, Color.parseColor("#C0C8EDE5"), Color.parseColor("#00C8EDE5")),
                    BlobSpec(0.88f, 0.48f, 0.55f, Color.parseColor("#C0C4ECE3"), Color.parseColor("#00C4ECE3")),
                    // Subtle warm peach glow bottom-right / bottom-center
                    BlobSpec(0.65f, 0.96f, 0.65f, Color.parseColor("#C8FDE4D6"), Color.parseColor("#00FDE4D6"))
                )
            )
            Preset.RESULT -> Pair(
                intArrayOf(
                    Color.parseColor("#FDEEE6"),
                    Color.parseColor("#DEF2ED"),
                    Color.parseColor("#F4FAF8")
                ),
                listOf(
                    // Warm peach top wash
                    BlobSpec(0.28f, 0.10f, 0.65f, Color.parseColor("#E6FDE1D2"), Color.parseColor("#00FDE1D2")),
                    // Lush aqua-mint center glow behind dashed face circle
                    BlobSpec(0.52f, 0.36f, 0.62f, Color.parseColor("#E6BCE8DF"), Color.parseColor("#00BCE8DF")),
                    // Soft mint bottom-right
                    BlobSpec(0.85f, 0.72f, 0.65f, Color.parseColor("#B0CFEFE8"), Color.parseColor("#00CFEFE8")),
                    // Soft blush hint bottom-left
                    BlobSpec(0.18f, 0.85f, 0.52f, Color.parseColor("#80FDE5D8"), Color.parseColor("#00FDE5D8"))
                )
            )
            Preset.ROUTINE -> Pair(
                intArrayOf(
                    Color.parseColor("#F8F6F4"),
                    Color.parseColor("#EEF8F5"),
                    Color.parseColor("#F2F9F7")
                ),
                listOf(
                    // Peach top-left
                    BlobSpec(0.16f, 0.08f, 0.55f, Color.parseColor("#E6FDE1D3"), Color.parseColor("#00FDE1D3")),
                    // Aqua-mint top-right
                    BlobSpec(0.86f, 0.12f, 0.62f, Color.parseColor("#E6C3EBE3"), Color.parseColor("#00C3EBE3")),
                    // Soft aqua-mint bottom wash
                    BlobSpec(0.75f, 0.84f, 0.70f, Color.parseColor("#B8CFEFE8"), Color.parseColor("#00CFEFE8")),
                    BlobSpec(0.15f, 0.78f, 0.55f, Color.parseColor("#90FDE9DE"), Color.parseColor("#00FDE9DE"))
                )
            )
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        rebuildShaders()
    }

    private fun rebuildShaders() {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val (bgColors, blobs) = specsForPreset()
        basePaint.shader = LinearGradient(
            0f, 0f, w * 0.6f, h,
            bgColors, null, Shader.TileMode.CLAMP
        )

        blobPaints.clear()
        val maxDim = maxOf(w, h)
        for (spec in blobs) {
            val cx = w * spec.cx
            val cy = h * spec.cy
            val r = (maxDim * spec.radiusFactor).coerceAtLeast(10f)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    cx, cy, r,
                    spec.centerColor, spec.edgeColor,
                    Shader.TileMode.CLAMP
                )
            }
            blobPaints.add(Triple(paint, cx, cy))
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        canvas.drawRect(0f, 0f, w, h, basePaint)
        for ((paint, _, _) in blobPaints) {
            canvas.drawRect(0f, 0f, w, h, paint)
        }

        when (preset) {
            Preset.HOME -> {
                // Soft mint botanical leaf accents matching reference
                drawLeaf(canvas, w * 0.89f, h * 0.25f, w * 0.065f, -25f, Color.parseColor("#558EC3B6"))
                drawLeaf(canvas, w * 0.93f, h * 0.30f, w * 0.055f, 15f, Color.parseColor("#448EC3B6"))
                drawLeaf(canvas, w * 0.14f, h * 0.36f, w * 0.07f, -45f, Color.parseColor("#558EC3B6"))
                drawLeaf(canvas, w * 0.09f, h * 0.40f, w * 0.055f, -10f, Color.parseColor("#448EC3B6"))

                // Coral & white 4-point sparkles
                drawSparkle(canvas, w * 0.24f, h * 0.31f, w * 0.022f, Color.parseColor("#CCFA9277"))
                drawSparkle(canvas, w * 0.87f, h * 0.43f, w * 0.018f, Color.parseColor("#CCFFFFFF"))
                drawSparkle(canvas, w * 0.18f, h * 0.62f, w * 0.016f, Color.parseColor("#B0FFFFFF"))
                drawSparkle(canvas, w * 0.82f, h * 0.58f, w * 0.015f, Color.parseColor("#B0FFFFFF"))
            }
            Preset.SCAN -> {
                drawSparkle(canvas, w * 0.18f, h * 0.44f, w * 0.018f, Color.parseColor("#CCFFFFFF"))
                drawSparkle(canvas, w * 0.84f, h * 0.47f, w * 0.016f, Color.parseColor("#CCFFFFFF"))
                drawSparkle(canvas, w * 0.78f, h * 0.20f, w * 0.014f, Color.parseColor("#99FFFFFF"))
            }
            Preset.RESULT -> {
                drawSparkle(canvas, w * 0.85f, h * 0.24f, w * 0.018f, Color.parseColor("#BBFA9E84"))
                drawSparkle(canvas, w * 0.14f, h * 0.44f, w * 0.016f, Color.parseColor("#CCFFFFFF"))
                drawSparkle(canvas, w * 0.88f, h * 0.46f, w * 0.015f, Color.parseColor("#CCFFFFFF"))
            }
            Preset.ROUTINE -> {
                // Clean subtle glow only
            }
        }
    }

    private fun drawSparkle(canvas: Canvas, cx: Float, cy: Float, size: Float, color: Int) {
        sparklePaint.color = color
        val inner = size * 0.28f
        val path = Path().apply {
            moveTo(cx, cy - size)
            lineTo(cx + inner, cy - inner)
            lineTo(cx + size, cy)
            lineTo(cx + inner, cy + inner)
            lineTo(cx, cy + size)
            lineTo(cx - inner, cy + inner)
            lineTo(cx - size, cy)
            lineTo(cx - inner, cy - inner)
            close()
        }
        canvas.drawPath(path, sparklePaint)
    }

    private fun drawLeaf(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        length: Float,
        angleDeg: Float,
        color: Int
    ) {
        leafPaint.color = color
        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(angleDeg)
        val path = Path().apply {
            moveTo(0f, 0f)
            quadTo(-length * 0.45f, -length * 0.55f, 0f, -length)
            quadTo(length * 0.45f, -length * 0.55f, 0f, 0f)
            close()
        }
        canvas.drawPath(path, leafPaint)
        canvas.restore()
    }
}
