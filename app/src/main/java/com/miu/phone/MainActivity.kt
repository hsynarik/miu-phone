package com.miu.phone

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Color
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.telephony.PhoneStateListener
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.util.Log
import android.view.View
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.wearable.Wearable
import com.google.android.material.floatingactionbutton.FloatingActionButton
import org.json.JSONObject
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.sqrt

class MainActivity : AppCompatActivity(), SensorEventListener {

    private lateinit var prefs: SharedPreferences
    private lateinit var layoutConnect: LinearLayout
    private lateinit var webView: WebView
    private lateinit var etIpAddress: EditText
    private lateinit var btnConnect: Button
    private lateinit var tvConnectError: TextView
    private lateinit var tvBtStatusMain: TextView
    private lateinit var tvBtCommandStatus: TextView

    private lateinit var viewFinder: PreviewView
    private lateinit var btnCameraToggle: FloatingActionButton
    private lateinit var btnCameraSwitch: FloatingActionButton
    private lateinit var btnPartyToggle: FloatingActionButton
    private lateinit var btnVoiceCommand: FloatingActionButton
    private lateinit var tvCaptureFlash: TextView

    // HUD and Dice
    private lateinit var tvDiceResult: TextView
    private lateinit var layoutHud: LinearLayout
    private lateinit var tvHudBattery: TextView
    private lateinit var tvHudHunger: TextView
    private lateinit var tvHudLove: TextView
    private lateinit var tvHudMood: TextView

    private lateinit var sensorManager: SensorManager
    private var rotationSensor: Sensor? = null
    private var accelSensor: Sensor? = null
    private var lastSendTime = 0L
    private var lastShakeTime = 0L
    private var lastFeedPourTime = 0L

    private val netExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var cameraExecutor: ExecutorService

    private var imageCapture: ImageCapture? = null
    private var isCameraMode = false
    private var lensFacing = CameraSelector.LENS_FACING_BACK
    private var robotBaseUrl = ""
    private var isPollingStatus = false

    // Party Mode
    private var isPartyMode = false
    private var audioRecord: AudioRecord? = null
    private var isAudioRecording = false
    private var lastBeatTime = 0L

    // Voice Assistant
    private var speechRecognizer: SpeechRecognizer? = null

    private lateinit var telephonyManager: TelephonyManager

    private val PERMISSIONS_REQUEST_CODE = 100
    private val REQUIRED_PERMISSIONS = arrayOf(
        Manifest.permission.CAMERA, 
        Manifest.permission.READ_PHONE_STATE,
        Manifest.permission.RECORD_AUDIO,
        Manifest.permission.MODIFY_AUDIO_SETTINGS
    )

    @SuppressLint("SetJavaScriptEnabled", "UnspecifiedRegisterReceiverFlag")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        prefs = getSharedPreferences("MiuPhonePrefs", Context.MODE_PRIVATE)

        layoutConnect = findViewById(R.id.layoutConnect)
        webView = findViewById(R.id.webView)
        etIpAddress = findViewById(R.id.etIpAddress)
        btnConnect = findViewById(R.id.btnConnect)
        tvConnectError = findViewById(R.id.tvConnectError)
        tvBtStatusMain = findViewById(R.id.tvBtStatusMain)
        tvBtCommandStatus = findViewById(R.id.tvBtCommandStatus)
        viewFinder = findViewById(R.id.viewFinder)
        btnCameraToggle = findViewById(R.id.btnCameraToggle)
        btnCameraSwitch = findViewById(R.id.btnCameraSwitch)
        btnPartyToggle = findViewById(R.id.btnPartyToggle)
        btnVoiceCommand = findViewById(R.id.btnVoiceCommand)
        tvCaptureFlash = findViewById(R.id.tvCaptureFlash)

