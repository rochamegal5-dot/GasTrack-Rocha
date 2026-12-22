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
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private var repartidorId: String = "7"

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val fine = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true
        val notif = perms[Manifest.permission.POST_NOTIFICATIONS] == true
        if (!fine) {
            Toast.makeText(this, "Sin permiso de GPS la app no puede seguir el reparto", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        webView = WebView(this)
        setContentView(webView)

        // Permisos
        val toAsk = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            toAsk.add(Manifest.permission.ACCESS_FINE_LOCATION)
            toAsk.add(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                toAsk.add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (toAsk.isNotEmpty()) permissionLauncher.launch(toAsk.toTypedArray())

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
        // WebChromeClient es OBLIGATORIO para que anden los prompt() de los cierres parciales
        webView.webChromeClient = WebChromeClient()

        webView.addJavascriptInterface(AndroidGPS(), "AndroidGPS")
        webView.addJavascriptInterface(AndroidAuth(), "AndroidAuth")

        // CORREGIDO: en tu repo el archivo se llama index.html, no app-gas.html
        // Antes apuntaba a https://megalweb.vercel.app/app-gas -> 404
        webView.loadUrl("file:///android_asset/index.html")
    }

    inner class AndroidGPS {
        @JavascriptInterface
        fun startGPS(repartidor: String) {
            repartidorId = repartidor.ifEmpty { "7" }
            val prefs = getSharedPreferences("gastrack_prefs", MODE_PRIVATE)
            prefs.edit().putString("repartidor_id", repartidorId).putBoolean("was_running", true).apply()
            val intent = Intent(this@MainActivity, LocationTrackingService::class.java).apply {
                action = LocationTrackingService.ACTION_START
                putExtra(LocationTrackingService.EXTRA_REPARTIDOR_ID, repartidorId)
            }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                startForegroundService(intent)
            } else {
                startService(intent)
            }
            runOnUiThread {
                Toast.makeText(this@MainActivity, "GPS activado - Repartidor $repartidorId", Toast.LENGTH_SHORT).show()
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
        fun getRepartidor(): String {
            return getSharedPreferences("gastrack_prefs", MODE_PRIVATE).getString("repartidor_id", "7") ?: "7"
        }
    }

    // Token GasTrack cifrado con una clave AES protegida por Android Keystore.
    inner class AndroidAuth {
        private val prefs by lazy { getSharedPreferences("gastrack_secure", MODE_PRIVATE) }
        private val alias = "GasTrackDeviceTokenKey"

        private fun key(): SecretKey {
            val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            (store.getKey(alias, null) as? SecretKey)?.let { return it }
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            generator.init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build())
            return generator.generateKey()
        }

        @JavascriptInterface
        fun getDeviceToken(): String {
            return try {
                val packed = Base64.decode(prefs.getString("token_blob", "") ?: "", Base64.NO_WRAP)
                if (packed.size <= 12) return ""
                val iv = packed.copyOfRange(0, 12)
                val encrypted = packed.copyOfRange(12, packed.size)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
                String(cipher.doFinal(encrypted), Charsets.UTF_8)
            } catch (_: Exception) { "" }
        }

        @JavascriptInterface
        fun saveDeviceToken(token: String): Boolean {
            return try {
                if (token.length < 40 || token.length > 200) return false
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.ENCRYPT_MODE, key())
                val packed = cipher.iv + cipher.doFinal(token.toByteArray(Charsets.UTF_8))
                prefs.edit().putString("token_blob", Base64.encodeToString(packed, Base64.NO_WRAP)).commit()
            } catch (_: Exception) { false }
        }

        @JavascriptInterface
        fun clearDeviceToken(): Boolean {
            return prefs.edit().remove("token_blob").commit()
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
