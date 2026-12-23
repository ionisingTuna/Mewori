package com.mewori.app.feature.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class WidgetMidnightRefreshReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != MeworiWidgetRouter.ACTION_WIDGET_MIDNIGHT_REFRESH) return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                try {
                    withTimeoutOrNull(8_000L) {
                        MeworiWidgetRouter.updateAllNow(context)
                    }
                } catch (t: Throwable) {
                    if (t is kotlinx.coroutines.CancellationException) throw t
                }
                try {
                    MeworiWidgetRouter.scheduleMidnightRefreshNow(context)
                } catch (t: Throwable) {
                    if (t is kotlinx.coroutines.CancellationException) throw t
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
