package com.arslan.customanimator.service

import android.service.quicksettings.Tile
import com.arslan.customanimator.R
import com.arslan.customanimator.utils.MediaScanManager
import com.arslan.customanimator.utils.ShizukuHelper
import java.util.concurrent.atomic.AtomicBoolean

class MediaScanTileService : BaseTileService() {

    override suspend fun loadSpec(): TileSpec {
        val ready = ShizukuHelper.isShizukuAvailable() && ShizukuHelper.hasShizukuPermission()
        val subtitle = when {
            !MediaScanManager.isSupported() -> getString(R.string.media_scan_tile_subtitle_unsupported)
            !ready -> getString(R.string.terminal_tile_subtitle_no_shizuku)
            scanning.get() -> getString(R.string.media_scan_tile_subtitle_scanning)
            else -> null
        }
        val state = when {
            !MediaScanManager.isSupported() || !ready -> Tile.STATE_UNAVAILABLE
            scanning.get() -> Tile.STATE_ACTIVE
            else -> Tile.STATE_INACTIVE
        }
        return TileSpec(
            label = getString(R.string.media_scan_tile_label),
            icon = TileIcon.Res(R.drawable.ic_tile_perm_media),
            state = state,
            subtitle = subtitle
        )
    }

    override fun onClick() {
        super.onClick()
        if (!MediaScanManager.isSupported() || !scanning.compareAndSet(false, true)) return
        refresh()
        runTileAction {
            scan()
            scanning.set(false)
        }
    }

    private fun scan() {
        if (!ShizukuHelper.hasShizukuPermission()) {
            return toast(R.string.terminal_tile_needs_shizuku)
        }
        if (MediaScanManager.scanInternalStorage()) {
            toast(R.string.media_scan_done)
        } else {
            toastFailure()
        }
    }

    private companion object {
        val scanning = AtomicBoolean(false)
    }
}
