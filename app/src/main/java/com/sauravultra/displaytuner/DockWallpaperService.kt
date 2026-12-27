package com.sauravultra.displaytuner

import android.graphics.Bitmap
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder

class DockWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = DockWallpaperEngine()

    inner class DockWallpaperEngine : Engine() {
        private var cachedBitmap: Bitmap? = null
        private var surfaceW = 0
        private var surfaceH = 0
        private var lastConfigSig = ""

        override fun onCreate(surfaceHolder: SurfaceHolder?) {
            super.onCreate(surfaceHolder)
            activeEngines += this
            AppLogger.log(this@DockWallpaperService, "WALLPAPER", "Engine created")
        }

        override fun onDestroy() {
            activeEngines -= this
            cachedBitmap?.recycle()
            cachedBitmap = null
            super.onDestroy()
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            surfaceW = width
            surfaceH = height
            cachedBitmap?.recycle()
            cachedBitmap = WallpaperBlurRenderer.loadScaledWallpaperBitmap(
                this@DockWallpaperService,
                width,
                height
            )
            lastConfigSig = ""
            redraw(forceReloadBitmap = false)
        }

        override fun onVisibilityChanged(visible: Boolean) {
            super.onVisibilityChanged(visible)
            if (visible) {
                redraw(forceReloadBitmap = false)
            }
        }

        fun redraw(forceReloadBitmap: Boolean) {
            val holder = surfaceHolder ?: return
            if (surfaceW <= 0 || surfaceH <= 0) return

            if (forceReloadBitmap) {
                cachedBitmap?.recycle()
                cachedBitmap = WallpaperBlurRenderer.loadScaledWallpaperBitmap(
                    this@DockWallpaperService,
                    surfaceW,
                    surfaceH
                )
                lastConfigSig = ""
            }

            val storedCfg = LauncherDockPrefs.load(this@DockWallpaperService)
            // The wallpaper sits beneath launcher icons, so the dock never tints them. A wallpaper
            // is only seen on the home screen anyway, so draw whenever behind-icons mode is on
            // (no dependency on the accessibility home detector, which can lag or be off).
            // Apps with see-through windows show the wallpaper too: when the home detector is
            // running, hide the dock whenever the home screen isn't in front.
            val homeVisible = !StatusBarOverlayService.isRunning() ||
                LauncherDockPrefs.isHomeVisible(this@DockWallpaperService)
            val drawDock = storedCfg.enabled && storedCfg.renderMode == DockRenderMode.WALLPAPER && homeVisible
            val cfg = if (drawDock) storedCfg else storedCfg.copy(enabled = false)
            val wallpaperTime = WallpaperBlurRenderer.getWallpaperFile(this@DockWallpaperService).lastModified()
            val sig = "${cfg.enabled}|${homeVisible}|${cfg.style.id}|${cfg.opacityPercent}|${cfg.blurRadius}|" +
                "${cfg.heightDp}|${cfg.bottomOffsetDp}|${cfg.horizontalMarginDp}|${cfg.cornerRadiusDp}|" +
                "${cfg.glassBorder}|${cfg.borderOpacityPercent}|${cfg.borderWidthDp}|$wallpaperTime|${surfaceW}x$surfaceH"
            if (sig == lastConfigSig && !forceReloadBitmap) return
            lastConfigSig = sig

            val canvas = runCatching { holder.lockHardwareCanvas() }.getOrNull()
                ?: runCatching { holder.lockCanvas() }.getOrNull()
                ?: return
            try {
                WallpaperBlurRenderer.drawDockGlassOnCanvas(
                    this@DockWallpaperService,
                    canvas,
                    surfaceW,
                    surfaceH,
                    cachedBitmap,
                    cfg
                )
            } finally {
                runCatching { holder.unlockCanvasAndPost(canvas) }
            }
        }
    }

    companion object {
        private val activeEngines = mutableSetOf<DockWallpaperEngine>()

        fun isActive(): Boolean = activeEngines.isNotEmpty()

        fun refreshIfRunning() {
            for (engine in activeEngines.toList()) {
                engine.redraw(forceReloadBitmap = true)
            }
        }
    }
}
