package com.marcel.foco

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent

/**
 * Servicio de accesibilidad: detecta qué app se abre y, si está bloqueada
 * durante una sesión, te manda al inicio y muestra la pantalla de bloqueo.
 */
class BlockerService : AccessibilityService() {

    private val store by lazy { Store(this) }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) return
        if (!store.isActive()) return

        val blocked = pkg in store.blockedApps ||
            (store.strict && store.blockSettings && pkg in PROTECTED_PACKAGES)
        if (!blocked) return

        performGlobalAction(GLOBAL_ACTION_HOME)
        val intent = Intent(this, BlockActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(BlockActivity.EXTRA_PACKAGE, pkg)
        startActivity(intent)
    }

    override fun onInterrupt() {}

    companion object {
        /** Ajustes y desinstalador: así no puedes quitar el permiso ni borrar la app a mitad de sesión. */
        val PROTECTED_PACKAGES = setOf(
            "com.android.settings",
            "com.android.packageinstaller",
            "com.google.android.packageinstaller",
            "com.samsung.android.packageinstaller",
            "com.miui.securitycenter",
        )
    }
}
