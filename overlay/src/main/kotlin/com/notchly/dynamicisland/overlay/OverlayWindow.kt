package com.notchly.dynamicisland.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Shader
import android.hardware.display.DisplayManager
import android.os.Build
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.widget.FrameLayout
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.notchly.dynamicisland.core.CameraBox
import com.notchly.dynamicisland.core.FaceStyle
import com.notchly.dynamicisland.core.Feature
import com.notchly.dynamicisland.core.IslandShape
import com.notchly.dynamicisland.core.IslandStyle
import com.notchly.dynamicisland.core.Placement
import com.notchly.dynamicisland.core.Placements
import com.notchly.dynamicisland.core.Side
import com.notchly.dynamicisland.data.SettingsRepository
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Jendela island. Ukurannya mengikuti isi (WRAP_CONTENT) sehingga sentuhan di luar kapsul
 * tetap diteruskan ke aplikasi lain.
 */
class OverlayWindow(private val context: Context, private val type: Int) : LifecycleOwner, SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry

    private val windows = context.getSystemService(WindowManager::class.java)
    private var root: FrameLayout? = null
    private var content: ComposeView? = null
    private val placement = mutableStateOf(Placement(Side.CENTER, 0, 0, 0))

    /**
     * Selama bentuk island berubah, jendela dibuat tetap selebar layar ("panggung") supaya sistem tidak
     * perlu mengubah ukuran jendela di setiap frame; itulah sumber animasi yang patah-patah.
     */
    private var stage = false
    private var stageHeight = 0
    private var shape: List<Any?> = emptyList()

    /** Buram latar berat bagi GPU, jadi baru dinyalakan setelah kartu selesai terbuka. */
    private var blurReady = true
    private val allowBlur = Runnable {
        blurReady = true
        refresh()
    }
    private val settle = Runnable {
        stageHeight = 0
        stage = false
        refresh()
    }

    private val params = LayoutParams(
        LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, type,
        BASE_FLAGS or LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT,
    ).apply {
        if (Build.VERSION.SDK_INT >= 28) {
            layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        if (Build.VERSION.SDK_INT >= 30) {
            layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            fitInsetsTypes = 0
        }
        title = "IslandX Neo"
        // Sistem menganimasikan jendela yang berpindah. Saat lebarnya berubah, itu membuat island
        // tampak meluncur dari samping, jadi dimatikan.
        if (Build.VERSION.SDK_INT >= 34) setCanPlayMoveAnimation(false)
        else runCatching {
            // Belum ada API publik sebelum Android 14: bendera "tanpa animasi pindah".
            val field = LayoutParams::class.java.getField("privateFlags")
            field.setInt(this, field.getInt(this) or 0x40)
        }
    }

    /** @return false bila sistem menolak jendela (izin dicabut). */
    @SuppressLint("ClickableViewAccessibility")
    fun show(): Boolean {
        if (root != null) return true
        saved.performAttach()
        saved.performRestore(null)
        registry.currentState = Lifecycle.State.RESUMED
        val frame = object : FrameLayout(context) {
            // Jendela WRAP_CONTENT dibatasi Android selebar dialog (320 dp); beri batas selebar layar
            // agar island yang diperbesar tidak terpotong.
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) = super.onMeasure(
                if (params.width != LayoutParams.WRAP_CONTENT) widthMeasureSpec
                else MeasureSpec.makeMeasureSpec(resources.displayMetrics.widthPixels, MeasureSpec.AT_MOST),
                heightMeasureSpec,
            )

            override fun onDraw(canvas: Canvas) = drawVeil(canvas, width)

            override fun onConfigurationChanged(newConfig: Configuration) {
                super.onConfigurationChanged(newConfig)
                post { refresh() }
            }
        }
        frame.setWillNotDraw(false)
        frame.setViewTreeLifecycleOwner(this)
        frame.setViewTreeSavedStateRegistryOwner(this)
        // Isi selalu seukuran dirinya dan ditempatkan oleh FrameLayout, sehingga posisinya tetap benar
        // pada frame yang sama ketika jendela melebar. clipChildren mati agar pantulan pegas tidak terpotong.
        val view = ComposeView(context).apply {
            clipChildren = false
            setContent { Island(placement.value, ::openSelf) }
        }
        frame.clipChildren = false
        frame.addView(view, FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        content = view
        frame.setOnTouchListener { _, event ->
            // Di dalam panggung, ketukan pada ruang kosong juga dianggap ketukan di luar kartu.
            val outside = event.action == MotionEvent.ACTION_OUTSIDE || (stage && event.action == MotionEvent.ACTION_DOWN)
            if (outside && !IslandHub.replying.value) IslandHub.manager.collapse()
            false
        }
        try {
            windows.addView(frame, params)
        } catch (_: RuntimeException) {
            registry.currentState = Lifecycle.State.DESTROYED
            return false
        }
        root = frame
        if (Build.VERSION.SDK_INT == 28) frame.post { refresh() }
        lifecycleScope.launch {
            combine(
                SettingsRepository.config, IslandHub.state, IslandHub.replying, IslandHub.foregroundApp, IslandHub.locked,
            ) { _ -> }.collect { refresh() }
        }
        return true
    }

    fun hide() {
        val view = root ?: return
        root = null
        view.removeCallbacks(settle)
        view.removeCallbacks(allowBlur)
        blurReady = true
        stage = false
        stageHeight = 0
        shape = emptyList()
        veilAnimator?.cancel()
        veilOn = false
        veilAlpha = 0f
        params.width = LayoutParams.WRAP_CONTENT
        params.height = LayoutParams.WRAP_CONTENT
        registry.currentState = Lifecycle.State.DESTROYED
        runCatching { windows.removeViewImmediate(view) }
    }

    private var veilAlpha = 0f
    private var veilOn = false
    private var veilAnimator: ValueAnimator? = null

    private fun showVeil(view: View, on: Boolean) {
        if (on == veilOn) return
        veilOn = on
        veilAnimator?.cancel()
        veilAnimator = ValueAnimator.ofFloat(veilAlpha, if (on) 1f else 0f).apply {
            duration = 220
            addUpdateListener {
                veilAlpha = it.animatedValue as Float
                view.invalidate()
            }
            start()
        }
    }

    @SuppressLint("DiscouragedApi", "InternalInsetResource")
    private fun drawVeil(canvas: Canvas, width: Int) {
        if (veilAlpha <= 0f) return
        val resources = context.resources
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        val bar = if (id > 0) resources.getDimensionPixelSize(id) else (32 * resources.displayMetrics.density).toInt()
        val top = -params.y.toFloat()
        val bottom = top + bar + 18 * resources.displayMetrics.density
        val paint = Paint().apply {
            shader = LinearGradient(0f, top, 0f, bottom,
                intArrayOf(0xEB0A0D14.toInt(), 0xD60A0D14.toInt(), 0x000A0D14), floatArrayOf(0f, 0.62f, 1f), Shader.TileMode.CLAMP)
            alpha = (veilAlpha * 255).toInt()
        }
        canvas.drawRect(0f, top, width.toFloat(), bottom, paint)
    }

    private fun openSelf() {
        context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let { context.startActivity(it) }
    }

    private fun cutout(): CameraBox? {
        val rects = when {
            Build.VERSION.SDK_INT >= 29 -> context.getSystemService(DisplayManager::class.java)
                .getDisplay(Display.DEFAULT_DISPLAY).cutout?.boundingRects
            Build.VERSION.SDK_INT == 28 -> root?.rootWindowInsets?.displayCutout?.boundingRects
            else -> null
        }.orEmpty()
        // Hanya cutout di tepi atas. Dua lubang berdekatan digabung menjadi satu.
        val top = rects.filter { !it.isEmpty && it.top < 200 }
        val first = top.minByOrNull { it.left } ?: return null
        val gap = (90 * context.resources.displayMetrics.density).toInt()
        val union = android.graphics.Rect(first)
        top.filter { it.left - first.right < gap }.forEach { union.union(it) }
        return CameraBox(union.left, union.top, union.right, union.bottom)
    }

    @Suppress("DEPRECATION")
    private fun refresh() {
        val view = root ?: return
        val config = SettingsRepository.config.value
        val metrics = DisplayMetrics()
        context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
            .getRealMetrics(metrics)
        val landscape = metrics.widthPixels > metrics.heightPixels
        val place = Placements.compute(metrics.widthPixels, metrics.density, if (landscape) null else cutout(), config)
        placement.value = place
        val state = IslandHub.state.value
        val current = state.current
        val event = current?.event
        val banner = event != null && event != Feature.FACE && event != Feature.UNLOCK && config.eventStyle(event).banner
        // Kartu besar, spanduk, dan wajah besar diletakkan di tengah layar.
        val centered = current != null && (state.expanded || banner ||
            event == Feature.FACE && config.faceStyle == FaceStyle.BIG)
        val side = if (centered) Side.CENTER else place.side
        params.gravity = (if (config.bottomMode) Gravity.BOTTOM else Gravity.TOP) or when (side) {
            Side.LEFT -> Gravity.LEFT
            Side.CENTER -> Gravity.CENTER_HORIZONTAL
            Side.RIGHT -> Gravity.RIGHT
        }
        // Isi diberi ruang GLOW_ROOM untuk cahaya tepi (2 dp di antaranya sudah dihitung di posisi).
        val room = ((GLOW_ROOM - 2) * metrics.density).toInt()
        params.x = if (centered) 0 else if (place.side == Side.CENTER) place.x else place.x - room
        // Bentuk notch menempel di tepi atas layar.
        val notch = config.shape == IslandShape.NOTCH && !config.bottomMode
        params.y = if (notch) -(GLOW_ROOM * metrics.density).toInt() else place.y - room
        // Status bar disamarkan saat kartu terbuka; hanya lapisan aksesibilitas yang berada di atasnya.
        val veil = config.barVeil && state.expanded && current != null && !config.bottomMode &&
            type == LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        var margin = 0
        if (veil && params.y > 0) {
            margin = params.y
            params.y = 0
        }
        showVeil(view, veil)
        content?.let { child ->
            val lp = child.layoutParams as FrameLayout.LayoutParams
            val gravity = params.gravity
            if (lp.gravity != gravity || lp.topMargin != margin) {
                lp.gravity = gravity
                lp.topMargin = margin
                child.layoutParams = lp
            }
        }
        updateStage(view, metrics, banner && !state.expanded)
        var flags = BASE_FLAGS
        if (!IslandHub.replying.value) flags = flags or LayoutParams.FLAG_NOT_FOCUSABLE
        // Buram latar hanya saat island diperbesar, di perangkat Android 12+ yang mendukungnya.
        if (Build.VERSION.SDK_INT >= 31) {
            val radius = when (config.expandedStyle) {
                IslandStyle.BLUR -> 48
                IslandStyle.GLASS -> config.glass.blur
                else -> 0
            }
            val blur = blurReady && state.expanded && state.current != null && radius > 0 && windows.isCrossWindowBlurEnabled
            if (blur) flags = flags or LayoutParams.FLAG_BLUR_BEHIND
            params.blurBehindRadius = if (blur) radius else 0
        }
        params.flags = flags
        params.softInputMode = LayoutParams.SOFT_INPUT_ADJUST_NOTHING
        val hidden = (config.hideLandscape && landscape) ||
            (!config.showOnLockScreen && IslandHub.locked.value) || IslandHub.foregroundApp.value in config.hiddenInApps
        view.visibility = if (hidden) View.GONE else View.VISIBLE
        runCatching { windows.updateViewLayout(view, params) }
    }

    private fun updateStage(view: View, metrics: DisplayMetrics, banner: Boolean) {
        val state = IslandHub.state.value
        val next = listOf(state.current?.id, state.expanded, state.others.map { it.id }, state.current?.progress == 1f)
        val animated = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
        if (next != shape && animated) {
            val wasExpanded = shape.getOrNull(1) == true
            if (state.expanded && !wasExpanded) {
                blurReady = false
                view.removeCallbacks(allowBlur)
                view.postDelayed(allowBlur, 500)
            }
            shape = next
            val wanted = if (state.expanded || wasExpanded) 480 else if (banner) 130 else 200
            stageHeight = maxOf(stageHeight, (wanted * metrics.density).toInt().coerceAtMost(metrics.heightPixels))
            stage = true
            view.removeCallbacks(settle)
            // Saat diperbesar panggung dipertahankan; ketuk di luar kartu tetap menutupnya.
            // Spanduk juga tetap selebar layar supaya bisa digeser pergi tanpa terpotong.
            view.removeCallbacks(settle)
            if (!state.expanded && !banner) view.postDelayed(settle, 900)
        }
        params.width = if (stage) metrics.widthPixels else LayoutParams.WRAP_CONTENT
        params.height = if (stage) stageHeight else LayoutParams.WRAP_CONTENT
    }

    private companion object {
        const val BASE_FLAGS = LayoutParams.FLAG_NOT_TOUCH_MODAL or LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            LayoutParams.FLAG_LAYOUT_NO_LIMITS or LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
            LayoutParams.FLAG_HARDWARE_ACCELERATED
    }
}
