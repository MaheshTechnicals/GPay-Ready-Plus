package com.gpayreadyplus

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.TileService

/** Quick Settings tile: one tap runs the fix and opens Google Pay (collapses the shade first). */
class FixTile : TileService() {
    override fun onClick() {
        super.onClick()
        val launch = Runnable {
            val i = Intent(this, DispatchActivity::class.java)
                .putExtra(DispatchActivity.EXTRA_TOKEN, GpayFix.dispatchToken(this))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (Build.VERSION.SDK_INT >= 34) {
                val pi = PendingIntent.getActivity(
                    this, 0, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                startActivityAndCollapse(pi)
            } else {
                @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated")
                startActivityAndCollapse(i)
            }
        }
        if (isLocked) unlockAndRun(launch) else launch.run()
    }
}
