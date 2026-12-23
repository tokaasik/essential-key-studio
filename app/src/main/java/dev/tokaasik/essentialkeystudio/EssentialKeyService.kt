package dev.tokaasik.essentialkeystudio

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

class EssentialKeyService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private var pendingTaps = 0
    private var holdTriggered = false
    private var keyIsDown = false
    private var learningKeyCode: Int? = null
    private var pendingTapDispatch: Runnable? = null
    private var holdDispatch: Runnable? = null

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() {
        clearPendingGestures()
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val keyCode = event.keyCode
        if (!isPossibleEssentialKey(keyCode)) return false

        if (learningKeyCode == keyCode) {
            if (event.action == KeyEvent.ACTION_UP) learningKeyCode = null
            return false
        }

        if (RemapPrefs.isLearning(this)) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                RemapPrefs.saveTargetKeyCode(this, keyCode)
                RemapPrefs.setLearning(this, false)
                learningKeyCode = keyCode
                sendBroadcast(
                    android.content.Intent(ACTION_KEY_LEARNED)
                        .setPackage(packageName)
                        .putExtra(EXTRA_KEY_CODE, keyCode)
                )
            }
            return false
        }

        val targetKeyCode = RemapPrefs.targetKeyCode(this)
        if (targetKeyCode == RemapPrefs.NO_TARGET_KEY || keyCode != targetKeyCode) return false

        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (event.repeatCount != 0 || keyIsDown) return true
                keyIsDown = true
                holdTriggered = false
                pendingTapDispatch?.let(handler::removeCallbacks)
                pendingTapDispatch = null
                holdDispatch = Runnable {
                    holdTriggered = true
                    dispatchPendingTaps()
                    RemapPrefs.runAction(this, RemapPrefs.action(this, PressGesture.HOLD))
                }.also { handler.postDelayed(it, HOLD_TIMEOUT_MS) }
            }

            KeyEvent.ACTION_UP -> {
                if (!keyIsDown) return true
                keyIsDown = false
                holdDispatch?.let(handler::removeCallbacks)
                holdDispatch = null
                if (!holdTriggered) {
                    pendingTaps++
                    pendingTapDispatch?.let(handler::removeCallbacks)
                    pendingTapDispatch = Runnable {
                        dispatchPendingTaps()
                    }.also { handler.postDelayed(it, TAP_TIMEOUT_MS) }
                }
                holdTriggered = false
            }
        }
        return true
    }

    override fun onDestroy() {
        clearPendingGestures()
        super.onDestroy()
    }

    private fun clearPendingGestures() {
        pendingTapDispatch?.let(handler::removeCallbacks)
        holdDispatch?.let(handler::removeCallbacks)
        pendingTapDispatch = null
        holdDispatch = null
        pendingTaps = 0
        keyIsDown = false
        holdTriggered = false
    }

    private fun dispatchPendingTaps() {
        if (pendingTaps == 0) return
        val gesture = when (pendingTaps) {
            1 -> PressGesture.SINGLE
            2 -> PressGesture.DOUBLE
            else -> PressGesture.TRIPLE
        }
        pendingTaps = 0
        pendingTapDispatch = null
        RemapPrefs.runAction(this, RemapPrefs.action(this, gesture))
    }

    private fun isPossibleEssentialKey(keyCode: Int): Boolean = keyCode !in BLOCKED_KEY_CODES

    companion object {
        const val ACTION_KEY_LEARNED = "dev.tokaasik.essentialkeystudio.KEY_LEARNED"
        const val EXTRA_KEY_CODE = "key_code"
        private const val HOLD_TIMEOUT_MS = 550L
        private const val TAP_TIMEOUT_MS = 360L
        private val BLOCKED_KEY_CODES = setOf(
            KeyEvent.KEYCODE_VOLUME_UP,
            KeyEvent.KEYCODE_VOLUME_DOWN,
            KeyEvent.KEYCODE_VOLUME_MUTE,
            KeyEvent.KEYCODE_POWER,
            KeyEvent.KEYCODE_HOME,
            KeyEvent.KEYCODE_BACK,
            KeyEvent.KEYCODE_MENU,
            KeyEvent.KEYCODE_APP_SWITCH,
            KeyEvent.KEYCODE_CAMERA
        )
    }
}
