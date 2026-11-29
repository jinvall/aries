package com.example.engine.recon

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.net.wifi.WifiManager
import android.os.Build
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.core.content.ContextCompat
import com.example.domain.model.AcousticSpectrumSnapshot
import com.example.domain.model.ExternalSdrAdapter
import com.example.domain.model.ExternalThermalCameraAdapter
import com.example.domain.model.HardwareDiagnostics
import com.example.domain.model.PermissionDiagnostic
import com.example.engine.mapping.ArMappingController
import com.example.engine.rf.WifiRttEngine
import com.example.engine.spatial.SensorFusionEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

data class OpticalHotspot(
    val normalizedX: Float,
    val normalizedY: Float,
    val peakLuminance: Int,
    val contrastRatio: Float
)

data class OpticalInspectionState(
    val hotspots: List<OpticalHotspot> = emptyList(),
    val meanLuminance: Float = 0f,
    val frameWidth: Int = 0,
    val frameHeight: Int = 0,
    val disclaimer: String = "Optical hotspot detection identifies specular reflections and bright LEDs only; it cannot reliably detect concealed cameras. Conventional handset cameras include IR-cut filters limiting infrared sensitivity."
)

/**
 * CameraX ImageAnalysis luminance & specular-glint analyzer (Sections 17.2 & 17.3).
 */
class OpticalInspectionAnalyzer : ImageAnalysis.Analyzer {
    private val _state = MutableStateFlow(OpticalInspectionState())
    val state: StateFlow<OpticalInspectionState> = _state.asStateFlow()

    override fun analyze(image: ImageProxy) {
        val yPlane = image.planes.firstOrNull()
        if (yPlane == null) {
            image.close()
            return
        }
        val buffer = yPlane.buffer
        val rowStride = yPlane.rowStride
        val width = image.width
        val height = image.height
        val step = 12
        var sum = 0L
        var samples = 0
        val candidates = mutableListOf<Triple<Int, Int, Int>>()

        var y = 0
        while (y < height) {
            var x = 0
            while (x < width) {
                val idx = y * rowStride + x
                if (idx < buffer.limit()) {
                    val lum = buffer.get(idx).toInt() and 0xFF
                    sum += lum
                    samples++
                    if (lum >= 242) {
                        candidates.add(Triple(x, y, lum))
                    }
                }
                x += step
            }
            y += step
        }

        val meanLum = if (samples > 0) sum.toFloat() / samples else 128f
        val hotspots = candidates
            .take(8)
            .map { (hx, hy, lum) ->
                OpticalHotspot(
                    normalizedX = hx.toFloat() / width.coerceAtLeast(1),
                    normalizedY = hy.toFloat() / height.coerceAtLeast(1),
                    peakLuminance = lum,
                    contrastRatio = lum / meanLum.coerceAtLeast(1f)
                )
            }
            .filter { it.contrastRatio >= 1.6f }

        _state.value = _state.value.copy(
            hotspots = hotspots,
            meanLuminance = meanLum,
            frameWidth = width,
            frameHeight = height
        )
        image.close()
    }
}

/**
 * Optional Acoustic Environmental FFT Module (Section 17.4).
 * Computes frequency-domain magnitude spectrum in memory; NEVER records audio files or speech.
 */
class AcousticSpectrumEngine(private val context: Context) {
    private val _spectrum = MutableStateFlow<AcousticSpectrumSnapshot?>(null)
    val spectrum: StateFlow<AcousticSpectrumSnapshot?> = _spectrum.asStateFlow()

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private var job: Job? = null

