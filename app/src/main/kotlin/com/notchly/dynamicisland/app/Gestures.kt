package com.notchly.dynamicisland.app

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.unit.dp
import com.notchly.dynamicisland.core.Gesture
import com.notchly.dynamicisland.core.GestureAction
import com.notchly.dynamicisland.core.defaultGestures
import com.notchly.dynamicisland.data.SettingsRepository
import kotlin.math.abs

@Composable
fun GestureScreen() {
    val c by SettingsRepository.config.collectAsState()
    var last by remember { mutableStateOf("Coba gestur di sini") }
    fun show(g: Gesture) { last = "${g.label}: ${c.gesture(g).label}" }

    val base = LocalViewConfiguration.current
    val timing = remember(base, c.longPressMillis) {
        object : ViewConfiguration by base {
            override val longPressTimeoutMillis get() = c.longPressMillis.toLong()
        }
    }
    val threshold = with(LocalDensity.current) { (80 - c.touchSensitivity * 0.6f).dp.toPx() }

    CompositionLocalProvider(LocalViewConfiguration provides timing) {
        Box(
            Modifier.fillMaxWidth().height(96.dp).clip(CircleShape).background(Color.Black)
                .pointerInput(c.gestures, c.longPressMillis) {
                    detectTapGestures(
                        onTap = { show(Gesture.TAP) },
                        onDoubleTap = { show(Gesture.DOUBLE_TAP) },
                        onLongPress = { show(Gesture.LONG_PRESS) },
                    )
                }
                .pointerInput(c.gestures, threshold) {
                    var drag = Offset.Zero
                    detectDragGestures(
                        onDragStart = { drag = Offset.Zero },
                        onDragEnd = {
                            val horizontal = abs(drag.x) > abs(drag.y)
                            when {
                                horizontal && drag.x <= -threshold -> show(Gesture.SWIPE_LEFT)
                                horizontal && drag.x >= threshold -> show(Gesture.SWIPE_RIGHT)
                                !horizontal && drag.y <= -threshold -> show(Gesture.SWIPE_UP)
                                !horizontal && drag.y >= threshold -> show(Gesture.SWIPE_DOWN)
                            }
                        },
                    ) { change, amount -> change.consume(); drag += amount }
                },
            contentAlignment = Alignment.Center,
        ) { Text(last, color = Color.White) }
    }

    Section("Aksi tiap gestur") {
        Gesture.entries.forEach { gesture ->
            var open by remember { mutableStateOf(false) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(gesture.label, Modifier.weight(1f))
                Box {
                    OutlinedButton({ open = true }) { Text(c.gesture(gesture).label) }
                    DropdownMenu(open, { open = false }) {
                        GestureAction.entries.forEach { action ->
                            DropdownMenuItem({ Text(action.label) }, {
                                setConfig { it.copy(gestures = it.gestures + (gesture to action)) }
                                open = false
                            })
                        }
                    }
                }
            }
        }
        Note("Pilih Nonaktif untuk mematikan satu gestur.")
    }
    Section("Kepekaan") {
        Range("Kepekaan geser", c.touchSensitivity, 0..100, "%") { v -> setConfig { it.copy(touchSensitivity = v) } }
        Range("Durasi tekan lama", c.longPressMillis, 250..900, " ms") { v -> setConfig { it.copy(longPressMillis = v) } }
        Toggle("Getaran saat disentuh", c.haptics) { v -> setConfig { it.copy(haptics = v) } }
        OutlinedButton({ setConfig { it.copy(gestures = defaultGestures) } }) { Text("Gestur bawaan") }
    }
}
