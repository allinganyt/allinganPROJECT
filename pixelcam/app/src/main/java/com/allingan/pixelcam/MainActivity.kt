package com.allingan.pixelcam

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.widget.*
import android.app.Activity
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.*
import androidx.camera.view.PreviewView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min

class MainActivity : Activity() {
    private lateinit var previewView: PreviewView
    private var imageCapture: ImageCapture? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var recording: Recording? = null
    private var camera: Camera? = null
    private var useFront = false
    private var flashOn = false
    private var videoMode = false
    private var zoomMin = 0.5f
    private val imageWorker = Executors.newSingleThreadExecutor()
    private var nativeReady = false
    private lateinit var zoomLabel: TextView
    private lateinit var statusLabel: TextView
    private lateinit var captureButton: Button
    private lateinit var zoomSeek: SeekBar
    private lateinit var modeButton: Button
    private lateinit var flashButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
        buildUi()
        nativeReady = try { System.loadLibrary("pixelcam_image"); true } catch (_: UnsatisfiedLinkError) { false }
        if (hasPermissions()) startCamera() else ActivityCompat.requestPermissions(
            this, arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO), 41
        )
    }

    private fun hasPermissions() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED &&
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun buildUi() {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.BLACK) }
        previewView = PreviewView(this).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
        root.addView(previewView, LinearLayout.LayoutParams(-1, 0, 1f))
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(16, 10, 16, 16); setBackgroundColor(Color.rgb(12, 12, 14))
        }
        statusLabel = label("PIXELCAM  •  PHOTO", 13, Color.LTGRAY)
        panel.addView(statusLabel)
        val top = row()
        flashButton = button("FLASH OFF") {
            flashOn = !flashOn
            flashButton.text = if (flashOn) "FLASH ON" else "FLASH OFF"
            imageCapture?.flashMode = if (flashOn) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
        }
        val flip = button("FLIP") { useFront = !useFront; startCamera() }
        val settings = button("SETTINGS") { showSettings() }
        top.addView(flashButton, weightParams()); top.addView(flip, weightParams()); top.addView(settings, weightParams())
        panel.addView(top)
        zoomLabel = label("1.0×", 19, Color.WHITE).apply { gravity = Gravity.CENTER }
        panel.addView(zoomLabel)
        zoomSeek = SeekBar(this).apply { max = 190; progress = 10 }
        zoomSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, user: Boolean) {
                val ratio = zoomMin + p / 20f
                camera?.cameraControl?.setZoomRatio(ratio)
                zoomLabel.text = String.format(Locale.US, "%.1f×", ratio)
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        panel.addView(zoomSeek)
        val actions = row().apply { gravity = Gravity.CENTER; setPadding(0, 8, 0, 0) }
        modeButton = button("PHOTO / VIDEO") {
            videoMode = !videoMode
            modeButton.text = if (videoMode) "VIDEO MODE" else "PHOTO MODE"
            statusLabel.text = if (videoMode) "PIXELCAM  •  VIDEO" else "PIXELCAM  •  PHOTO"
            captureButton.text = if (videoMode) "● REC" else "TAKE PHOTO"
        }
        captureButton = button("TAKE PHOTO") { if (videoMode) toggleVideo() else takePhoto() }
        actions.addView(modeButton, LinearLayout.LayoutParams(0, 54, 1f))
        actions.addView(Space(this), LinearLayout.LayoutParams(8, 1))
        actions.addView(captureButton, LinearLayout.LayoutParams(0, 54, 1.3f))
        panel.addView(actions)
        panel.addView(button("OPEN GALLERY") {
            val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
            intent.type = "image/*"; startActivity(intent)
        })
        root.addView(panel)
        setContentView(root)
    }

    private fun startCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            val provider = future.get()
            val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
            val capture = ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).setJpegQuality(98).build()
            val recorder = Recorder.Builder().setQualitySelector(QualitySelector.from(Quality.FHD)).build()
            val video = VideoCapture.withOutput(recorder)
            val selector = if (useFront) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
            try {
                provider.unbindAll()
                val useCaseGroup = UseCaseGroup.Builder()
                    .addUseCase(preview)
                    .addUseCase(capture)
                    .addUseCase(video)
                    .build()
                camera = provider.bindToLifecycle(this, selector, useCaseGroup)
                imageCapture = capture; videoCapture = video
                capture.flashMode = if (flashOn) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
                val state = camera?.cameraInfo?.zoomState?.value
                val minZoom = state?.minZoomRatio ?: 1f
                val maxZoom = min(state?.maxZoomRatio ?: 10f, 10f)
                zoomMin = max(0.5f, minZoom)
                zoomSeek.max = max(0, ((maxZoom - zoomMin) * 20f).toInt())
                val initial = 1f.coerceIn(zoomMin, maxZoom)
                zoomSeek.progress = ((initial - zoomMin) * 20f).toInt().coerceIn(0, zoomSeek.max)
                camera?.cameraControl?.setZoomRatio(initial)
                zoomLabel.text = String.format(Locale.US, "%.1f×", initial)
                statusLabel.text = "PIXELCAM  •  ${String.format(Locale.US, "%.1f–%.1f×", minZoom, maxZoom)}"
            } catch (e: Exception) {
                Toast.makeText(this, "Не удалось запустить камеру: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private external fun enhanceJpeg(input: ByteArray, amount: Float): ByteArray

    private fun takePhoto() {
        val capture = imageCapture ?: return
        val name = "PIXELCAM_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(System.currentTimeMillis()) + ".jpg"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name); put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/PIXELCAM")
        }
        val options = ImageCapture.OutputFileOptions.Builder(contentResolver, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values).build()
        capture.takePicture(options, ContextCompat.getMainExecutor(this), object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(result: ImageCapture.OutputFileResults) {
                Toast.makeText(this@MainActivity, "Оригинал сохранён", Toast.LENGTH_SHORT).show()
                val uri = result.savedUri
                if (uri != null && nativeReady) {
                    imageWorker.execute {
                        try {
                            val original = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@execute
                            val enhanced = enhanceJpeg(original, 0.65f)
                            if (enhanced.isNotEmpty()) {
                                val enhancedValues = ContentValues().apply {
                                    put(MediaStore.MediaColumns.DISPLAY_NAME, name.removeSuffix(".jpg") + "_DETAIL.jpg")
                                    put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                                    if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/PIXELCAM")
                                }
                                val outUri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, enhancedValues)
                                if (outUri != null) contentResolver.openOutputStream(outUri)?.use { it.write(enhanced) }
                                runOnUiThread { Toast.makeText(this@MainActivity, "Версия DETAIL создана. Оригинал сохранён.", Toast.LENGTH_LONG).show() }
                            }
                        } catch (_: Exception) {
                            runOnUiThread { Toast.makeText(this@MainActivity, "Не удалось улучшить копию; оригинал сохранён.", Toast.LENGTH_LONG).show() }
                        }
                    }
                } else if (!nativeReady) {
                    Toast.makeText(this@MainActivity, "Оригинал сохранён; Rust-модуль недоступен в этой сборке.", Toast.LENGTH_LONG).show()
                }
            }
            override fun onError(error: ImageCaptureException) {
                Toast.makeText(this@MainActivity, "Ошибка фото: ${error.message}", Toast.LENGTH_LONG).show()
            }
        })
    }

    private fun toggleVideo() {
        if (recording != null) { recording?.stop(); recording = null; captureButton.text = "● REC"; return }
        val vc = videoCapture ?: return
        val name = "PIXELCAM_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(System.currentTimeMillis()) + ".mp4"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name); put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/PIXELCAM")
        }
        var pending = vc.output.prepareRecording(this, MediaStoreOutputOptions.Builder(contentResolver, MediaStore.Video.Media.EXTERNAL_CONTENT_URI).setContentValues(values).build())
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) pending = pending.withAudioEnabled()
        recording = pending.start(ContextCompat.getMainExecutor(this)) { event ->
            if (event is VideoRecordEvent.Finalize) {
                recording = null; captureButton.text = "● REC"
                Toast.makeText(this, if (event.hasError()) "Ошибка записи видео" else "Видео сохранено", Toast.LENGTH_SHORT).show()
            }
        }
        captureButton.text = "■ STOP"
    }

    private fun showSettings() {
        val items = arrayOf("Экспокоррекция", "Качество фото: максимум", "О приложении")
        android.app.AlertDialog.Builder(this).setTitle("Настройки PIXELCAM").setItems(items) { _, which ->
            when (which) {
                0 -> showExposure()
                1 -> Toast.makeText(this, "Максимальное качество JPEG", Toast.LENGTH_SHORT).show()
                2 -> android.app.AlertDialog.Builder(this).setMessage("PIXELCAM 1.0\nНативная камера Android на CameraX. Оптические камеры и пределы зума зависят от устройства.").setPositiveButton("OK", null).show()
            }
        }.show()
    }

    private fun showExposure() {
        val info = camera?.cameraInfo ?: return
        val range = info.exposureState.exposureCompensationRange
        if (range.lower == 0 && range.upper == 0) {
            Toast.makeText(this, "Экспокоррекция не поддерживается", Toast.LENGTH_SHORT).show(); return
        }
        val seek = SeekBar(this).apply { max = range.upper - range.lower; progress = -range.lower }
        android.app.AlertDialog.Builder(this).setTitle("Экспокоррекция").setView(seek)
            .setPositiveButton("Применить") { _, _ -> camera?.cameraControl?.setExposureCompensationIndex(seek.progress + range.lower) }
            .setNegativeButton("Отмена", null).show()
    }

    private fun row() = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    private fun weightParams() = LinearLayout.LayoutParams(0, 46, 1f).apply { setMargins(3, 5, 3, 5) }
    private fun label(text: String, size: Int, color: Int) = TextView(this).apply {
        this.text = text; textSize = size.toFloat(); setTextColor(color); setPadding(4, 8, 4, 8)
    }
    private fun button(text: String, action: () -> Unit) = Button(this).apply {
        this.text = text; textSize = 11f; isAllCaps = false; setTextColor(Color.WHITE)
        setBackgroundColor(Color.rgb(38, 38, 42)); setOnClickListener { action() }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, results)
        if (requestCode == 41 && results.isNotEmpty() && results[0] == PackageManager.PERMISSION_GRANTED) startCamera()
        else Toast.makeText(this, "Для PIXELCAM нужен доступ к камере", Toast.LENGTH_LONG).show()
    }

    override fun onDestroy() {
        recording?.stop()
        imageWorker.shutdown()
        super.onDestroy()
    }
}