    fun hasAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun start(scope: CoroutineScope, fftSize: Int = 1024): Boolean {
        if (!hasAudioPermission()) return false
        if (_isRunning.value) return true

        val sampleRate = 44100
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(fftSize * 2)

        val recorder = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf
            )
        }.getOrNull() ?: return false

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            return false
        }

        _isRunning.value = true
        job = scope.launch(Dispatchers.Default) {
            val shortBuf = ShortArray(fftSize)
            runCatching { recorder.startRecording() }
            try {
                while (isActive && _isRunning.value) {
                    val read = recorder.read(shortBuf, 0, fftSize)
                    if (read == fftSize) {
                        _spectrum.value = computeFftSnapshot(shortBuf, sampleRate, fftSize)
                    }
                }
            } finally {
                runCatching { recorder.stop() }
                runCatching { recorder.release() }
                _isRunning.value = false
            }
        }
        return true
    }

    fun stop() {
        _isRunning.value = false
        job?.cancel()
        job = null
    }

    fun computeFftSnapshot(samples: ShortArray, sampleRate: Int, fftSize: Int): AcousticSpectrumSnapshot {
        val real = DoubleArray(fftSize)
        val imag = DoubleArray(fftSize)
        for (i in 0 until fftSize) {
            val hann = 0.5 * (1.0 - cos(2.0 * PI * i / (fftSize - 1)))
            real[i] = (samples[i] / 32768.0) * hann
        }
        fftRadix2(real, imag)

        val half = fftSize / 2
        val binsHz = ArrayList<Float>(64)
        val magsDb = ArrayList<Float>(64)
        var peakMag = -120f
        var peakHz = 0f

        val groupStep = (half / 64).coerceAtLeast(1)
        var i = 1
        while (i < half) {
            var maxBandDb = -120f
            var bandPeakHz = 0f
            for (k in i until minOf(i + groupStep, half)) {
                val mag = sqrt(real[k] * real[k] + imag[k] * imag[k]) / (fftSize / 2.0)
                val db = (20.0 * log10(mag.coerceAtLeast(1e-6))).toFloat()
                val hz = k.toFloat() * sampleRate / fftSize
                if (db > maxBandDb) {
                    maxBandDb = db
                    bandPeakHz = hz
                }
                if (db > peakMag) {
                    peakMag = db
                    peakHz = hz
                }
            }
            binsHz.add(bandPeakHz)
            magsDb.add(maxBandDb)
            i += groupStep
        }

        return AcousticSpectrumSnapshot(
            peakFrequencyHz = peakHz,
            peakDbFs = peakMag,
            binsHz = binsHz,
            magnitudesDb = magsDb,
            sampleRateHz = sampleRate,
            fftSize = fftSize
        )
    }

    private fun fftRadix2(real: DoubleArray, imag: DoubleArray) {
        val n = real.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = real[i]; real[i] = real[j]; real[j] = tr
                val ti = imag[i]; imag[i] = imag[j]; imag[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val ang = -2.0 * PI / len
            val wlenR = cos(ang)
            val wlenI = sin(ang)
            var i = 0
            while (i < n) {
                var wr = 1.0
                var wi = 0.0
                for (k in 0 until len / 2) {
                    val uR = real[i + k]
                    val uI = imag[i + k]
                    val vR = real[i + k + len / 2] * wr - imag[i + k + len / 2] * wi
                    val vI = real[i + k + len / 2] * wi + imag[i + k + len / 2] * wr
                    real[i + k] = uR + vR
                    imag[i + k] = uI + vI
                    real[i + k + len / 2] = uR - vR
                    imag[i + k + len / 2] = uI - vI
                    val nextWr = wr * wlenR - wi * wlenI
                    wi = wr * wlenI + wi * wlenR
                    wr = nextWr
                }
                i += len
            }
            len = len shl 1
        }
    }
}

class UnattachedThermalCameraAdapter : ExternalThermalCameraAdapter {
    override val adapterName: String = "External USB-C Thermal Camera Adapter (Not Connected)"
    override val isConnected: Boolean = false
    override fun getLimitationNotice(): String =
        "No external thermal camera detected. Conventional Android RGB cameras do NOT measure thermal radiation."
    override suspend fun readMaxMinTempCelsius(): Pair<Float, Float>? = null
}

class UnattachedSdrAdapter : ExternalSdrAdapter {
    override val adapterName: String = "External USB-OTG SDR Adapter (Not Connected)"
    override val isConnected: Boolean = false
    override val supportedFrequencyRangeHz: LongRange? = null
    override suspend fun captureSpectrumSlice(centerFreqHz: Long, bandwidthHz: Long): List<Float> = emptyList()
    override fun getLimitationNotice(): String =
        "External SDR hardware is optional and currently disconnected. Android handsets cannot perform arbitrary wideband SDR reception without external USB hardware."
}

