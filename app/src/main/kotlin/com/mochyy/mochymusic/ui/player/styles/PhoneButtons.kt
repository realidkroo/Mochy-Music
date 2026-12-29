// the phone's own bits a lock screen button can reach: its torch, its camera, and where the sound goes

package com.mochyy.mochymusic.ui.player.styles

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.MediaRouter2
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

internal object PhoneTorch {
    /** what the phone says, so a torch turned off from its own panel shows here too */
    var isOn by mutableStateOf(false)
        private set
    private var watching = false

    fun watch(context: Context) {
        if (watching) return
        val cameras = context.applicationContext.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return
        watching = runCatching {
            cameras.registerTorchCallback(
                object : CameraManager.TorchCallback() {
                    override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                        isOn = enabled
                    }
                },
                Handler(Looper.getMainLooper()),
            )
        }.isSuccess
    }

    fun toggle(context: Context) {
        watch(context)
        val cameras = context.applicationContext.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return
        // a phone without a light, or with the camera open somewhere, simply does nothing
        runCatching {
            val lit = cameras.cameraIdList.firstOrNull { cameras.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true } ?: return
            cameras.setTorchMode(lit, !isOn)
        }
    }
}

// the camera that opens over a locked phone, where the pictures already on it stay out of reach
internal fun openLockCamera(context: Context) {
    val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

// android's own list of speakers and headphones, the only one that comes up over the keyguard
internal fun openSystemOutputs(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && runCatching { MediaRouter2.getInstance(context).showSystemOutputSwitcher() }.getOrDefault(false)) return
    val ask = Intent("com.android.systemui.action.LAUNCH_MEDIA_OUTPUT_DIALOG")
        .setPackage("com.android.systemui")
        .putExtra("package_name", context.packageName)
    runCatching { context.sendBroadcast(ask) }
}
