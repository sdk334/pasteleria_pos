package com.rosticeria.pos

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.MediaStore
import android.util.Base64
import android.util.Log
import android.webkit.ValueCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewClientCompat
import com.rosticeria.pos.datos.BaseDatosHelper
import com.rosticeria.pos.puente.InterfazJavascript
import java.io.ByteArrayOutputStream

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var dbHelper: BaseDatosHelper
    private lateinit var assetLoader: WebViewAssetLoader

    private var fileUploadCallback: ValueCallback<Array<Uri>>? = null
    private var onImageSelectedCallback: ((String?) -> Unit)? = null

    private val filePickerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri = result.data?.data
            if (uri != null) {
                fileUploadCallback?.onReceiveValue(arrayOf(uri))
                procesarUriParaLogo(uri)
            } else {
                val clipData = result.data?.clipData
                if (clipData != null && clipData.itemCount > 0) {
                    val uris = Array(clipData.itemCount) { i -> clipData.getItemAt(i).uri }
                    fileUploadCallback?.onReceiveValue(uris)
                    procesarUriParaLogo(clipData.getItemAt(0).uri)
                } else {
                    fileUploadCallback?.onReceiveValue(null)
                    onImageSelectedCallback?.invoke(null)
                }
            }
        } else {
            fileUploadCallback?.onReceiveValue(null)
            onImageSelectedCallback?.invoke(null)
        }
        fileUploadCallback = null
        onImageSelectedCallback = null
    }

    private fun procesarUriParaLogo(uri: Uri) {
        try {
            contentResolver.openInputStream(uri)?.use { inputStream ->
                val original = BitmapFactory.decodeStream(inputStream)
                if (original != null) {
                    val maxDim = 360
                    val w = original.width
                    val h = original.height
                    val scale = if (w > maxDim || h > maxDim) {
                        maxDim.toFloat() / maxOf(w, h)
                    } else 1.0f

                    val scaled = if (scale < 1.0f) {
                        Bitmap.createScaledBitmap(
                            original,
                            (w * scale).toInt(),
                            (h * scale).toInt(),
                            true
                        )
                    } else original

                    val baos = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.PNG, 95, baos)
                    val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                    val dataUri = "data:image/png;base64,$b64"
                    onImageSelectedCallback?.invoke(dataUri)
                    ejecutarJsEnWebView("if(typeof window.alRecibirLogoNativo === 'function'){ window.alRecibirLogoNativo('$dataUri'); }")
                } else {
                    onImageSelectedCallback?.invoke(null)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            onImageSelectedCallback?.invoke(null)
        }
    }

    fun abrirSelectorLogoNativo(callback: ((String?) -> Unit)? = null) {
        this.onImageSelectedCallback = callback
        try {
            val galleryIntent = Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI).apply {
                type = "image/*"
            }
            val contentIntent = Intent(Intent.ACTION_GET_CONTENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "image/*"
            }
            val chooser = Intent.createChooser(contentIntent, "Seleccionar Logo de la Rosticería").apply {
                putExtra(Intent.EXTRA_INITIAL_INTENTS, arrayOf(galleryIntent))
            }
            filePickerLauncher.launch(chooser)
        } catch (e: Exception) {
            try {
                val fallbackIntent = Intent(Intent.ACTION_GET_CONTENT).apply {
                    type = "image/*"
                }
                filePickerLauncher.launch(fallbackIntent)
            } catch (ex: Exception) {
                Log.e("MainActivity", "Error al abrir selector de logo", ex)
            }
        }
    }

    fun ejecutarJsEnWebView(script: String) {
        runOnUiThread {
            webView.evaluateJavascript(script, null)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        solicitarPermisosBluetooth()

        dbHelper = BaseDatosHelper(this)

        WebView.setWebContentsDebuggingEnabled(true)

        webView = WebView(this).apply {
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
        }
        setContentView(webView)

        configurarModoInmersivo()

        assetLoader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = true
            allowContentAccess = true
            cacheMode = WebSettings.LOAD_NO_CACHE
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportZoom(false)
            builtInZoomControls = false
            displayZoomControls = false
        }

        webView.webChromeClient = object : android.webkit.WebChromeClient() {
            override fun onConsoleMessage(consoleMessage: android.webkit.ConsoleMessage?): Boolean {
                android.util.Log.d(
                    "WebConsole",
                    "[${consoleMessage?.messageLevel()}] ${consoleMessage?.message()} -- line ${consoleMessage?.lineNumber()} of ${consoleMessage?.sourceId()}"
                )
                return true
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                this@MainActivity.fileUploadCallback?.onReceiveValue(null)
                this@MainActivity.fileUploadCallback = filePathCallback
                try {
                    val galleryIntent = Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI).apply {
                        type = "image/*"
                    }
                    val contentIntent = Intent(Intent.ACTION_GET_CONTENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "image/*"
                    }
                    val chooser = Intent.createChooser(contentIntent, "Seleccionar Imagen").apply {
                        putExtra(Intent.EXTRA_INITIAL_INTENTS, arrayOf(galleryIntent))
                    }
                    filePickerLauncher.launch(chooser)
                    return true
                } catch (e: Exception) {
                    try {
                        val fallbackIntent = Intent(Intent.ACTION_GET_CONTENT).apply {
                            type = "image/*"
                        }
                        filePickerLauncher.launch(fallbackIntent)
                        return true
                    } catch (ex: Exception) {
                        fileUploadCallback?.onReceiveValue(null)
                        fileUploadCallback = null
                        return false
                    }
                }
            }
        }

        val interfazJs = InterfazJavascript(this, dbHelper)
        webView.addJavascriptInterface(interfazJs, "PuenteAndroid")

        webView.webViewClient = object : WebViewClientCompat() {
            override fun shouldInterceptRequest(
                view: WebView,
                request: WebResourceRequest
            ): WebResourceResponse? {
                return assetLoader.shouldInterceptRequest(request.url)
            }
        }

        webView.loadUrl("https://appassets.androidplatform.net/assets/web/index.html")
    }

    private fun solicitarPermisosBluetooth() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val permisos = mutableListOf<String>()
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                permisos.add(Manifest.permission.BLUETOOTH_CONNECT)
            }
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
                permisos.add(Manifest.permission.BLUETOOTH_SCAN)
            }
            if (permisos.isNotEmpty()) {
                ActivityCompat.requestPermissions(this, permisos.toTypedArray(), 101)
            }
        }
    }

    private fun configurarModoInmersivo() {
        try {
            WindowCompat.setDecorFitsSystemWindows(window, false)
            val insetsController = WindowCompat.getInsetsController(window, window.decorView)
            insetsController.hide(WindowInsetsCompat.Type.systemBars())
            insetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            configurarModoInmersivo()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        webView.evaluateJavascript("if (typeof window.manejarBotonAtras === 'function') { window.manejarBotonAtras(); }", null)
    }

    override fun onDestroy() {
        super.onDestroy()
        dbHelper.close()
    }
}
