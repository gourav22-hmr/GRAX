package com.music.bitchord.playback

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object PrysmHapticEngine {

    private val _hapticsEnabled = MutableStateFlow(false)
    val hapticsEnabled: StateFlow<Boolean> = _hapticsEnabled.asStateFlow()

    private val _instaPunchEnabled = MutableStateFlow(false)
    val instaPunchEnabled: StateFlow<Boolean> = _instaPunchEnabled.asStateFlow()

    @Volatile
    private var vibrator: Vibrator? = null

    @Volatile
    private var supportsThud = false

    @Volatile
    private var supportsLowTick = false

    @Volatile
    private var lastPulseMs = 0L

    fun init(context: Context) {
        if (vibrator != null) return
        val appCtx = context.applicationContext
        val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (appCtx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appCtx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        vibrator = vib
        if (vib != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            supportsThud = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                vib.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_THUD)
            } else false
            supportsLowTick = vib.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_LOW_TICK)
        }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        _hapticsEnabled.value = enabled
        if (enabled) {
            fireKickPulse(strength = 0.55f, bypassCooldown = true)
        }
    }

    fun toggleHaptics(context: Context? = null) {
        if (context != null) init(context)
        setHapticsEnabled(!_hapticsEnabled.value)
    }

    fun setInstaPunchEnabled(enabled: Boolean) {
        _instaPunchEnabled.value = enabled
    }

    fun toggleInstaPunch() {
        _instaPunchEnabled.value = !_instaPunchEnabled.value
    }

    fun fireKickPulse(strength: Float, bypassCooldown: Boolean = false) {
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        val now = SystemClock.elapsedRealtime()
        if (!bypassCooldown && now - lastPulseMs < MIN_COOLDOWN_MS) return
        lastPulseMs = now

        val clamped = strength.coerceIn(0.20f, 1.0f)
        runCatching {
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && supportsThud -> {
                    val effect = VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, clamped)
                        .compose()
                    vib.vibrate(effect)
                }
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && supportsLowTick -> {
                    val effect = VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, clamped)
                        .compose()
                    vib.vibrate(effect)
                }
                else -> {
                    val amp = (65 + (clamped * 185f)).toInt().coerceIn(50, 255)
                    vib.vibrate(VibrationEffect.createOneShot(14L, amp))
                }
            }
        }
    }

    private const val MIN_COOLDOWN_MS = 115L
}
