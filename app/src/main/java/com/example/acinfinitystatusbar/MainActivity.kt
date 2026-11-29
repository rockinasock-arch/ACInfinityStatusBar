package com.example.acinfinitystatusbar

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
class MainActivity : ComponentActivity() {

    private val uiScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var controllerList: List<ControllerTelemetry> = emptyList()
    private lateinit var controllerSpinner: Spinner
    private lateinit var statusText: TextView

    private val requestPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
            if (isGranted) startTelemetryService()
        }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("aci_bar_prefs", Context.MODE_PRIVATE)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#0D0F12"))
            setPadding(64, 64, 64, 64)
        }

        val title = TextView(this).apply {
            text = "AC Infinity Status Bar"
            textSize = 24f
            setTextColor(Color.WHITE)
            setPadding(0, 0, 0, 32)
        }
        val emailInput = EditText(this).apply {
            hint = "AC Infinity Email"
            setText(prefs.getString("email", ""))
            setHintTextColor(Color.GRAY)
            setTextColor(Color.WHITE)
            inputType = InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        }

        val passInput = EditText(this).apply {
            hint = "Password"
            setText(prefs.getString("pass", ""))
            setHintTextColor(Color.GRAY)
            setTextColor(Color.WHITE)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }

        val unitSwitch = Switch(this).apply {
            text = "Use Fahrenheit (°F)"
            setTextColor(Color.WHITE)
            isChecked = prefs.getBoolean("use_fahrenheit", true)
            setPadding(0, 24, 0, 24)
        }
        val pickerLabel = TextView(this).apply {
            text = "Select Controller:"
            setTextColor(Color.LTGRAY)
            setPadding(0, 16, 0, 8)
        }

        controllerSpinner = Spinner(this).apply {
            setBackgroundColor(Color.parseColor("#1E2229"))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    if (pos in controllerList.indices) {
                        prefs.edit().putString("selected_dev_id", controllerList[pos].id).apply()
                    }
                }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
        }
        statusText = TextView(this).apply {
            setTextColor(Color.parseColor("#10B981"))
            setPadding(0, 24, 0, 24)
        }

        val startBtn = Button(this).apply {
            text = "Connect & Start Top Bar"
            setBackgroundColor(Color.parseColor("#10B981"))
            setTextColor(Color.WHITE)
            setOnClickListener {
                val e = emailInput.text.toString().trim()
                val p = passInput.text.toString()
                prefs.edit().putString("email", e).putString("pass", p).putBoolean("use_fahrenheit", unitSwitch.isChecked).apply()
                connectAndLoadControllers(e, p, true)
            }
        }
        val stopBtn = Button(this).apply {
            text = "Stop Top Bar"
            setBackgroundColor(Color.parseColor("#374151"))
            setTextColor(Color.WHITE)
            setOnClickListener {
                stopService(Intent(this@MainActivity, TelemetryBarService::class.java))
                statusText.text = "Status bar indicators stopped."
            }
        }

        listOf(title, emailInput, passInput, unitSwitch, pickerLabel, controllerSpinner, statusText, startBtn, stopBtn).forEach { root.addView(it) }
        setContentView(root)

        val savedEmail = prefs.getString("email", null)
        val savedPass = prefs.getString("pass", null)
        if (!savedEmail.isNullOrEmpty() && !savedPass.isNullOrEmpty()) {
            connectAndLoadControllers(savedEmail, savedPass, false)
        }
    }
    private fun connectAndLoadControllers(email: String, pass: String, shouldStartService: Boolean) {
        statusText.text = "Connecting to AC Infinity..."
        val prefs = getSharedPreferences("aci_bar_prefs", Context.MODE_PRIVATE)

        uiScope.launch(Dispatchers.IO) {
            val loginRes = AcInfinityApi.login(email, pass)
            loginRes.onSuccess { token ->
                prefs.edit().putString("token", token).apply()
                AcInfinityApi.fetchControllers(token).onSuccess { list ->
                    withContext(Dispatchers.Main) {
                        controllerList = list
                        val names = list.map { "${it.name} (${if (it.type == 20) "AI+" else "Pro/69"})" }
                        val adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, names)
                        controllerSpinner.adapter = adapter

                        val savedId = prefs.getString("selected_dev_id", null)
                        val idx = list.indexOfFirst { it.id == savedId }.coerceAtLeast(0)
                        if (list.isNotEmpty()) controllerSpinner.setSelection(idx)

                        statusText.text = if (shouldStartService) "Running in status bar!" else "Loaded ${list.size} controller(s)."
                        if (shouldStartService) checkPermissionAndStart()
                    }
                }.onFailure { err ->
                    withContext(Dispatchers.Main) { statusText.text = "Load failed: ${err.message}" }
                }
            }.onFailure { err ->
                withContext(Dispatchers.Main) { statusText.text = "Login failed: ${err.message}" }
            }
        }
    }
    private fun checkPermissionAndStart() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
                startTelemetryService()
            } else {
                requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            startTelemetryService()
        }
    }

    private fun startTelemetryService() {
        val serviceIntent = Intent(this, TelemetryBarService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent)
        } else {
            startService(serviceIntent)
        }
    }

    override fun onDestroy() {
        uiScope.cancel()
        super.onDestroy()
    }
}
