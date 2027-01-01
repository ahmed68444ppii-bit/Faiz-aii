package com.example.ui.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.security.MessageDigest

data class EncodedImageResult(
    val base64: String,
    val sha256Hash: String,
    val byteSize: Int
)

fun decodeBase64ToBitmap(base64Data: String): Bitmap? {
    if (base64Data.isBlank()) return null
    return runCatching {
        val clean = if (base64Data.contains(",")) base64Data.substringAfter(",") else base64Data
        val bytes = Base64.decode(clean, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }.getOrNull()
}

fun encodeUriImageToBase64(
    context: Context,
    uri: Uri,
    maxDimensionPx: Int = 720,
    jpegQuality: Int = 72
): EncodedImageResult? {
    return runCatching {
        val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        val original = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size) ?: return null

        val maxSide = maxOf(original.width, original.height)
        val scaled = if (maxSide > maxDimensionPx) {
            val ratio = maxDimensionPx.toFloat() / maxSide.toFloat()
            val targetW = (original.width * ratio).toInt().coerceAtLeast(1)
            val targetH = (original.height * ratio).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(original, targetW, targetH, true)
        } else {
            original
        }

        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, jpegQuality, out)
        val compressedBytes = out.toByteArray()
        if (scaled != original) scaled.recycle()
        original.recycle()

        val digest = MessageDigest.getInstance("SHA-256").digest(rawBytes)
        val hexHash = digest.joinToString("") { "%02x".format(it) }
        val encoded = Base64.encodeToString(compressedBytes, Base64.NO_WRAP)

        EncodedImageResult(
            base64 = encoded,
            sha256Hash = hexHash,
            byteSize = compressedBytes.size
        )
    }.getOrNull()
}

fun readUriBytes(context: Context, uri: Uri, maxBytes: Int = 6 * 1024 * 1024): Pair<ByteArray, String>? {
    return runCatching {
        val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            val buf = input.readBytes()
            if (buf.size > maxBytes) buf.copyOf(maxBytes) else buf
        } ?: return null
        bytes to mime
    }.getOrNull()
}

fun decodeBase64ToBytes(base64Data: String): ByteArray? {
    if (base64Data.isBlank()) return null
    return runCatching {
        val clean = if (base64Data.contains(",")) base64Data.substringAfter(",") else base64Data
        Base64.decode(clean, Base64.DEFAULT)
    }.getOrNull()
}
