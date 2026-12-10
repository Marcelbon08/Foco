package com.marcel.foco

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent

/**
 * Servicio de accesibilidad: detecta qué app se abre y, si está bloqueada
 * (por una sesión o por un horario), te manda al inicio y muestra la pantalla de bloqueo.
 */
class BlockerService : AccessibilityService() {

    private val store by lazy { Store(this) }
    private var lastPkg: String? = null
    private var lastTime = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) return

        store.settle()
        if (!store.isBlocking()) return

        val blocked = pkg in store.blockedApps ||
            (store.blocksSettingsNow() && pkg in PROTECTED_PACKAGES)
        if (!blocked) return

        // Cuenta un intento por app cada pocos segundos (una app lanza varios eventos al abrirse)
        val now = SystemClock.elapsedRealtime()
        if (pkg != lastPkg || now - lastTime > 3000) {
            store.attempts = store.attempts + 1
        }
        lastPkg = pkg
        lastTime = now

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
