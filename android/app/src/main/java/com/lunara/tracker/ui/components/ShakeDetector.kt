package com.lunara.tracker.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.io.ByteArrayOutputStream
import kotlin.math.sqrt

data class CapturedScreenshot(
    val preview: Bitmap,
    val jpegBytes: ByteArray
)

@Composable
fun ShakeToFeedbackEffect(
    enabled: Boolean,
    onShakeDetected: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(context, lifecycleOwner, enabled) {
        if (!enabled) {
            return@DisposableEffect onDispose {}
        }

        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sensorManager == null || accelerometer == null) {
            return@DisposableEffect onDispose {}
        }

        var lastShakeMs = 0L
        var consecutiveHits = 0
        var lastHitMs = 0L

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val gX = event.values[0] / SensorManager.GRAVITY_EARTH
                val gY = event.values[1] / SensorManager.GRAVITY_EARTH
                val gZ = event.values[2] / SensorManager.GRAVITY_EARTH
                val gForce = sqrt((gX * gX + gY * gY + gZ * gZ).toDouble())
                val now = System.currentTimeMillis()
                if (gForce > 2.65) {
                    if (now - lastHitMs < 600L) {
                        consecutiveHits += 1
                    } else {
                        consecutiveHits = 1
                    }
                    lastHitMs = now
                    if (consecutiveHits >= 2 && now - lastShakeMs > 3_500L) {
                        lastShakeMs = now
                        consecutiveHits = 0
                        onShakeDetected()
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    sensorManager.registerListener(listener, accelerometer, SensorManager.SENSOR_DELAY_UI)
                }
                Lifecycle.Event.ON_PAUSE -> {
                    sensorManager.unregisterListener(listener)
                }
                else -> Unit
            }
        }

        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            sensorManager.registerListener(listener, accelerometer, SensorManager.SENSOR_DELAY_UI)
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            sensorManager.unregisterListener(listener)
        }
    }
}

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun captureActivityScreenshot(
    activity: Activity,
    onResult: (CapturedScreenshot?) -> Unit
) {
    val window = activity.window ?: run {
        onResult(null)
        return
    }
    val decorView = window.decorView
    val width = decorView.width
    val height = decorView.height
    if (width <= 0 || height <= 0) {
        onResult(null)
        return
    }

    val rawBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    runCatching {
        PixelCopy.request(
            window,
            rawBitmap,
            { copyResult ->
                if (copyResult == PixelCopy.SUCCESS) {
                    val scaled = scaleBitmapForUpload(rawBitmap, maxWidth = 900)
                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, 78, out)
                    onResult(CapturedScreenshot(preview = scaled, jpegBytes = out.toByteArray()))
                } else {
                    rawBitmap.recycle()
                    onResult(null)
                }
            },
            Handler(Looper.getMainLooper())
        )
    }.onFailure {
        rawBitmap.recycle()
        onResult(null)
    }
}

private fun scaleBitmapForUpload(source: Bitmap, maxWidth: Int): Bitmap {
    if (source.width <= maxWidth) return source
    val ratio = maxWidth.toFloat() / source.width.toFloat()
    val targetHeight = (source.height * ratio).toInt().coerceAtLeast(1)
    val scaled = Bitmap.createScaledBitmap(source, maxWidth, targetHeight, true)
    if (scaled !== source) {
        source.recycle()
    }
    return scaled
}
