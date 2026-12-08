package com.ios27.island.hardware

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Hardware-backed flashlight state; external Quick Settings and lock-screen changes arrive through TorchCallback. */
class SystemTorchMonitor(context: Context) : AutoCloseable {
    private val cameraManager = context.applicationContext.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private val rearCameraId: String? = runCatching {
        cameraManager.cameraIdList.firstOrNull { id ->
            val characteristics = cameraManager.getCameraCharacteristics(id)
            characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                characteristics.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
        }
    }.getOrNull()
    private val _enabled = MutableStateFlow(false)
    val enabled = _enabled.asStateFlow()
    private val _available = MutableStateFlow(rearCameraId != null)
    val available = _available.asStateFlow()
    private val _strength = MutableStateFlow(1)
    val strength = _strength.asStateFlow()
    private val _maximumStrength = MutableStateFlow(1)
    val maximumStrength = _maximumStrength.asStateFlow()

    private val callback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId == rearCameraId) {
                _available.value = true
                _enabled.value = enabled
            }
        }
        override fun onTorchModeUnavailable(cameraId: String) {
            if (cameraId == rearCameraId) {
                _available.value = false
                _enabled.value = false
            }
        }
        @RequiresApi(Build.VERSION_CODES.TIRAMISU)
        override fun onTorchStrengthLevelChanged(cameraId: String, newStrengthLevel: Int) {
            if (cameraId == rearCameraId) _strength.value = newStrengthLevel.coerceAtLeast(1)
        }
    }

    init {
        if (rearCameraId != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                _maximumStrength.value = runCatching {
                    cameraManager.getCameraCharacteristics(rearCameraId)
                        .get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1
                }.getOrDefault(1).coerceAtLeast(1)
            }
            cameraManager.registerTorchCallback(callback, Handler(Looper.getMainLooper()))
        }
    }

    fun toggle(): Result<Unit> = setEnabled(!_enabled.value)

    fun setEnabled(value: Boolean): Result<Unit> = runCatching {
        val id = checkNotNull(rearCameraId) { "No rear flash is available" }
        cameraManager.setTorchMode(id, value)
    }

    fun setStrength(level: Int): Result<Unit> = runCatching {
        val id = checkNotNull(rearCameraId) { "No rear flash is available" }
        val capped = level.coerceIn(1, _maximumStrength.value)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            setTorchStrengthApi33(id, capped)
        } else {
            cameraManager.setTorchMode(id, true)
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun setTorchStrengthApi33(cameraId: String, level: Int) {
        cameraManager.turnOnTorchWithStrengthLevel(cameraId, level)
    }

    override fun close() {
        runCatching { cameraManager.unregisterTorchCallback(callback) }
    }
}