class DiagnosticsInspector(
    private val context: Context,
    private val sensorEngine: SensorFusionEngine,
    private val arController: ArMappingController,
    private val rttEngine: WifiRttEngine
) {
    fun inspectHardware(): HardwareDiagnostics {
        val pm = context.packageManager
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val bm = context.applicationContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val lm = context.applicationContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

        val wifiSupported = pm.hasSystemFeature(PackageManager.FEATURE_WIFI)
        val wifi5 = wm?.is5GHzBandSupported == true
        val wifi6 = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) wm?.is6GHzBandSupported == true else false
        val bleSupported = pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)
        val bleExt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) bm?.adapter?.isLeExtendedAdvertisingSupported == true else false
        val btClassic = bm?.adapter != null
        val arState = arController.checkAvailability()
        val locEnabled = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) lm?.isLocationEnabled == true else true

        return HardwareDiagnostics(
            wifiSupported = wifiSupported,
            wifi5GhzSupported = wifi5,
            wifi6GhzSupported = wifi6,
            wifiRttSupported = rttEngine.isRttSupportedByHardware(),
            bleSupported = bleSupported,
            bleExtendedAdvSupported = bleExt,
            bluetoothClassicSupported = btClassic,
            arCoreStatus = arState.arCoreStatusMessage,
            cameraAvailable = pm.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY),
            microphoneAvailable = pm.hasSystemFeature(PackageManager.FEATURE_MICROPHONE),
            sensors = sensorEngine.getSensorCapabilities(),
            locationServicesEnabled = locEnabled,
            wifiScanThrottlingNote = "Android 9+ enforces foreground Wi-Fi scan throttling (max 4 scans / 2 min unless disabled in Developer Options)."
        )
    }

    fun inspectPermissions(): List<PermissionDiagnostic> {
        fun granted(perm: String) =
            ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED

        val list = mutableListOf(
            PermissionDiagnostic(
                permission = Manifest.permission.ACCESS_FINE_LOCATION,
                title = "Precise Location (Foreground)",
                rationale = "Required by Android 10+ to read Wi-Fi BSSID scan results and Wi-Fi RTT ranging.",
                granted = granted(Manifest.permission.ACCESS_FINE_LOCATION),
                requiredForCoreRf = true
            ),
            PermissionDiagnostic(
                permission = Manifest.permission.CAMERA,
                title = "Camera",
                rationale = "Used for optional ARCore / CameraX floor-plan mapping and optical lens-glint inspection.",
                granted = granted(Manifest.permission.CAMERA),
                requiredForCoreRf = false
            ),
            PermissionDiagnostic(
                permission = Manifest.permission.RECORD_AUDIO,
                title = "Microphone (Acoustic FFT)",
                rationale = "Used only when you manually start the Acoustic Spectrum module; never records speech.",
                granted = granted(Manifest.permission.RECORD_AUDIO),
                requiredForCoreRf = false
            )
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            list.add(
                PermissionDiagnostic(
                    permission = Manifest.permission.NEARBY_WIFI_DEVICES,
                    title = "Nearby Wi-Fi Devices (API 33+)",
                    rationale = "Required on Android 13+ for Wi-Fi scan and RTT APIs.",
                    granted = granted(Manifest.permission.NEARBY_WIFI_DEVICES),
                    requiredForCoreRf = true
                )
            )
            list.add(
                PermissionDiagnostic(
                    permission = Manifest.permission.POST_NOTIFICATIONS,
                    title = "Notifications",
                    rationale = "Displays active foreground survey session controls (Pause / Stop).",
                    granted = granted(Manifest.permission.POST_NOTIFICATIONS),
                    requiredForCoreRf = false
                )
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            list.add(
                PermissionDiagnostic(
                    permission = Manifest.permission.BLUETOOTH_SCAN,
                    title = "Bluetooth Scan (API 31+)",
                    rationale = "Required to scan BLE advertisements and Bluetooth Classic radios.",
                    granted = granted(Manifest.permission.BLUETOOTH_SCAN),
                    requiredForCoreRf = true
                )
            )
            list.add(
                PermissionDiagnostic(
                    permission = Manifest.permission.BLUETOOTH_CONNECT,
                    title = "Bluetooth Connect (API 31+)",
                    rationale = "Required to read advertised Bluetooth device names.",
                    granted = granted(Manifest.permission.BLUETOOTH_CONNECT),
                    requiredForCoreRf = false
                )
            )
        }
        return list
    }
}
