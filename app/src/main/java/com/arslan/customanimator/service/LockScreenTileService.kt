package com.arslan.customanimator.service

import android.service.quicksettings.Tile
import com.arslan.customanimator.R
import com.arslan.customanimator.utils.ButtonActions
import com.arslan.customanimator.utils.ShizukuHelper

class LockScreenTileService : BaseTileService() {

    override suspend fun loadSpec(): TileSpec {
        val ready = ShizukuHelper.isShizukuAvailable() && ShizukuHelper.hasShizukuPermission()
        return TileSpec(
            label = getString(R.string.button_action_lock_screen),
            icon = TileIcon.Res(R.drawable.ic_tile_lock),
            state = if (ready) Tile.STATE_INACTIVE else Tile.STATE_UNAVAILABLE,
            subtitle = if (ready) null else getString(R.string.terminal_tile_subtitle_no_shizuku)
        )
    }

    override fun onClick() {
        super.onClick()
        runTileAction {
            if (!ShizukuHelper.hasShizukuPermission()) {
                return@runTileAction toast(R.string.terminal_tile_needs_shizuku)
            }
            if (!ButtonActions.Quick.LOCK_SCREEN.run(this)) {
                toastFailure()
            }
        }
    }
}
