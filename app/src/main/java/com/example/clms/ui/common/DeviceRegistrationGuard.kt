package com.example.clms.ui.common

import android.content.Intent
import androidx.appcompat.app.AppCompatActivity
import com.example.clms.data.local.SessionStore
import com.example.clms.domain.model.PairedDeviceSession
import com.example.clms.service.LocationTrackingService
import com.example.clms.service.TrackingRepository
import com.example.clms.ui.login.LoginActivity

/**
 * Enforces that only a completely registered child device can open post-login screens.
 */
object DeviceRegistrationGuard {

    /**
     * Returns the complete [PairedDeviceSession], or clears partial state, stops tracking, and
     * redirects to [LoginActivity] (where mandatory registration/shutdown runs).
     */
    fun ensureRegisteredOrRedirect(
        activity: AppCompatActivity,
        sessionStore: SessionStore
    ): PairedDeviceSession? {
        val paired = sessionStore.getPairedDevice()
        if (paired == null || !paired.isComplete()) {
            redirectToMandatoryGate(activity, sessionStore)
            return null
        }
        TrackingRepository.updatePairedDevice(paired)
        return paired
    }

    fun redirectToMandatoryGate(
        activity: AppCompatActivity,
        sessionStore: SessionStore
    ) {
        sessionStore.clearPairedDevice()
        TrackingRepository.resetSessionMetrics()
        runCatching { activity.stopService(LocationTrackingService.stopIntent(activity)) }
        val intent = Intent(activity, LoginActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        activity.startActivity(intent)
        activity.finish()
    }
}
