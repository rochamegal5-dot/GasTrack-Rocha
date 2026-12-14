package com.gastrack.rocha

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private var repartidorId: String = "7"

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val fine = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fine) {
            Toast.makeText(this, "Sin permiso de ubicación precisa, GasTrack no puede enviar el GPS.", Toast.LENGTH_LONG).show()
        } else {
            // Si ya había un repartidor seleccionado, recuperar el seguimiento sin exigir jornada.
            iniciarSeguimientoGuardado()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        webView = WebView(this)
        setContentView(webView)

        val toAsk = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            toAsk.add(Manifest.permission.ACCESS_FINE_LOCATION)
            toAsk.add(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            toAsk.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (toAsk.isNotEmpty()) {
            permissionLauncher.launch(toAsk.toTypedArray())
        } else {
            iniciarSeguimientoGuardado()
        }

        val settings: WebSettings = webView.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.allowFileAccess = true
        settings.allowContentAccess = true
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.setSupportZoom(false)
        settings.builtInZoomControls = false
        settings.displayZoomControls = false
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
        settings.cacheMode = WebSettings.LOAD_DEFAULT
        settings.javaScriptCanOpenWindowsAutomatically = true
        settings.mediaPlaybackRequiresUserGesture = false

        webView.webViewClient = WebViewClient()
        // WebChromeClient es necesario para los prompt() de los cierres parciales.
        webView.webChromeClient = WebChromeClient()
        webView.addJavascriptInterface(AndroidGPS(), "AndroidGPS")
        webView.loadUrl("file:///android_asset/index.html")
    }

    private fun iniciarSeguimientoGuardado() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return
        val prefs = getSharedPreferences("gastrack_prefs", MODE_PRIVATE)
        val id = prefs.getString("repartidor_id", null) ?: return
        if (!prefs.getBoolean("was_running", false)) return
        iniciarServicioGPS(id)
    }

    private fun iniciarServicioGPS(id: String) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Permití la ubicación precisa para activar el seguimiento GPS.", Toast.LENGTH_LONG).show()
            return
        }
        val intent = Intent(this, LocationTrackingService::class.java).apply {
            action = LocationTrackingService.ACTION_START
            putExtra(LocationTrackingService.EXTRA_REPARTIDOR_ID, id)
        }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
    }

    inner class AndroidGPS {
        @JavascriptInterface
        fun startGPS(repartidor: String) {
            val id = repartidor.ifEmpty { "7" }
            if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                runOnUiThread {
                    Toast.makeText(this@MainActivity, "Permití la ubicación precisa para activar el seguimiento GPS.", Toast.LENGTH_LONG).show()
                }
                return
            }
            repartidorId = id
            getSharedPreferences("gastrack_prefs", MODE_PRIVATE).edit()
                .putString("repartidor_id", repartidorId)
                .putBoolean("was_running", true)
                .apply()
            iniciarServicioGPS(repartidorId)
            runOnUiThread {
                Toast.makeText(this@MainActivity, "Seguimiento GPS activo - Repartidor $repartidorId (independiente de la jornada)", Toast.LENGTH_SHORT).show()
            }
        }

        @JavascriptInterface
        fun stopGPS() {
            val intent = Intent(this@MainActivity, LocationTrackingService::class.java).apply {
                action = LocationTrackingService.ACTION_STOP
            }
            startService(intent)
        }

        @JavascriptInterface
        fun getLastLocation(): String {
            val prefs = getSharedPreferences("gastrack_prefs", MODE_PRIVATE)
            val lat = prefs.getString("last_lat", null) ?: return ""
            val lng = prefs.getString("last_lng", null) ?: return ""
            val timestamp = prefs.getLong("last_location_time", 0L)
            val accuracy = prefs.getFloat("last_location_accuracy", 999f)
            return org.json.JSONObject().put("lat", lat.toDoubleOrNull())
                .put("lng", lng.toDoubleOrNull()).put("timestamp", timestamp)
                .put("accuracy", accuracy).toString()
        }

        @JavascriptInterface
        fun getRepartidor(): String {
            return getSharedPreferences("gastrack_prefs", MODE_PRIVATE).getString("repartidor_id", "7") ?: "7"
        }
    }

    override fun onBackPressed() {
        if (::webView.isInitialized && webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }
}
