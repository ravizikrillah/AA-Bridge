package dev.caraalink.service

import android.content.Context
import android.content.Intent
import dev.caraalink.connection.CarLink
import dev.caraalink.connection.ConnectionSnapshot
import dev.caraalink.connection.ConnectionStateHolder
import dev.caraalink.connection.WirelessPhase
import dev.caraalink.ui.isCarConnected
import dev.caraalink.ui.startHotspot
import dev.caraalink.ui.tryStartUsbCable

object ConnectToggle {

    fun linkActive(snapshot: ConnectionSnapshot): Boolean =
        snapshot.phase.isCarConnected() ||
            snapshot.wireless == WirelessPhase.WAITING_HOTSPOT ||
            snapshot.wireless == WirelessPhase.SEARCHING ||
            snapshot.wireless == WirelessPhase.CONNECTING

    fun needsApp(context: Context): Boolean = false

    fun toggle(context: Context) {
        val snapshot = ConnectionStateHolder.snapshot
        if (linkActive(snapshot)) {
            context.startService(
                Intent(context, UsbLinkForegroundService::class.java)
                    .setAction(UsbLinkForegroundService.ACTION_STOP),
            )
            return
        }
        if (!tryStartUsbCable(context)) {
            startHotspot(context)
        }
    }
}
