package com.example.minesweeper.view

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.InputDevice
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.widget.OverScroller
import androidx.core.content.res.ResourcesCompat
import com.example.minesweeper.R
import com.example.minesweeper.core.MinesweeperEngine
import com.example.minesweeper.ui.theme.BoardShapeTokens
import com.example.minesweeper.ui.theme.M3EMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import androidx.core.graphics.withTranslation

/**
 * Hardware-accelerated custom View for the Minesweeper board.
 *
 * Responsibilities:
 * - Canvas rendering of unrevealed tiles, dug cells, flags, numbers, and mines in three passes
 *   (board background, per-cell details, zoomed-in dug-cell edge lines).
 * - Rounded block/cell corners, including the 8dp corner notch on an undug cell when the other
 *   three cells of a 2x2 are dug.
 * - Multi-touch gestures: 2-finger pinch zoom/pan, 1-finger pan/fling, tap to flag/chord,
 *   long-press to uncover, and mouse-wheel zoom.
 * - Theme colors pushed from Compose via [setThemeColors].
 * - Per-cell M3 Expressive spring bounces when cells are uncovered or flagged
 *   (disabled by Settings -> Animations / system reduced motion).
 */
class MinesweeperBoardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var engine: MinesweeperEngine? = null
        set(value) {
            val isNewInstance = (field !== value)
            field = value
            reinitBuffer()
            clearCellAnimations()
            if (isNewInstance) {
                resetViewport()
            }
            invalidate()
        }

    private var isGeneratingBoard = false

    fun notifyNewGame() {
        isGeneratingBoard = false
        reinitBuffer()
        clearCellAnimations()
        resetViewport()
        invalidate()
    }

    var longPressDurationMs: Long = 250
    var onGameStateChangedListener: ((status: Int, minesRemaining: Int) -> Unit)? = null
    var onGeneratingStateChanged: ((isGenerating: Boolean) -> Unit)? = null

    /**
     * Enables the per-cell uncover/flag bounce animations. Controlled by the Settings
     * "Animations" switch; turning it off cancels any bounce currently running.
     */
    var animationsEnabled: Boolean = true
        set(value) {
            if (field == value) return
            field = value
            if (!value) {
                clearCellAnimations()
                invalidate()
            }
        }

    fun setThemeColors(
        backgroundColor: Int,
        tileBaseColor: Int,
        primaryColor: Int,
        tertiaryColor: Int,
        tertiaryContainerColor: Int,
        onTertiaryContainerColor: Int,
        errorColor: Int,
        onErrorColor: Int,
        errorContainerColor: Int,
        onErrorContainerColor: Int,
        mineBodyColor: Int,
        mineSpikeColor: Int,
        numberColors: IntArray
    ) {
        bgPaint.color = backgroundColor
        cellRevealedPaint.color = backgroundColor
        tileBasePaint.color = tileBaseColor

        textPaint.color = primaryColor
        dugBorderPaint.color = primaryColor
        // Flags use the tertiary container role, matching M3E tonal containment.
        tileFlaggedPaint.color = tertiaryContainerColor
        flagPennantPaint.color = onTertiaryContainerColor
        flagPolePaint.color = onTertiaryContainerColor
        flagBasePaint.color = onTertiaryContainerColor
        for (i in 0 until 8) {
            numberRamp[i] = if (i < numberColors.size) numberColors[i] else primaryColor
        }

        cellExplodedPaint.color = errorColor
        mineExplodedBodyPaint.color = onErrorColor
        mineExplodedSpikePaint.color = onErrorColor
        mineExplodedCenterPaint.color = errorColor

        tileWrongFlagPaint.color = errorContainerColor
        wrongFlagIconPaint.color = onErrorContainerColor
        crossPaint.color = onErrorContainerColor

        mineBodyPaint.color = mineBodyColor
        mineSpikePaint.color = mineSpikeColor
        mineCenterPaint.color = tertiaryColor
        invalidate()
    }

    // Layout & Dynamic Gesture Zooming/Panning
    private var baseCellSize = 64f
    private var scaleFactor = 1.0f
    private var defaultScale = 1.0f
    private var panX = 0f
    private var panY = 0f
    private var isDragging = false
    private var lastTouchX = 0f
    private var lastTouchY = 0f
    private var touchSlop = 0f

    // Reusable byte buffers for zero allocation state synchronization and change detection
    private var boardBuffer = ByteArray(0)
    private var preBuffer = ByteArray(0)
    private var postBuffer = ByteArray(0)

    // Per-cell damped spring bounce state for uncover/flag feedback (keyed by r * cols + c)
    private var animScale = FloatArray(0)
    private var animStartScale = FloatArray(0)
    private var animElapsed = FloatArray(0)
    private var animDelay = FloatArray(0)
    private var animActive = BooleanArray(0)
    private var activeAnimCount = 0
    private var animFrameNanos = 0L
    private var animTickerRunning = false
    private val animRunnable = object : Runnable {
        override fun run() {
            animTickerRunning = false
            if (!animationsEnabled) {
                clearCellAnimations()
                return
            }
            val now = System.nanoTime()
            val dt = if (animFrameNanos == 0L) 0f else {
                ((now - animFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
            }
            animFrameNanos = now
            if (stepCellAnimations(dt)) {
                invalidate()
                animTickerRunning = true
                postOnAnimation(this)
            } else {
                animFrameNanos = 0L
            }
        }
    }

    // Touch gesture tracking
    private var downX = 0f
    private var downY = 0f
    private var longPressTriggered = false
    private val handler = Handler(Looper.getMainLooper())
    private var longPressRunnable: Runnable? = null

    private val density = context.resources.displayMetrics.density
    private var numberRamp = IntArray(8) { 0xFFB7D09B.toInt() }

    // AMOLED Black and Olive Gold (#85804C) Palette
    private val bgPaint = Paint().apply { color = 0xFF000000.toInt() }

    // Unrevealed Keycap Tile: Lighter charcoal-olive tile for clear contrast against black dug cells
    private val tileBasePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2B2D25.toInt() }

    // Revealed Cells: Pure AMOLED Black, rounded at exterior corners of dug blocks
    private val cellRevealedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF000000.toInt() }
    private val cellExplodedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF85804C.toInt() }

    // Thin line in Olive Gold (#85804C) drawn only on middle third of sides of dug (revealed) cells
    private val dugBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF85804C.toInt()
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 2f
    }

    // Chunky typography for board numbers (1-8)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFB7D09B.toInt()
        textAlign = Paint.Align.CENTER
        typeface = requireNotNull(ResourcesCompat.getFont(context, R.font.google_sans_flex_black))
    }

    // Flagged & wrong-flag cell paints
    private val tileFlaggedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFB7D09B.toInt() }
    private val tileWrongFlagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF93000A.toInt() }
    private val wrongFlagIconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFDAD6.toInt()
        style = Paint.Style.FILL
    }

    // Solid Black Flag (#000000) drawn inside the #85804C cell
    private val flagPennantPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF000000.toInt()
        style = Paint.Style.FILL
    }
    private val flagPolePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF000000.toInt()
        strokeWidth = 2.5f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val flagBasePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF000000.toInt()
        strokeWidth = 2.5f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    // Minimal Modern Mine
    private val mineBodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF161713.toInt()
        style = Paint.Style.FILL
    }
    private val mineSpikePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF3D3B30.toInt()
        strokeWidth = 2f
        style = Paint.Style.STROKE
    }
    private val mineCenterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF85804C.toInt()
        style = Paint.Style.FILL
    }
    private val mineExplodedBodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF000000.toInt()
        style = Paint.Style.FILL
    }
    private val mineExplodedSpikePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF000000.toInt()
        strokeWidth = 2f
        style = Paint.Style.STROKE
    }
    private val mineExplodedCenterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF85804C.toInt()
        style = Paint.Style.FILL
    }

    private val crossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF000000.toInt()
        strokeWidth = 2f
        style = Paint.Style.STROKE
    }

    private val textBounds = Rect()
    private val flagPath = Path()
    private val minePath = Path()
    private val cellPath = Path()
    private val notchPath = Path()
    private val notchOval = RectF()
    private val cornerRadii = FloatArray(8)
    private val notchRadiusPx = BoardShapeTokens.cellNotchRadius.value * density
    private val minCornerRadiusPx = BoardShapeTokens.minCornerRadius.value * density
    private val cellCornerRatio =
        BoardShapeTokens.cellCornerRadius.value / BoardShapeTokens.BASE_CELL_DP

    // Dynamic Multi-touch Pinch Zoom & Fluid 2-Finger Pan
    private var prevFocusX = 0f
    private var prevFocusY = 0f
    private var activePointerCount = 0

    // Smooth, controlled momentum scrolling (fling) - calibrated to 6/10
    private val scroller = OverScroller(context).apply {
        setFriction(0.016f)
    }
    private var velocityTracker: VelocityTracker? = null
    private val minFlingVelocity = ViewConfiguration.get(context).scaledMinimumFlingVelocity.toFloat()
    private val maxFlingVelocity = ViewConfiguration.get(context).scaledMaximumFlingVelocity.toFloat()

    private val scaleDetector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
            if (activePointerCount < 2) return false
            scroller.forceFinished(true)
            prevFocusX = detector.focusX
            prevFocusY = detector.focusY
            isDragging = true
            longPressRunnable?.let { handler.removeCallbacks(it) }
            return true
        }

        override fun onScale(detector: ScaleGestureDetector): Boolean {
            if (activePointerCount < 2) return false
            longPressRunnable?.let { handler.removeCallbacks(it) }
            isDragging = true

            val focusX = detector.focusX
            val focusY = detector.focusY

            // 1. Fluid translation: pan with responsive displacement of 2 fingers
            val dx = (focusX - prevFocusX) * 1.15f
            val dy = (focusY - prevFocusY) * 1.15f
            panX += dx
            panY += dy

            // 2. Controlled responsive scaling around focal point
            val oldScale = scaleFactor
            val scaleDelta = detector.scaleFactor - 1.0f
            val amplifiedFactor = 1.0f + scaleDelta * 1.25f
            scaleFactor = (scaleFactor * amplifiedFactor).coerceIn(minAllowedScale, 5.0f)
            panX = focusX - (focusX - panX) * (scaleFactor / oldScale)
            panY = focusY - (focusY - panY) * (scaleFactor / oldScale)

            prevFocusX = focusX
            prevFocusY = focusY

            clampPan()
            invalidate()
            return true
        }

        override fun onScaleEnd(detector: ScaleGestureDetector) {
            prevFocusX = detector.focusX
            prevFocusY = detector.focusY
        }
    })

    init {
        touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
        // Disable single-finger double-tap-and-hold zoom completely
        scaleDetector.isQuickScaleEnabled = false
        dugBorderPaint.strokeWidth = max(1.5f, context.resources.displayMetrics.density * 0.75f)
    }

    private fun reinitBuffer() {
        val eng = engine ?: return
        val size = eng.getRows() * eng.getCols()
        if (boardBuffer.size != size) {
            boardBuffer = ByteArray(size)
            preBuffer = ByteArray(size)
            postBuffer = ByteArray(size)
        }
        if (animScale.size != size) {
            animScale = FloatArray(size) { 1f }
            animStartScale = FloatArray(size)
            animElapsed = FloatArray(size)
            animDelay = FloatArray(size)
            animActive = BooleanArray(size)
            activeAnimCount = 0
        }
    }

    // Furthest zoom-out is half the fitted board size (general zoom cap is 5x fitted).
    private val minAllowedScale: Float
        get() = (if (defaultScale > 0f) defaultScale else 1f) * 0.5f

    fun resetViewport() {
        val eng = engine ?: return
        val rows = eng.getRows()
        val cols = eng.getCols()
        if (rows <= 0 || cols <= 0 || width <= 0 || height <= 0) return

        val fitScaleX = width.toFloat() / (cols * baseCellSize)
        val fitScaleY = height.toFloat() / (rows * baseCellSize)
        val fitScale = min(fitScaleX, fitScaleY)

        defaultScale = fitScale
        // Fit vertical board cleanly within screen bounds.
        scaleFactor = fitScale.coerceIn(fitScale * 0.5f, 4.0f)

        val boardW = cols * baseCellSize * scaleFactor
        val boardH = rows * baseCellSize * scaleFactor

        panX = (width - boardW) / 2f
        panY = (height - boardH) / 2f
        scroller.forceFinished(true)
        clampPan()
    }

    fun zoomAround(focusX: Float, focusY: Float, factor: Float) {
        val oldScale = scaleFactor
        scaleFactor = (scaleFactor * factor).coerceIn(minAllowedScale, 5.0f)
        panX = focusX - (focusX - panX) * (scaleFactor / oldScale)
        panY = focusY - (focusY - panY) * (scaleFactor / oldScale)
        scroller.forceFinished(true)
        clampPan()
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        resetViewport()
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(animRunnable)
        animTickerRunning = false
        animFrameNanos = 0L
        super.onDetachedFromWindow()
    }

    private fun getPanBounds(): FloatArray {
        val eng = engine ?: return floatArrayOf(panX, panX, panY, panY)
        val boardW = eng.getCols() * baseCellSize * scaleFactor
        val boardH = eng.getRows() * baseCellSize * scaleFactor

        // Allow free panning across the board without freezing
        val marginX = max(width * 0.25f, 80f)
        val marginY = max(height * 0.25f, 80f)

        val minX = if (boardW <= width) (width - boardW) / 2f - width * 0.35f else width - boardW - marginX
        val maxX = if (boardW <= width) (width - boardW) / 2f + width * 0.35f else marginX

        val minY = if (boardH <= height) (height - boardH) / 2f - height * 0.35f else height - boardH - marginY
        val maxY = if (boardH <= height) (height - boardH) / 2f + height * 0.35f else marginY

        return floatArrayOf(min(minX, maxX), max(minX, maxX), min(minY, maxY), max(minY, maxY))
    }

    private fun clampPan() {
        val bounds = getPanBounds()
        panX = panX.coerceIn(bounds[0], bounds[1])
        panY = panY.coerceIn(bounds[2], bounds[3])
    }

    override fun computeScroll() {
        super.computeScroll()
        if (scroller.computeScrollOffset()) {
            panX = scroller.currX.toFloat()
            panY = scroller.currY.toFloat()
            clampPan()
            postInvalidateOnAnimation()
        }
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        // Mouse wheel scroll zooming on emulator and desktop
        if (event.action == MotionEvent.ACTION_SCROLL && event.isFromSource(InputDevice.SOURCE_CLASS_POINTER)) {
            val vScroll = event.getAxisValue(MotionEvent.AXIS_VSCROLL)
            if (vScroll != 0f) {
                val factor = if (vScroll > 0) 1.2f else 0.83f
                zoomAround(event.x, event.y, factor)
                return true
            }
        }
        return super.onGenericMotionEvent(event)
    }

    private fun clearCellAnimations() {
        removeCallbacks(animRunnable)
        animTickerRunning = false
        animFrameNanos = 0L
        if (animScale.isNotEmpty()) animScale.fill(1f)
        if (animActive.isNotEmpty()) animActive.fill(false)
        activeAnimCount = 0
    }

    /**
     * Compares the board before/after an action and starts a small M3 Expressive spring
     * bounce on newly uncovered cells (cascading outward by ring) and newly placed flags.
     */
    private fun startCellAnimations(
        before: ByteArray,
        after: ByteArray,
        rows: Int,
        cols: Int,
        originR: Int,
        originC: Int
    ) {
        if (!animationsEnabled) return
        reinitBuffer()
        val size = min(rows * cols, min(before.size, after.size))
        if (animScale.size < size) return
        var started = false
        for (idx in 0 until size) {
            val old = before[idx].toInt() and 0xFF
            val new = after[idx].toInt() and 0xFF
            if (old == new) continue
            val oldRevealed = (old and (MinesweeperEngine.FLAG_REVEALED or MinesweeperEngine.FLAG_EXPLODED)) != 0
            val newRevealed = (new and (MinesweeperEngine.FLAG_REVEALED or MinesweeperEngine.FLAG_EXPLODED)) != 0
            val oldFlag = (old and MinesweeperEngine.FLAG_FLAGGED) != 0
            val newFlag = (new and MinesweeperEngine.FLAG_FLAGGED) != 0
            val startScale = when {
                !oldRevealed && newRevealed -> REVEAL_START_SCALE
                !oldFlag && newFlag && !newRevealed -> FLAG_START_SCALE
                else -> continue
            }
            val r = idx / cols
            val c = idx % cols
            val ring = max(abs(r - originR), abs(c - originC))
            val delay = min(BOUNCE_MAX_STAGGER_SECONDS, ring * BOUNCE_STAGGER_SECONDS)
            if (!animActive[idx]) activeAnimCount++
            animStartScale[idx] = startScale
            animElapsed[idx] = 0f
            animDelay[idx] = delay
            animActive[idx] = true
            animScale[idx] = if (delay <= 0f) startScale else 1f
            started = true
        }
        if (started && !animTickerRunning) {
            animTickerRunning = true
            animFrameNanos = System.nanoTime()
            postOnAnimation(animRunnable)
        }
    }

    /**
     * Advances every active cell spring by [dt] seconds using the closed-form underdamped
     * spring response using the board bounce tokens (fast-spatial character, slightly snappier).
     * Returns true while at least one cell is still bouncing.
     */
    private fun stepCellAnimations(dt: Float): Boolean {
        if (activeAnimCount == 0) return false
        val omega = sqrt(BOUNCE_STIFFNESS)
        val zetaOmega = BOUNCE_DAMPING_RATIO * omega
        val omegaD = omega * sqrt(1f - BOUNCE_DAMPING_RATIO * BOUNCE_DAMPING_RATIO)
        for (idx in animActive.indices) {
            if (!animActive[idx]) continue
            if (animDelay[idx] > 0f) {
                animDelay[idx] -= dt
                if (animDelay[idx] > 0f) continue
                animElapsed[idx] = 0f
                animScale[idx] = animStartScale[idx]
            }
            animElapsed[idx] += dt
            val t = animElapsed[idx]
            val decay = exp(-zetaOmega * t)
            if (t >= BOUNCE_DURATION_SECONDS || decay < BOUNCE_SETTLE_CUTOFF) {
                animActive[idx] = false
                activeAnimCount = (activeAnimCount - 1).coerceAtLeast(0)
                animScale[idx] = 1f
                continue
            }
            val diff = animStartScale[idx] - 1f
            val angle = omegaD * t
            animScale[idx] = 1f + decay * (diff * cos(angle) + (zetaOmega * diff / omegaD) * sin(angle))
        }
        return activeAnimCount > 0
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        parent?.requestDisallowInterceptTouchEvent(true)

        val count = event.pointerCount
        activePointerCount = count
        if (count >= 2 || scaleDetector.isInProgress) {
            scaleDetector.onTouchEvent(event)
        }

        val currentTimeMs = System.currentTimeMillis()

        // Compute centroid of all active pointers for seamless 1 or 2 finger panning
        var sumX = 0f
        var sumY = 0f
        for (i in 0 until count) {
            sumX += event.getX(i)
            sumY += event.getY(i)
        }
        val focusX = sumX / count
        val focusY = sumY / count

        if (velocityTracker == null) {
            velocityTracker = VelocityTracker.obtain()
        }
        velocityTracker?.addMovement(event)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val wasFlinging = !scroller.isFinished
                scroller.forceFinished(true)
                velocityTracker?.clear()
                velocityTracker?.addMovement(event)

                downX = event.x
                downY = event.y
                lastTouchX = event.x
                lastTouchY = event.y
                prevFocusX = event.x
                prevFocusY = event.y
                isDragging = wasFlinging
                longPressTriggered = false

                longPressRunnable?.let { handler.removeCallbacks(it) }
                if (!wasFlinging) {
                    val runnable = Runnable {
                        longPressTriggered = true
                        handleLongPressAt(downX, downY, currentTimeMs)
                    }
                    longPressRunnable = runnable
                    handler.postDelayed(runnable, longPressDurationMs)
                }
                return true
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                // Multi-finger detected: cancel single-touch long-press immediately
                scroller.forceFinished(true)
                longPressRunnable?.let { handler.removeCallbacks(it) }
                isDragging = true
                lastTouchX = focusX
                lastTouchY = focusY
                prevFocusX = focusX
                prevFocusY = focusY
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = focusX - lastTouchX
                val dy = focusY - lastTouchY

                if (count == 1) {
                    val dist = hypot((event.x - downX).toDouble(), (event.y - downY).toDouble()).toFloat()
                    if (dist > touchSlop && !longPressTriggered) {
                        longPressRunnable?.let { handler.removeCallbacks(it) }
                        isDragging = true
                    }
                } else {
                    longPressRunnable?.let { handler.removeCallbacks(it) }
                    isDragging = true
                }

                // Fast and responsive 1.15x panning: handles 1-finger and 2-finger panning seamlessly
                if (isDragging && !scaleDetector.isInProgress) {
                    panX += dx * 1.15f
                    panY += dy * 1.15f
                    clampPan()
                    invalidate()
                }

                lastTouchX = focusX
                lastTouchY = focusY
                return true
            }

            MotionEvent.ACTION_POINTER_UP -> {
                longPressRunnable?.let { handler.removeCallbacks(it) }
                isDragging = true

                // Calculate centroid of remaining pointers to prevent any pan jumps
                val actionIndex = event.actionIndex
                val remainingCount = count - 1
                if (remainingCount > 0) {
                    var remX = 0f
                    var remY = 0f
                    for (i in 0 until count) {
                        if (i != actionIndex) {
                            remX += event.getX(i)
                            remY += event.getY(i)
                        }
                    }
                    lastTouchX = remX / remainingCount
                    lastTouchY = remY / remainingCount
                    prevFocusX = lastTouchX
                    prevFocusY = lastTouchY
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                longPressRunnable?.let { handler.removeCallbacks(it) }

                if (!isDragging && !longPressTriggered && count == 1) {
                    handleTapAt(event.x, event.y, currentTimeMs)
                }

                velocityTracker?.recycle()
                velocityTracker = null
                isDragging = false
                longPressTriggered = false
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                longPressRunnable?.let { handler.removeCallbacks(it) }
                isDragging = false
                longPressTriggered = false
                velocityTracker?.recycle()
                velocityTracker = null
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun screenToBoard(x: Float, y: Float): Pair<Int, Int>? {
        val eng = engine ?: return null
        val curCellSize = baseCellSize * scaleFactor
        val c = ((x - panX) / curCellSize).toInt()
        val r = ((y - panY) / curCellSize).toInt()

        if (r in 0 until eng.getRows() && c in 0 until eng.getCols()) {
            return Pair(r, c)
        }
        return null
    }

    private fun handleTapAt(x: Float, y: Float, currentTimeMs: Long) {
        val eng = engine ?: return
        if (isGeneratingBoard) return
        val cords = screenToBoard(x, y) ?: return
        val (r, c) = cords
        reinitBuffer()

        if (eng.isFirstMove()) {
            isGeneratingBoard = true
            onGeneratingStateChanged?.invoke(true)
            eng.syncBoard(preBuffer)
            val before = preBuffer.copyOf()
            CoroutineScope(Dispatchers.Default).launch {
                val changed = eng.handleTap(r, c, currentTimeMs)
                withContext(Dispatchers.Main) {
                    isGeneratingBoard = false
                    onGeneratingStateChanged?.invoke(false)
                    if (changed) {
                        eng.syncBoard(postBuffer)
                        startCellAnimations(before, postBuffer, eng.getRows(), eng.getCols(), r, c)
                        onGameStateChangedListener?.invoke(eng.getGameStatus(), eng.getMinesRemaining())
                        invalidate()
                    }
                }
            }
        } else {
            eng.syncBoard(preBuffer)
            val changed = eng.handleTap(r, c, currentTimeMs)
            if (changed) {
                eng.syncBoard(postBuffer)
                startCellAnimations(preBuffer, postBuffer, eng.getRows(), eng.getCols(), r, c)
                onGameStateChangedListener?.invoke(eng.getGameStatus(), eng.getMinesRemaining())
                invalidate()
            }
        }
    }

    private fun handleLongPressAt(x: Float, y: Float, currentTimeMs: Long) {
        val eng = engine ?: return
        val cords = screenToBoard(x, y) ?: return
        val (r, c) = cords
        reinitBuffer()

        eng.syncBoard(preBuffer)
        val changed = eng.handleLongPress(r, c, currentTimeMs)
        if (changed) {
            eng.syncBoard(postBuffer)
            startCellAnimations(preBuffer, postBuffer, eng.getRows(), eng.getCols(), r, c)
            onGameStateChangedListener?.invoke(eng.getGameStatus(), eng.getMinesRemaining())
            invalidate()
        }
    }

    private fun isCellDug(r: Int, c: Int, rows: Int, cols: Int): Boolean {
        if (r !in 0 until rows || c !in 0 until cols) return false
        val idx = r * cols + c
        if (idx !in boardBuffer.indices) return false
        val b = boardBuffer[idx].toInt() and 0xFF
        val isRevealed = (b and MinesweeperEngine.FLAG_REVEALED) != 0
        val isExploded = (b and MinesweeperEngine.FLAG_EXPLODED) != 0
        return isRevealed || isExploded
    }

    private fun isCellFlagged(r: Int, c: Int, rows: Int, cols: Int): Boolean {
        if (r !in 0 until rows || c !in 0 until cols) return false
        val idx = r * cols + c
        if (idx !in boardBuffer.indices) return false
        val b = boardBuffer[idx].toInt() and 0xFF
        val isRevealed = (b and MinesweeperEngine.FLAG_REVEALED) != 0
        val isFlagged = (b and MinesweeperEngine.FLAG_FLAGGED) != 0
        return !isRevealed && isFlagged
    }

    private fun isCellPartOfBlock(r: Int, c: Int, rows: Int, cols: Int): Boolean {
        return isCellDug(r, c, rows, cols) || isCellFlagged(r, c, rows, cols)
    }

    /**
     * Returns true when the cell is a mine auto-revealed after a loss (not the exploded mine).
     * These corrected mines should not create an inner radius on neighboring cells.
     */
    private fun isCellCorrectedMine(r: Int, c: Int, rows: Int, cols: Int): Boolean {
        if (r !in 0 until rows || c !in 0 until cols) return false
        val idx = r * cols + c
        if (idx !in boardBuffer.indices) return false
        val b = boardBuffer[idx].toInt() and 0xFF
        val isRevealed = (b and MinesweeperEngine.FLAG_REVEALED) != 0
        val isExploded = (b and MinesweeperEngine.FLAG_EXPLODED) != 0
        val value = b and MinesweeperEngine.MASK_VALUE
        return isRevealed && !isExploded && value == MinesweeperEngine.VALUE_MINE
    }

    /**
     * A cell counts toward the inner-radius notch only if it is dug and is not a corrected mine.
     */
    private fun isCellDugForNotch(r: Int, c: Int, rows: Int, cols: Int): Boolean {
        return isCellDug(r, c, rows, cols) && !isCellCorrectedMine(r, c, rows, cols)
    }

    /**
     * Returns true when the three cells surrounding corner (r + dr, c + dc) of cell (r, c)
     * are dug, i.e. the cell is the remaining corner of a 2x2 block of dug cells.
     * Corrected mines revealed after a loss are ignored so they don't add an inner radius.
     */
    private fun isThreeDugAroundCorner(
        r: Int,
        c: Int,
        rows: Int,
        cols: Int,
        dr: Int,
        dc: Int
    ): Boolean {
        return isCellDugForNotch(r + dr, c, rows, cols) &&
            isCellDugForNotch(r, c + dc, rows, cols) &&
            isCellDugForNotch(r + dr, c + dc, rows, cols)
    }

    /**
     * Carves a quarter-circle notch out of an undug cell's corner using the dug-cell color,
     * giving it a rounded corner facing the adjacent 2x2 dug group.
     * [inwardX]/[inwardY] point from the cell corner toward the cell center.
     */
    private fun drawCornerNotch(
        canvas: Canvas,
        cornerX: Float,
        cornerY: Float,
        inwardX: Float,
        inwardY: Float,
        radius: Float
    ) {
        if (radius <= 0f) return
        val centerX = cornerX + inwardX * radius
        val centerY = cornerY + inwardY * radius
        notchOval.set(centerX - radius, centerY - radius, centerX + radius, centerY + radius)
        notchPath.reset()
        notchPath.moveTo(cornerX, cornerY)
        notchPath.lineTo(cornerX + inwardX * radius, cornerY)
        val startAngle = if (inwardY > 0f) 270f else 90f
        val sweepAngle = -90f * inwardX * inwardY
        notchPath.arcTo(notchOval, startAngle, sweepAngle, false)
        notchPath.close()
        canvas.drawPath(notchPath, cellRevealedPaint)
    }

    private fun isSideTouchingBlockOrBorder(r: Int, c: Int, rows: Int, cols: Int): Boolean {
        return r !in 0 until rows || c !in 0 until cols || isCellPartOfBlock(r, c, rows, cols)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.clipRect(0f, 0f, width.toFloat(), height.toFloat())
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        val eng = engine ?: return
        val rows = eng.getRows()
        val cols = eng.getCols()
        if (rows <= 0 || cols <= 0) return

        reinitBuffer()
        eng.syncBoard(boardBuffer)

        val cellSize = baseCellSize * scaleFactor
        textPaint.textSize = cellSize * 0.65f

        val startCol = max(0, ((-panX) / cellSize).toInt())
        val endCol = min(cols - 1, ((width - panX) / cellSize).toInt() + 1)
        val startRow = max(0, ((-panY) / cellSize).toInt())
        val endRow = min(rows - 1, ((height - panY) / cellSize).toInt() + 1)

        canvas.withTranslation(panX, panY) {
            // Pass 0: Fill the entire board area with tileBasePaint (#171813),
            // with rounded outer corners matching the cell corner radius.
            val boardW = cols * cellSize
            val boardH = rows * cellSize
            val boardCornerRadius = max(minCornerRadiusPx, cellSize * cellCornerRatio)
            drawRoundRect(
                0f,
                0f,
                boardW,
                boardH,
                boardCornerRadius,
                boardCornerRadius,
                tileBasePaint
            )

            // Pass 1: Draw revealed/flagged cells, numbers, flags, mines
            for (r in startRow..endRow) {
                val top = r * cellSize
                val bottom = (r + 1) * cellSize
                for (c in startCol..endCol) {
                    val left = c * cellSize
                    val right = (c + 1) * cellSize
                    val idx = r * cols + c
                    val cellByte = boardBuffer[idx].toInt() and 0xFF

                    drawCell(this, r, c, rows, cols, left, top, right, bottom, cellSize, cellByte)
                }
            }

            // Pass 2: Draw thin line in #85804C ONLY between adjacent dug cells when zoomed in closer
            val baseScale = if (defaultScale > 0.001f) defaultScale else scaleFactor
            val zoomRatio = scaleFactor / baseScale
            // Invisible at default zoom (1.0x), zoomed out (<1.0x), or a bit closer (up to 1.30x)
            val fadeStart = 1.30f
            val fadeEnd = 1.65f

            if (zoomRatio > fadeStart) {
                val alphaFactor = ((zoomRatio - fadeStart) / (fadeEnd - fadeStart)).coerceIn(0f, 1f)
                val alpha = (alphaFactor * 255).toInt()
                if (alpha > 0) {
                    dugBorderPaint.alpha = alpha

                    val s3 = cellSize / 3f
                    val s23 = cellSize * 2f / 3f
                    for (r in startRow..endRow) {
                        val top = r * cellSize
                        val edgeY = (r + 1) * cellSize
                        for (c in startCol..endCol) {
                            val idx = r * cols + c
                            val cellByte = boardBuffer[idx].toInt() and 0xFF
                            val isRevealed = (cellByte and MinesweeperEngine.FLAG_REVEALED) != 0
                            val isExploded = (cellByte and MinesweeperEngine.FLAG_EXPLODED) != 0

                            if (isRevealed && !isExploded) {
                                val left = c * cellSize
                                val edgeX = (c + 1) * cellSize
                                // Draw middle-third tick line between this cell and adjacent dug cells
                                if (isCellDug(r, c + 1, rows, cols)) {
                                    drawLine(edgeX, top + s3, edgeX, top + s23, dugBorderPaint)
                                }
                                if (isCellDug(r + 1, c, rows, cols)) {
                                    drawLine(left + s3, edgeY, left + s23, edgeY, dugBorderPaint)
                                }
                            }
                        }
                    }
                }
            }

        }
    }

    private fun drawCell(
        canvas: Canvas,
        r: Int,
        c: Int,
        rows: Int,
        cols: Int,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        cellSize: Float,
        cellByte: Int
    ) {
        val idx = r * cols + c
        val scale = if (animationsEnabled && idx in animActive.indices && animActive[idx]) {
            animScale[idx]
        } else {
            1f
        }
        if (scale != 1f) {
            val cx = (left + right) * 0.5f
            val cy = (top + bottom) * 0.5f
            canvas.save()
            canvas.scale(scale, scale, cx, cy)
            drawCellContent(canvas, r, c, rows, cols, left, top, right, bottom, cellSize, cellByte)
            canvas.restore()
        } else {
            drawCellContent(canvas, r, c, rows, cols, left, top, right, bottom, cellSize, cellByte)
        }
    }

    private fun drawCellContent(
        canvas: Canvas,
        r: Int,
        c: Int,
        rows: Int,
        cols: Int,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        cellSize: Float,
        cellByte: Int
    ) {
        val isRevealed = (cellByte and MinesweeperEngine.FLAG_REVEALED) != 0
        val isFlagged = (cellByte and MinesweeperEngine.FLAG_FLAGGED) != 0
        val isExploded = (cellByte and MinesweeperEngine.FLAG_EXPLODED) != 0
        val isWrongFlag = (cellByte and MinesweeperEngine.FLAG_WRONG_FLAG) != 0
        val value = cellByte and MinesweeperEngine.MASK_VALUE

        // Undug cell corner facing a 2x2 dug group gets an 8dp rounded corner.
        // Wrong flags shown after a loss keep sharp corners next to revealed mines.
        val notchRadius = min(notchRadiusPx, cellSize * 0.5f)
        val canNotch = !isRevealed && !isExploded && !isWrongFlag
        val notchTL = canNotch && isThreeDugAroundCorner(r, c, rows, cols, -1, -1)
        val notchTR = canNotch && isThreeDugAroundCorner(r, c, rows, cols, -1, 1)
        val notchBL = canNotch && isThreeDugAroundCorner(r, c, rows, cols, 1, -1)
        val notchBR = canNotch && isThreeDugAroundCorner(r, c, rows, cols, 1, 1)
        if (notchTL || notchTR || notchBL || notchBR) {
            if (notchTL) drawCornerNotch(canvas, left, top, 1f, 1f, notchRadius)
            if (notchTR) drawCornerNotch(canvas, right, top, -1f, 1f, notchRadius)
            if (notchBL) drawCornerNotch(canvas, left, bottom, 1f, -1f, notchRadius)
            if (notchBR) drawCornerNotch(canvas, right, bottom, -1f, -1f, notchRadius)
            if (!isFlagged) {
                return
            }
        }

        // Unrevealed cells are already seamlessly drawn by Pass 0 (board background)
        if (!isRevealed && !isFlagged && !isExploded) {
            return
        }

        val cx = (left + right) * 0.5f
        val cy = (top + bottom) * 0.5f

        // Round outer corners of connected blocks and the 4 outer corners of the board
        val up = isSideTouchingBlockOrBorder(r - 1, c, rows, cols)
        val down = isSideTouchingBlockOrBorder(r + 1, c, rows, cols)
        val leftSide = isSideTouchingBlockOrBorder(r, c - 1, rows, cols)
        val rightSide = isSideTouchingBlockOrBorder(r, c + 1, rows, cols)

        val roundTL = (!up && !leftSide) || (r == 0 && c == 0)
        val roundTR = (!up && !rightSide) || (r == 0 && c == cols - 1)
        val roundBL = (!down && !leftSide) || (r == rows - 1 && c == 0)
        val roundBR = (!down && !rightSide) || (r == rows - 1 && c == cols - 1)

        val cornerRadius = max(minCornerRadiusPx, cellSize * cellCornerRatio)
        val tl = when {
            notchTL -> notchRadius
            roundTL -> cornerRadius
            else -> 0f
        }
        val tr = when {
            notchTR -> notchRadius
            roundTR -> cornerRadius
            else -> 0f
        }
        val br = when {
            notchBR -> notchRadius
            roundBR -> cornerRadius
            else -> 0f
        }
        val bl = when {
            notchBL -> notchRadius
            roundBL -> cornerRadius
            else -> 0f
        }

        cornerRadii[0] = tl; cornerRadii[1] = tl
        cornerRadii[2] = tr; cornerRadii[3] = tr
        cornerRadii[4] = br; cornerRadii[5] = br
        cornerRadii[6] = bl; cornerRadii[7] = bl

        // Seamless edge overlap on internal block seams (1px in screen space) to eliminate any subpixel gaps
        val overlap = 1.0f
        val touchRight = (c + 1 < cols) && isCellPartOfBlock(r, c + 1, rows, cols)
        val touchDown = (r + 1 < rows) && isCellPartOfBlock(r + 1, c, rows, cols)

        val drawLeft = left
        val drawTop = top
        val drawRight = if (touchRight) right + overlap else right
        val drawBottom = if (touchDown) bottom + overlap else bottom

        cellPath.reset()
        cellPath.addRoundRect(drawLeft, drawTop, drawRight, drawBottom, cornerRadii, Path.Direction.CW)

        if (isExploded || isRevealed) {
            if (isExploded) {
                // Detonated mine cell (#85804C)
                canvas.drawPath(cellPath, cellExplodedPaint)
                drawMine(canvas, cx, cy, cellSize, isExploded = true)
                return
            }

            // Pure AMOLED Black dug cell (only pure black, no gray color)
            canvas.drawPath(cellPath, cellRevealedPaint)

            if (value == MinesweeperEngine.VALUE_MINE) {
                drawMine(canvas, cx, cy, cellSize, isExploded = false)
            } else if (value in 1..8) {
                // Semantic per-number tonal ramp so each digit reads distinctly.
                textPaint.color = numberRamp[value - 1]
                val text = value.toString()
                textPaint.getTextBounds(text, 0, text.length, textBounds)
                val textY = cy + (textBounds.height() / 2f)
                canvas.drawText(text, cx, textY, textPaint)
            }
        } else if (isFlagged) {
            if (isWrongFlag) {
                canvas.drawPath(cellPath, tileWrongFlagPaint)
                drawFlag(canvas, cx, cy, cellSize, isWrongFlag = true)
            } else {
                canvas.drawPath(cellPath, tileFlaggedPaint)
                drawFlag(canvas, cx, cy, cellSize, isWrongFlag = false)
            }
        }
    }

    private fun drawFlag(canvas: Canvas, cx: Float, cy: Float, size: Float, isWrongFlag: Boolean = false) {
        val fillPaint = if (isWrongFlag) {
            wrongFlagIconPaint.apply { style = Paint.Style.FILL }
        } else {
            flagPennantPaint
        }

        // Vector flag from 24x24 viewBox (M14.4 6 L14 4 H5 v17 h2 v-7 h5.6 l0.4 2 h7 V6 z),
        // centered around its bounding box center (12.5, 12.5).
        val s = (size * 0.80f) / 24f
        fun fx(x: Float) = cx + (x - 12.5f) * s
        fun fy(y: Float) = cy + (y - 12.5f) * s

        flagPath.reset()
        flagPath.moveTo(fx(14.4f), fy(6f))
        flagPath.lineTo(fx(14f), fy(4f))
        flagPath.lineTo(fx(5f), fy(4f))
        flagPath.lineTo(fx(5f), fy(21f))
        flagPath.lineTo(fx(7f), fy(21f))
        flagPath.lineTo(fx(7f), fy(14f))
        flagPath.lineTo(fx(12.6f), fy(14f))
        flagPath.lineTo(fx(13f), fy(16f))
        flagPath.lineTo(fx(20f), fy(16f))
        flagPath.lineTo(fx(20f), fy(6f))
        flagPath.close()
        canvas.drawPath(flagPath, fillPaint)
    }

    private fun drawMine(canvas: Canvas, cx: Float, cy: Float, size: Float, isExploded: Boolean) {
        val bodyPaint = if (isExploded) mineExplodedBodyPaint else mineBodyPaint
        buildBoomPath(minePath, cx, cy, outerRadius = size * 0.36f)
        canvas.drawPath(minePath, bodyPaint)
    }

    /**
     * Populates [path] with a 15-pointed Material 3 Expressive Boom silhouette
     * (sharp burst spikes with subtle tip rounding and smooth rounded inner valleys).
     */
    private fun buildBoomPath(path: Path, cx: Float, cy: Float, outerRadius: Float) {
        val points = 15
        val innerRadius = outerRadius * 0.42f
        val step = (2.0 * PI / points)
        val tipT = 0.08f
        val valleyT = 0.32f

        path.reset()
        for (i in 0 until points) {
            val aTip = -PI / 2.0 + i * step
            val aValley = aTip + step * 0.5
            val aPrevValley = aTip - step * 0.5
            val aNextTip = aTip + step

            val tipX = cx + outerRadius * cos(aTip).toFloat()
            val tipY = cy + outerRadius * sin(aTip).toFloat()
            val valX = cx + innerRadius * cos(aValley).toFloat()
            val valY = cy + innerRadius * sin(aValley).toFloat()
            val prevValX = cx + innerRadius * cos(aPrevValley).toFloat()
            val prevValY = cy + innerRadius * sin(aPrevValley).toFloat()
            val nextTipX = cx + outerRadius * cos(aNextTip).toFloat()
            val nextTipY = cy + outerRadius * sin(aNextTip).toFloat()

            val pTipStartX = prevValX + (tipX - prevValX) * (1f - tipT)
            val pTipStartY = prevValY + (tipY - prevValY) * (1f - tipT)
            val pTipEndX = tipX + (valX - tipX) * tipT
            val pTipEndY = tipY + (valY - tipY) * tipT

            val pValStartX = tipX + (valX - tipX) * (1f - valleyT)
            val pValStartY = tipY + (valY - tipY) * (1f - valleyT)
            val pValEndX = valX + (nextTipX - valX) * valleyT
            val pValEndY = valY + (nextTipY - valY) * valleyT

            if (i == 0) {
                path.moveTo(pTipStartX, pTipStartY)
            } else {
                path.lineTo(pTipStartX, pTipStartY)
            }
            path.quadTo(tipX, tipY, pTipEndX, pTipEndY)
            path.lineTo(pValStartX, pValStartY)
            path.quadTo(valX, valY, pValEndX, pValEndY)
        }
        path.close()
    }

    private companion object {
        const val BOUNCE_STIFFNESS = M3EMotion.BOARD_BOUNCE_STIFFNESS
        const val BOUNCE_DAMPING_RATIO = M3EMotion.BOARD_BOUNCE_DAMPING
        const val BOUNCE_DURATION_SECONDS = 0.36f
        const val BOUNCE_STAGGER_SECONDS = 0.008f
        const val BOUNCE_MAX_STAGGER_SECONDS = 0.08f
        const val BOUNCE_SETTLE_CUTOFF = 0.0015f
        const val REVEAL_START_SCALE = 0.72f
        const val FLAG_START_SCALE = 0.5f
    }
}
