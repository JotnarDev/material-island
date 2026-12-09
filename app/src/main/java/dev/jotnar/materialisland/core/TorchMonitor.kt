package dev.jotnar.materialisland.core

import android.content.Context
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import dev.jotnar.materialisland.data.SettingsStore
import dev.jotnar.materialisland.model.IslandAction
import dev.jotnar.materialisland.model.IslandItem
import dev.jotnar.materialisland.model.Kind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Indicador de linterna: mientras está encendida (desde la isla, los ajustes rápidos o cualquier app),
 * la isla lo muestra y deja apagarla con un toque. Android avisa de cada cambio con un TorchCallback.
 */
class TorchMonitor(private val ctx: Context) {
    private val cm = ctx.getSystemService(CameraManager::class.java)
    private val on = HashSet<String>()
    private var job: Job? = null

    private val callback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (enabled) on += cameraId else on -= cameraId
            update()
        }

        override fun onTorchModeUnavailable(cameraId: String) {
            // La cámara está en uso (la app de cámara la tomó): la linterna se apaga.
            on -= cameraId
            update()
        }
    }

    fun start() {
        cm?.registerTorchCallback(callback, Handler(Looper.getMainLooper()))
        job = CoroutineScope(Dispatchers.Main).launch {
            SettingsStore.flow.map { it.torchIndicator }.distinctUntilChanged().collect { update() }
        }
    }

    fun stop() {
        runCatching { cm?.unregisterTorchCallback(callback) }
        job?.cancel(); job = null
        IslandStore.remove(ID)
    }

    private fun update() {
        val lit = on.isNotEmpty()
        Actions.torchOn = lit
        if (!lit || !SettingsStore.current.torchIndicator) { IslandStore.remove(ID); return }
        IslandStore.upsert(
            IslandItem(
                id = ID, kind = Kind.TORCH, title = "Flashlight", text = "On", compactText = "On",
                actions = listOf(IslandAction("Turn off", null, onClick = { Actions.setTorch(ctx, false) })),
            ),
        )
    }

    companion object { const val ID = "sys:TORCH" }
}
