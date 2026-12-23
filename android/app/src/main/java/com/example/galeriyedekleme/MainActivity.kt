package com.example.galeriyedekleme

import android.Manifest
import android.app.Activity
import android.content.ContentUris
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.widget.*
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import java.io.IOException
import java.util.concurrent.TimeUnit

class MainActivity : Activity() {
    private val permissionRequest = 41
    private val client = OkHttpClient.Builder()
        .callTimeout(0, TimeUnit.MILLISECONDS)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .writeTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    private lateinit var usernameInput: EditText
    private lateinit var serverInput: EditText
    private lateinit var tokenInput: EditText
    private lateinit var status: TextView
    private lateinit var progress: ProgressBar
    private lateinit var startButton: Button
    @Volatile private var cancelled = false
    @Volatile private var uploading = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(28, 36, 28, 24)
        }
        val heading = TextView(this).apply { text = "Canad AI"; textSize = 25f }
        usernameInput = EditText(this).apply { hint = "Kullanıcı adı (2-30 karakter)"; setSingleLine(true) }
        serverInput = EditText(this).apply { hint = "Sunucu adresi (https://...)"; setSingleLine(true) }
        tokenInput = EditText(this).apply { hint = "Yükleme anahtarı"; setSingleLine(true) }
        val permissionButton = Button(this).apply {
            text = "Medya erişim izni ver"
            setOnClickListener { requestMediaPermission() }
        }
        startButton = Button(this).apply {
            text = "Canad AI’ye gönder"
            setOnClickListener { startBackup() }
        }
        val cancelButton = Button(this).apply {
            text = "Gönderimi durdur"
            setOnClickListener { cancelled = true; status.text = "Durduruluyor…" }
        }
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100 }
        status = TextView(this).apply { text = "Bilgi: Devam ettiğinde cihazındaki fotoğraf ve videolar, girdiğin sunucuya gönderilir."; textSize = 15f }
        layout.addView(heading)
        layout.addView(usernameInput, fieldParams())
        layout.addView(serverInput, fieldParams())
        layout.addView(tokenInput, fieldParams())
        layout.addView(permissionButton, fieldParams())
        layout.addView(startButton, fieldParams())
        layout.addView(cancelButton, fieldParams())
        layout.addView(progress, fieldParams())
        layout.addView(status, fieldParams())
        setContentView(ScrollView(this).apply { addView(layout) })
    }

    private fun fieldParams() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply { topMargin = 14 }

    private fun requiredPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= 34) arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
        ) else if (Build.VERSION.SDK_INT >= 33) arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO
        ) else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)

    private fun hasFullAccess(): Boolean =
        if (Build.VERSION.SDK_INT >= 33) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }

    private fun requestMediaPermission() {
        ActivityCompat.requestPermissions(this, requiredPermissions(), permissionRequest)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == permissionRequest) {
            status.text = if (hasFullAccess()) "Medya erişim izni verildi." else
                "İzin verilmedi. Fotoğraf ve videolara erişim izni vermen gerekiyor."
        }
    }

    private fun startBackup() {
        if (uploading) return
        val username = usernameInput.text.toString().trim().replace(Regex("\\s+"), " ")
        val base = serverInput.text.toString().trim().trimEnd('/')
        val token = tokenInput.text.toString().trim()
        if (username.length !in 2..30) { status.text = "Kullanıcı adı 2-30 karakter olmalı."; return }
        if (!base.startsWith("https://")) {
            status.text = "Güvenlik için HTTPS sunucu adresi girin."
            return
        }
        if (token.isBlank()) { status.text = "Yükleme anahtarı gerekli."; return }
        if (!hasFullAccess()) { requestMediaPermission(); return }

        uploading = true
        cancelled = false
        startButton.isEnabled = false
        Thread {
            try {
                val items = queryMedia()
                runOnUiThread {
                    progress.progress = 0
                    status.text = "${items.size} medya dosyası bulundu."
                }
                var success = 0
                var failed = 0
                for ((index, item) in items.withIndex()) {
                    if (cancelled) break
                    try {
                        uploadOne(base, token, username, item.uri, item.name, item.mime)
                        success++
                    } catch (_: Exception) { failed++ }
                    val percent = ((index + 1) * 100 / items.size.coerceAtLeast(1))
                    runOnUiThread {
                        progress.progress = percent
                        status.text = "${index + 1}/${items.size} işlendi · Başarılı: $success · Hatalı: $failed"
                    }
                }
                runOnUiThread {
                    status.text = if (cancelled) "İşlem durduruldu. Başarılı: $success · Hatalı: $failed"
                    else "Gönderim tamamlandı. Başarılı: $success · Hatalı: $failed"
                }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Hata: ${e.message}" }
            } finally {
                uploading = false
                runOnUiThread { startButton.isEnabled = true }
            }
        }.start()
    }

    data class MediaItem(val uri: android.net.Uri, val name: String, val mime: String)

    private fun queryMedia(): List<MediaItem> {
        val result = mutableListOf<MediaItem>()
        val collection = MediaStore.Files.getContentUri("external")
        val projection = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.DISPLAY_NAME,
            MediaStore.Files.FileColumns.MIME_TYPE
        )
        val selection = "${MediaStore.Files.FileColumns.MEDIA_TYPE}=? OR ${MediaStore.Files.FileColumns.MEDIA_TYPE}=?"
        val args = arrayOf(
            MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE.toString(),
            MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO.toString()
        )
        contentResolver.query(collection, projection, selection, args,
            "${MediaStore.Files.FileColumns.DATE_ADDED} DESC")?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MIME_TYPE)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val name = cursor.getString(nameCol) ?: "media_$id"
                val mime = cursor.getString(mimeCol) ?: "application/octet-stream"
                val uri = ContentUris.withAppendedId(collection, id)
                if (mime.startsWith("image/") || mime.startsWith("video/")) {
                    result.add(MediaItem(uri, name, mime))
                }
            }
        }
        return result
    }

    private fun uploadOne(base: String, token: String, username: String, uri: android.net.Uri, name: String, mime: String) {
        val mediaBody = object : RequestBody() {
            override fun contentType() = mime.toMediaTypeOrNull()
            override fun contentLength() = -1L
            override fun writeTo(sink: BufferedSink) {
                val input = contentResolver.openInputStream(uri) ?: throw IOException("Dosya okunamadı: $name")
                input.use { stream ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        if (cancelled) throw IOException("Upload cancelled")
                        val count = stream.read(buffer)
                        if (count == -1) break
                        sink.write(buffer, 0, count)
                    }
                }
            }
        }
        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("username", username)
            .addFormDataPart("originalName", name)
            .addFormDataPart("file", name, mediaBody)
            .build()
        val request = Request.Builder().url("$base/api/upload")
            .addHeader("X-Upload-Token", token).post(body).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("Sunucu yanıtı: ${response.code}")
        }
    }
}
