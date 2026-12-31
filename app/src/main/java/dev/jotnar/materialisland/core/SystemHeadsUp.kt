package dev.jotnar.materialisland.core

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings

/**
 * Controla las notificaciones emergentes (heads-up) del sistema para que la isla sea la principal.
 * Escribir Settings.Global requiere WRITE_SECURE_SETTINGS, que solo se concede por ADB:
 *   adb shell pm grant dev.jotnar.materialisland android.permission.WRITE_SECURE_SETTINGS
 */
object SystemHeadsUp {
    private const val KEY = "heads_up_notifications_enabled"

    fun canWrite(ctx: Context) =
        ctx.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    fun isEnabled(ctx: Context) = Settings.Global.getInt(ctx.contentResolver, KEY, 1) == 1

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("headsup", Context.MODE_PRIVATE)

    /** Devuelve false si no hay permiso. Recuerda si los apagamos nosotros, para poder devolverlos. */
    fun setEnabled(ctx: Context, enabled: Boolean): Boolean {
        if (!canWrite(ctx)) return false
        val ok = runCatching { Settings.Global.putInt(ctx.contentResolver, KEY, if (enabled) 1 else 0) }.getOrDefault(false)
        if (ok) prefs(ctx).edit().putBoolean("offByUs", !enabled).apply()
        return ok
    }

    /**
     * Si la isla no está funcionando pero los emergentes siguen apagados por nosotros (la app se forzó a
     * detener, o el servicio murió sin llegar a onDestroy), los vuelve a encender. Se llama al arrancar el
     * proceso y al abrir la app; si el servicio está activo, él mismo los vuelve a apagar.
     */
    fun restoreIfOrphaned(ctx: Context, serviceRunning: Boolean) {
        if (serviceRunning || isEnabled(ctx)) return
        val ours = prefs(ctx).getBoolean("offByUs", false) ||
            dev.jotnar.materialisland.data.SettingsStore.current.islandIsPrimary
        if (ours) setEnabled(ctx, true)
    }

    /** Notificación de prioridad alta: sale emergente si el sistema tiene los heads-up activos. */
    fun postTest(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel("test", "Tests", NotificationManager.IMPORTANCE_HIGH))
        val n = Notification.Builder(ctx, "test")
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setContentTitle("Test notification")
            .setContentText("If you see it in a system pop-up card, system pop-ups are still on.")
            .setCategory(Notification.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .build()
        nm.notify(4242, n)
    }
}