        tvDiceResult = findViewById(R.id.tvDiceResult)
        layoutHud = findViewById(R.id.layoutHud)
        tvHudBattery = findViewById(R.id.tvHudBattery)
        tvHudHunger = findViewById(R.id.tvHudHunger)
        tvHudLove = findViewById(R.id.tvHudLove)
        tvHudMood = findViewById(R.id.tvHudMood)

        cameraExecutor = Executors.newSingleThreadExecutor()
        telephonyManager = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager

        val savedIp = prefs.getString("RobotIP", "192.168.4.1")
        etIpAddress.setText(savedIp)

        // Sensors
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        // WebView Settings
        webView.setBackgroundColor(Color.parseColor("#050510"))
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
        }
        
        webView.webViewClient = WebViewClient()
        webView.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: android.webkit.PermissionRequest) {
                request.grant(request.resources)
            }
        }

        btnConnect.setOnClickListener {
            if (allPermissionsGranted()) {
                connectToRobot()
            } else {
                ActivityCompat.requestPermissions(this, REQUIRED_PERMISSIONS, PERMISSIONS_REQUEST_CODE)
            }
        }

        btnCameraToggle.setOnClickListener {
            toggleCameraMode()
        }

        btnCameraSwitch.setOnClickListener {
            lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                CameraSelector.LENS_FACING_FRONT
            } else {
                CameraSelector.LENS_FACING_BACK
            }
            startCamera()
        }

        btnPartyToggle.setOnClickListener {
            togglePartyMode()
        }

        btnVoiceCommand.setOnClickListener {
            startVoiceAssistant()
        }

        setupSpeechRecognizer()

        if (!allPermissionsGranted()) {
            ActivityCompat.requestPermissions(this, REQUIRED_PERMISSIONS, PERMISSIONS_REQUEST_CODE)
        } else {
            setupCallListener()
        }
        
        
        startWearableNodePoller()
        
        // Register receiver for BT flashes
        val filter = IntentFilter("com.miu.MIU_BT_RX")
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(btRxReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(btRxReceiver, filter)
        }
    }
    
    private val btRxReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val cmd = intent?.getStringExtra("CMD") ?: ""
            if (cmd.isNotEmpty()) {
                val shortCmd = cmd.substringBefore("&").substringAfter("=")
                tvBtCommandStatus.text = shortCmd
                tvBtCommandStatus.visibility = View.VISIBLE
            }
            
            // Flash the dot yellow
            tvBtStatusMain.setBackgroundColor(Color.parseColor("#eab308"))
            
            mainHandler.postDelayed({
                // Check if still connected to return to green, else red
                Wearable.getNodeClient(this@MainActivity).connectedNodes.addOnSuccessListener { nodes ->
                    val color = if (nodes.isNotEmpty()) Color.parseColor("#10b981") else Color.parseColor("#f87171")
                    tvBtStatusMain.setBackgroundColor(color)
                }
            }, 150)
        }
    }
    
    private var isNodePollerRunning = false
    private val wearablePollerRunnable = object : Runnable {
        override fun run() {
            if (!isNodePollerRunning) return
            val nodeClient = Wearable.getNodeClient(this@MainActivity)
            nodeClient.connectedNodes.addOnSuccessListener { nodes ->
                val isConnected = nodes.isNotEmpty()
                val color = if (isConnected) android.graphics.Color.parseColor("#10b981") else android.graphics.Color.parseColor("#f87171")
                tvBtStatusMain.setBackgroundColor(color)
            }
            mainHandler.postDelayed(this, 3000)
        }
    }

    private fun startWearableNodePoller() {
        if (isNodePollerRunning) return
        isNodePollerRunning = true
        mainHandler.post(wearablePollerRunnable)
    }

    private fun setupSpeechRecognizer() {
        if (SpeechRecognizer.isRecognitionAvailable(this)) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
            speechRecognizer?.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    btnVoiceCommand.setImageResource(android.R.drawable.ic_btn_speak_now) // keep same or tint
                    Toast.makeText(baseContext, "Miu dinliyor...", Toast.LENGTH_SHORT).show()
                }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onError(error: Int) {
                    Toast.makeText(baseContext, "Anlayamadım :(", Toast.LENGTH_SHORT).show()
                }
                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    if (!matches.isNullOrEmpty()) {
                        val command = matches[0].lowercase(Locale.getDefault())
                        processVoiceCommand(command)
                    }
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }
    }

    private fun startVoiceAssistant() {
        if (!allPermissionsGranted()) {
            Toast.makeText(this, "İzinler eksik!", Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR") // Turkish
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        speechRecognizer?.startListening(intent)
    }

    private fun processVoiceCommand(command: String) {
        Toast.makeText(this, "Algılandı: $command", Toast.LENGTH_LONG).show()
        
        netExecutor.submit {
            try {
                val isNegative = command.contains("etme") || command.contains("dur") || command.contains("bırak") || command.contains("yapma") || command.contains("yeter")
                if (isNegative) {
                    URL("$robotBaseUrl/cmd?stop=1").openConnection().inputStream.close()
                    return@submit
                }

                if (command.contains("yaz") || command.contains("yazdır")) {
                    var extract = command.replace("miu", "").replace("hey", "").replace("ekrana", "").replace("yazdır", "").replace("yaz", "").trim()
                    if (extract.isEmpty()) extract = "Merhaba"
                    val encoded = URLEncoder.encode(extract, "UTF-8")
                    URL("$robotBaseUrl/speech?text=$encoded").openConnection().inputStream.close()
                } 
                else if (command.contains("dans")) {
                    URL("$robotBaseUrl/cmd?pose=dance").openConnection().inputStream.close()
                }
                else if (command.contains("seviyorum") || command.contains("gıcık")) {
                    URL("$robotBaseUrl/api/tickle").openConnection().inputStream.close()
                }
                else if (command.contains("yemek") || command.contains("besle") || command.contains("aç mısın")) {
                    URL("$robotBaseUrl/api/feed").openConnection().inputStream.close()
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun allPermissionsGranted() = REQUIRED_PERMISSIONS.all {
        ContextCompat.checkSelfPermission(baseContext, it) == PackageManager.PERMISSION_GRANTED
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == PERMISSIONS_REQUEST_CODE) {
            if (allPermissionsGranted()) {
                setupCallListener()
            } else {
                Toast.makeText(this, "İzinler verilmeden tam özellikler kullanılamaz.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun setupCallListener() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            telephonyManager.registerTelephonyCallback(
                ContextCompat.getMainExecutor(this),
                object : TelephonyCallback(), TelephonyCallback.CallStateListener {
                    override fun onCallStateChanged(state: Int) {
                        handleCallState(state)
                    }
                }
            )
        } else {
            @Suppress("DEPRECATION")
            telephonyManager.listen(object : PhoneStateListener() {
                @Deprecated("Deprecated in Java")
                override fun onCallStateChanged(state: Int, phoneNumber: String?) {
                    handleCallState(state)
                }
            }, PhoneStateListener.LISTEN_CALL_STATE)
        }
    }

    private fun handleCallState(state: Int) {
        if (robotBaseUrl.isEmpty()) return
        netExecutor.submit {
            try {
                if (state == TelephonyManager.CALL_STATE_RINGING) {
                    val conn = URL("$robotBaseUrl/cmd?pose=dance").openConnection() as HttpURLConnection
                    conn.connectTimeout = 2000
                    conn.requestMethod = "GET"
                    conn.responseCode
                    conn.disconnect()
                } else if (state == TelephonyManager.CALL_STATE_IDLE || state == TelephonyManager.CALL_STATE_OFFHOOK) {
                    val conn = URL("$robotBaseUrl/cmd?action=stop").openConnection() as HttpURLConnection
                    conn.connectTimeout = 2000
                    conn.requestMethod = "GET"
                    conn.responseCode
                    conn.disconnect()
                }
            } catch (e: Exception) { }
        }
    }

    private fun connectToRobot() {
        val ip = etIpAddress.text.toString().trim()
        if (ip.isEmpty()) return

        robotBaseUrl = if (ip.startsWith("http")) ip else "http://$ip"
        tvConnectError.text = "Bağlanıyor..."
        btnConnect.isEnabled = false

        netExecutor.submit {
            try {
                val conn = URL("$robotBaseUrl/").openConnection() as HttpURLConnection
                conn.connectTimeout = 3000
                conn.readTimeout = 3000
                conn.requestMethod = "GET"
                val code = conn.responseCode
                conn.disconnect()

                if (code == 200) {
                    prefs.edit().putString("RobotIP", ip).apply()
                    mainHandler.post {
                        layoutConnect.visibility = View.GONE
                        webView.visibility = View.VISIBLE
                        tvBtStatusMain.visibility = View.VISIBLE
                        btnCameraToggle.visibility = View.VISIBLE
                        btnPartyToggle.visibility = View.VISIBLE
                        btnVoiceCommand.visibility = View.VISIBLE
                        tvConnectError.text = ""
                        btnConnect.isEnabled = true
                        
                        webView.loadUrl("$robotBaseUrl/")
                        startStatusPoller()
                    }
                } else {
                    mainHandler.post {
                        tvConnectError.text = "Hata: HTTP $code"
                        btnConnect.isEnabled = true
                    }
                }
            } catch (e: Exception) {
                mainHandler.post {
                    tvConnectError.text = "Bağlantı başarısız.\nAynı ağda mısınız?"
                    btnConnect.isEnabled = true
                }
            }
        }
    }

    private fun startStatusPoller() {
        if (isPollingStatus) return
        isPollingStatus = true
        
        Thread {
            var counter = 0
            while (isPollingStatus && robotBaseUrl.isNotEmpty()) {
                try {
                    // Poll Touch (fast)
                    val conn = URL("$robotBaseUrl/getTouchStatus").openConnection() as HttpURLConnection
                    conn.connectTimeout = 1000
                    conn.readTimeout = 1000
                    conn.requestMethod = "GET"
                    if (conn.responseCode == 200) {
                        val response = InputStreamReader(conn.inputStream).readText()
                        val json = JSONObject(response)
                        val touched = json.optBoolean("touched", false)
                        
                        if (touched && isCameraMode) {
                            mainHandler.post { takePhoto() }
                            Thread.sleep(2000) // Cooldown after photo
                        }
                    }
                    conn.disconnect()

                    // Poll AR Stats (slow, every 4th iteration ~1 sec)
                    counter++
                    if (counter >= 4 && isCameraMode) {
                        counter = 0
                        val statConn = URL("$robotBaseUrl/api/status").openConnection() as HttpURLConnection
                        statConn.connectTimeout = 1000
                        statConn.readTimeout = 1000
                        statConn.requestMethod = "GET"
                        if (statConn.responseCode == 200) {
                            val statResp = InputStreamReader(statConn.inputStream).readText()
                            val statJson = JSONObject(statResp)
                            val bat = statJson.optInt("batteryPercent", 0)
                            val hunger = statJson.optInt("hungerPercent", 0)
                            val love = statJson.optInt("lovePercent", 0)
                            val mood = statJson.optString("currentMood", "N/A")
                            
                            mainHandler.post {
                                tvHudBattery.text = "🔋 Pil: %$bat"
                                tvHudHunger.text = "🍖 Açlık: %$hunger"
                                tvHudLove.text = "💖 Sevgi: %$love"
                                tvHudMood.text = "🎭 Mod: $mood"
                            }
                        }
                        statConn.disconnect()
                    }

                } catch (e: Exception) {
                    e.printStackTrace()
                }
                Thread.sleep(250)
            }
        }.start()
    }

    private fun toggleCameraMode() {
        isCameraMode = !isCameraMode
        if (isCameraMode) {
            webView.visibility = View.GONE
            viewFinder.visibility = View.VISIBLE
            btnCameraSwitch.visibility = View.VISIBLE
            layoutHud.visibility = View.VISIBLE
            btnPartyToggle.visibility = View.GONE
            btnCameraToggle.setImageResource(android.R.drawable.ic_menu_close_clear_cancel)
            startCamera()
        } else {
            viewFinder.visibility = View.GONE
            btnCameraSwitch.visibility = View.GONE
            layoutHud.visibility = View.GONE
            btnPartyToggle.visibility = View.VISIBLE
            webView.visibility = View.VISIBLE
            btnCameraToggle.setImageResource(android.R.drawable.ic_menu_camera)
        }
    }

    private fun togglePartyMode() {
        if (!allPermissionsGranted()) {
            Toast.makeText(this, "İzin gerekiyor!", Toast.LENGTH_SHORT).show()
            return
        }

        isPartyMode = !isPartyMode
        if (isPartyMode) {
            btnPartyToggle.setImageResource(android.R.drawable.ic_media_pause)
            Toast.makeText(this, "Miu Party Modu Aktif! 🪩", Toast.LENGTH_SHORT).show()
            startAudioSync()
        } else {
            btnPartyToggle.setImageResource(android.R.drawable.ic_media_play)
            Toast.makeText(this, "Party Modu Kapandı.", Toast.LENGTH_SHORT).show()
            stopAudioSync()
        }
    }

    @SuppressLint("MissingPermission")
    private fun startAudioSync() {
        netExecutor.submit {
            try { URL("$robotBaseUrl/setSettings?autonomousMode=false").openConnection().inputStream.close() } catch (e: Exception) {}
        }
        isAudioRecording = true
        Thread {
            val sampleRate = 8000
            val channelConfig = AudioFormat.CHANNEL_IN_MONO
            val audioFormat = AudioFormat.ENCODING_PCM_16BIT
            val minBufSize = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)
            val buffer = ShortArray(minBufSize)

            try {
                audioRecord = AudioRecord(MediaRecorder.AudioSource.MIC, sampleRate, channelConfig, audioFormat, minBufSize)
                audioRecord?.startRecording()

                while (isAudioRecording) {
                    val readSize = audioRecord?.read(buffer, 0, minBufSize) ?: 0
                    if (readSize > 0) {
                        var sum = 0.0
                        for (i in 0 until readSize) sum += buffer[i] * buffer[i]
                        val rms = sqrt(sum / readSize)
                        
                        if (rms > 1200) {
                            val now = System.currentTimeMillis()
                            if (now - lastBeatTime > 500) {
                                lastBeatTime = now
                                netExecutor.submit {
                                    try {
                                        val pose = if (Math.random() > 0.5) "nod" else "dance"
                                        URL("$robotBaseUrl/cmd?pose=$pose").openConnection().inputStream.close()
                                    } catch (e: Exception) {}
                                }
                            }
                        }
                    }
                }
            } catch (e: Exception) { } 
            finally {
                audioRecord?.stop()
                audioRecord?.release()
                audioRecord = null
            }
        }.start()
    }

    private fun stopAudioSync() {
        isAudioRecording = false
        netExecutor.submit {
            try { URL("$robotBaseUrl/setSettings?autonomousMode=true").openConnection().inputStream.close() } catch (e: Exception) {}
        }
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            val cameraProvider: ProcessCameraProvider = cameraProviderFuture.get()
            val preview = Preview.Builder().build().also { it.setSurfaceProvider(viewFinder.surfaceProvider) }
            imageCapture = ImageCapture.Builder().build()
            val cameraSelector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(this, cameraSelector, preview, imageCapture)
            } catch (exc: Exception) { }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun takePhoto() {
        val imageCapture = imageCapture ?: return
        tvCaptureFlash.visibility = View.VISIBLE
        mainHandler.postDelayed({ tvCaptureFlash.visibility = View.GONE }, 100)

        val name = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(System.currentTimeMillis())
        val contentValues = android.content.ContentValues().apply {
            put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            if (android.os.Build.VERSION.SDK_INT > android.os.Build.VERSION_CODES.P) {
                put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Miu")
            }
        }

        val outputOptions = ImageCapture.OutputFileOptions.Builder(contentResolver, android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues).build()

        imageCapture.takePicture(outputOptions, ContextCompat.getMainExecutor(this), object : ImageCapture.OnImageSavedCallback {
            override fun onError(exc: ImageCaptureException) { Toast.makeText(baseContext, "Hata: ${exc.message}", Toast.LENGTH_SHORT).show() }
            override fun onImageSaved(output: ImageCapture.OutputFileResults) { Toast.makeText(baseContext, "Miu Fotoğraf Çekti! 📸", Toast.LENGTH_SHORT).show() }
        })
    }

    override fun onResume() {
        super.onResume()
        rotationSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
        accelSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
    }

    override fun onPause() {
        super.onPause()
        sensorManager.unregisterListener(this)
    }

    override fun onDestroy() {
        super.onDestroy()
        isNodePollerRunning = false
        isPollingStatus = false
        mainHandler.removeCallbacksAndMessages(null)
        stopAudioSync()
        speechRecognizer?.destroy()
        speechRecognizer = null
        try { unregisterReceiver(btRxReceiver) } catch (e: Exception) {}
        netExecutor.shutdownNow()
        cameraExecutor.shutdownNow()
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || !::webView.isInitialized) return

        val now = System.currentTimeMillis()

        // SHAKE DETECTION (Dice feature)
        if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
            val x = event.values[0]
            val y = event.values[1]
            val z = event.values[2]
            
            val gForce = sqrt((x*x + y*y + z*z).toDouble()) / SensorManager.GRAVITY_EARTH
            if (gForce > 2.5 && (now - lastShakeTime) > 5000) {
                lastShakeTime = now
                triggerMagicDice()
            }
        }

        // TILT DETECTION
        if (event.sensor.type == Sensor.TYPE_ROTATION_VECTOR && webView.visibility == View.VISIBLE && !isPartyMode) {
            if (now - lastSendTime < 100) return
            lastSendTime = now

            val rotationMatrix = FloatArray(9)
            SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
            val orientation = FloatArray(3)
            SensorManager.getOrientation(rotationMatrix, orientation)
            
            val pitch = Math.toDegrees(orientation[1].toDouble())
            val roll = Math.toDegrees(orientation[2].toDouble())
            
            // PHYSICAL FOOD POURING GESTURE
            // When phone is tilted steep downwards (pitch < -65° or pitch > 65° inverted like pouring a bowl)
            if ((pitch < -65.0 || pitch > 65.0) && (now - lastFeedPourTime > 6000)) {
                lastFeedPourTime = now
                triggerFeedPour()
            }
            
            val beta = -pitch
            val gamma = roll
            
            val js = "if(typeof handleTilt !== 'undefined') { handleTilt({beta: $beta, gamma: $gamma}); }"
            webView.evaluateJavascript(js, null)
        }
    }

    private fun triggerFeedPour() {
        if (robotBaseUrl.isEmpty()) return
        
        Toast.makeText(this, "🥣 Miu'ya Mama Döküldü!", Toast.LENGTH_SHORT).show()
        
        // Haptic feedback
        val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as? android.os.Vibrator
        vibrator?.let {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                it.vibrate(android.os.VibrationEffect.createOneShot(200, android.os.VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                it.vibrate(200)
            }
        }
        
        netExecutor.submit {
            try {
                // Send feed request to robot
                val conn = URL("$robotBaseUrl/api/feed").openConnection() as HttpURLConnection
                conn.connectTimeout = 1500
                conn.readTimeout = 1500
                conn.requestMethod = "GET"
                conn.responseCode
                conn.disconnect()
            } catch (e: Exception) {
                Log.e("MiuPhone", "Feed request failed: ${e.message}")
            }
        }
    }

    private fun triggerMagicDice() {
        if (robotBaseUrl.isEmpty()) return
        
        // D&D Dice Roll
        val d4 = (1..4).random()
        val d6 = (1..6).random()
        val d8 = (1..8).random()
        val d10 = (1..10).random()
        val d12 = (1..12).random()
        val d20 = (1..20).random()
        val d100 = (1..100).random()
        val yesNo = if (Math.random() > 0.5) "Evet" else "Hayir" // Turkish Yes/No
        
        // Compact format for OLED: "3/4 5/6 9/10 11/12 19/20 99/100 Evet"
        val diceText = "$d4/4 $d6/6 $d8/8 $d10/10 $d12/12 $d20/20 $d100/100 $yesNo"
        
        // Show in App UI (Top Left)
        tvDiceResult.text = diceText
        tvDiceResult.visibility = View.VISIBLE
        
        // Hide from phone after 5 seconds
        mainHandler.postDelayed({
            tvDiceResult.visibility = View.GONE
        }, 5000)

        netExecutor.submit {
            try {
                // 1. Zarları Atarken (During Roll): Miu zarları sallıyormuş gibi titrer/sallanır
                URL("$robotBaseUrl/cmd?pose=shake").openConnection().inputStream.close()
                Thread.sleep(1000) // 1 saniye sallasın
                
                // 2. Zarlar Atıldıktan Sonra: D20 Zarına göre Miu'nun tepkisi
                when (d20) {
                    20 -> URL("$robotBaseUrl/cmd?pose=dance").openConnection().inputStream.close() // Critical Hit
                    1 -> URL("$robotBaseUrl/setFace?face=sad").openConnection().inputStream.close() // Critical Miss (Yüz ifadesi)
                    in 15..19 -> URL("$robotBaseUrl/cmd?pose=wave").openConnection().inputStream.close() // Başarılı
                    else -> URL("$robotBaseUrl/cmd?pose=bow").openConnection().inputStream.close() // Normal kafa sallama (Nod yerine Bow)
                }

                // Send text to OLED. Firmware defaults to 5s.
                val encoded = URLEncoder.encode(diceText, "UTF-8")
                URL("$robotBaseUrl/speech?text=$encoded").openConnection().inputStream.close()
                
                // OLED'de 10 saniye kalması için 4.5 saniye sonra tekrar gönderiyoruz
                Thread.sleep(4500)
                URL("$robotBaseUrl/speech?text=$encoded").openConnection().inputStream.close()
                
                // 3. 10 saniye sürenin sonunda: Miu normal haline (idle) döner
                Thread.sleep(5500) // Total 10s
                URL("$robotBaseUrl/setFace?face=idle").openConnection().inputStream.close()
                Thread.sleep(500)
                URL("$robotBaseUrl/cmd?pose=idle").openConnection().inputStream.close()
                
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
    
    override fun onBackPressed() {
        if (isCameraMode) {
            toggleCameraMode()
        } else if (::webView.isInitialized && webView.visibility == View.VISIBLE && webView.canGoBack()) {
            webView.goBack()
        } else if (::webView.isInitialized && webView.visibility == View.VISIBLE) {
            isPollingStatus = false
            stopAudioSync()
            webView.visibility = View.GONE
            btnCameraToggle.visibility = View.GONE
            btnCameraSwitch.visibility = View.GONE
            btnPartyToggle.visibility = View.GONE
            btnVoiceCommand.visibility = View.GONE
            tvBtStatusMain.visibility = View.GONE
            tvBtCommandStatus.visibility = View.GONE
            tvDiceResult.visibility = View.GONE
            layoutConnect.visibility = View.VISIBLE
            webView.loadUrl("about:blank")
        } else {
            super.onBackPressed()
        }
    }
}
