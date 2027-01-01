package com.notchly.dynamicisland.core

/** Persegi dalam piksel layar. */
data class CameraBox(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width get() = right - left
    val height get() = bottom - top
    val centerX get() = (left + right) / 2
    val centerY get() = (top + bottom) / 2
}

enum class Side { LEFT, CENTER, RIGHT }

/** [x] dihitung dari tepi sesuai [side] (atau dari tengah), [cameraDp] adalah ruang kosong untuk kamera. */
data class Placement(val side: Side, val x: Int, val y: Int, val cameraDp: Int)

object Placements {
    fun compute(screenWidth: Int, density: Float, camera: CameraBox?, config: Config): Placement {
        val d = { dp: Int -> (dp * density).toInt() }
        // Di bawah layar tidak ada kamera; y dihitung dari tepi bawah.
        if (config.bottomMode) return Placement(Side.CENTER, d(config.offsetX), d(config.topMargin + config.offsetY), 0)
        val side = when (config.cameraAlign) {
            CameraAlign.LEFT -> Side.LEFT
            CameraAlign.RIGHT -> Side.RIGHT
            CameraAlign.CENTER, CameraAlign.NONE -> Side.CENTER
            CameraAlign.AUTO -> when {
                camera == null -> Side.CENTER
                camera.centerX < screenWidth * 0.33 -> Side.LEFT
                camera.centerX > screenWidth * 0.67 -> Side.RIGHT
                else -> Side.CENTER
            }
        }
        val hasCamera = config.cameraAlign != CameraAlign.NONE &&
            (camera != null || config.cameraAlign != CameraAlign.AUTO)
        val detected = camera?.let { (it.width / density).toInt() } ?: 28
        val cameraDp = when {
            !hasCamera -> 0
            config.cameraWidth > 0 -> config.cameraWidth
            else -> detected.coerceIn(20, 140)
        }
        // Posisi horizontal: menempel pada kamera sebenarnya bila cocok dengan sisi yang dipilih.
        val x = when (side) {
            Side.CENTER -> {
                val real = camera?.takeIf { config.cameraAlign != CameraAlign.NONE &&
                    it.centerX in (screenWidth / 3)..(screenWidth * 2 / 3) }
                (real?.let { it.centerX - screenWidth / 2 } ?: 0) + d(config.offsetX)
            }
            Side.LEFT -> {
                val edge = camera?.takeIf { it.centerX < screenWidth * 0.33 }?.let { it.left - d(config.paddingLeft) } ?: d(8)
                edge.coerceAtLeast(0) + d(config.offsetX)
            }
            Side.RIGHT -> {
                val edge = camera?.takeIf { it.centerX > screenWidth * 0.67 }
                    ?.let { screenWidth - it.right - d(config.paddingRight) } ?: d(8)
                // Gravitasi kanan: nilai x positif bergerak ke kiri.
                edge.coerceAtLeast(0) - d(config.offsetX)
            }
        }
        val height = d(config.height * config.scale / 100)
        val y = if (hasCamera && camera != null) (camera.centerY - height / 2).coerceAtLeast(0) else d(config.topMargin)
        return Placement(side, x, y + d(config.offsetY), cameraDp)
    }
}
