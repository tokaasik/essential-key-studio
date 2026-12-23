package dev.tokaasik.essentialkeystudio

import android.Manifest
import android.content.pm.PackageManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.app.NotificationManager
import android.provider.MediaStore
import android.util.Log

enum class PressGesture(val preferenceKey: String, val title: String, val hint: String) {
    SINGLE("single", "Single press", "Quick tap"),
    DOUBLE("double", "Double press", "Two quick taps"),
    TRIPLE("triple", "Triple press", "Three quick taps"),
    HOLD("hold", "Press & hold", "Keep it down")
}

object RemapPrefs {
    private const val FILE = "essential_key_remaps"
    private const val TARGET_KEY = "target_key_code"
    private const val LEARNING = "learning_key"
    private const val TORCH_ENABLED = "torch_enabled"

    fun action(context: Context, gesture: PressGesture): String =
        prefs(context).getString(gesture.preferenceKey, "none") ?: "none"

    fun setAction(context: Context, gesture: PressGesture, action: String) {
        prefs(context).edit().putString(gesture.preferenceKey, action).apply()
    }

    fun targetKeyCode(context: Context): Int =
        prefs(context).getInt(TARGET_KEY, NO_TARGET_KEY)

    fun saveTargetKeyCode(context: Context, keyCode: Int) {
        prefs(context).edit().putInt(TARGET_KEY, keyCode).apply()
    }

    fun isLearning(context: Context): Boolean =
        prefs(context).getBoolean(LEARNING, false)

    fun setLearning(context: Context, learning: Boolean) {
        prefs(context).edit().putBoolean(LEARNING, learning).apply()
    }

    fun runAction(context: Context, action: String) {
        when (action) {
            "torch" -> {
                toggleTorch(context)
                return
            }
            "dnd" -> {
                toggleDnd(context)
                return
            }
            "mute" -> {
                toggleMute(context)
                return
            }
        }

        val intent = when {
            action == "camera" -> Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
            action == "browser" -> Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com"))
            action.startsWith("app:") -> context.packageManager.getLaunchIntentForPackage(action.removePrefix("app:"))
            else -> null
        }
        if (intent == null) {
            if (action.startsWith("app:")) {
                Log.w("EssentialKeyStudio", "No launch activity available for action: $action")
            }
            return
        }

        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (error: android.content.ActivityNotFoundException) {
            Log.w("EssentialKeyStudio", "No activity available for action: $action", error)
        } catch (error: SecurityException) {
            Log.e("EssentialKeyStudio", "Permission denied for action: $action", error)
        }
    }

    private fun toggleTorch(context: Context) {
        if (context.checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            Log.e("EssentialKeyStudio", "Torch shortcut needs Camera permission. Reassign it after granting permission.")
            return
        }

        try {
            val cameraManager = context.getSystemService(CameraManager::class.java)
            val cameraId = cameraManager.cameraIdList.firstOrNull { id ->
                cameraManager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            if (cameraId == null) {
                Log.e("EssentialKeyStudio", "No camera flash is available for the torch shortcut.")
                return
            }
            val torchOn = prefs(context).getBoolean(TORCH_ENABLED, false)
            cameraManager.setTorchMode(cameraId, !torchOn)
            prefs(context).edit().putBoolean(TORCH_ENABLED, !torchOn).apply()
        } catch (error: CameraAccessException) {
            Log.e("EssentialKeyStudio", "Unable to toggle the torch.", error)
        } catch (error: SecurityException) {
            Log.e("EssentialKeyStudio", "Camera permission is required to toggle the torch.", error)
        }
    }

    private fun toggleDnd(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!manager.isNotificationPolicyAccessGranted) {
            Log.e("EssentialKeyStudio", "Grant Do Not Disturb access in Android settings before using this shortcut.")
            return
        }
        try {
            manager.setInterruptionFilter(
                if (manager.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL) {
                    NotificationManager.INTERRUPTION_FILTER_PRIORITY
                } else {
                    NotificationManager.INTERRUPTION_FILTER_ALL
                }
            )
        } catch (error: SecurityException) {
            Log.e("EssentialKeyStudio", "Do Not Disturb access was revoked.", error)
        }
    }

    private fun toggleMute(context: Context) {
        val policyManager = context.getSystemService(NotificationManager::class.java)
        if (!policyManager.isNotificationPolicyAccessGranted) {
            Log.e("EssentialKeyStudio", "Grant Do Not Disturb access in Android settings before using this shortcut.")
            return
        }
        val audioManager = context.getSystemService(AudioManager::class.java)
        try {
            audioManager.ringerMode = if (audioManager.ringerMode == AudioManager.RINGER_MODE_NORMAL) {
                AudioManager.RINGER_MODE_SILENT
            } else {
                AudioManager.RINGER_MODE_NORMAL
            }
        } catch (error: SecurityException) {
            Log.e("EssentialKeyStudio", "Do Not Disturb access was revoked.", error)
        }
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    const val NO_TARGET_KEY = -1
}
