package com.quickmeds24.pharmacy.util

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody

object PartnerFileUploader {

    fun getDisplayName(context: Context, uri: Uri): String {
        try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val name = cursor.getString(0)
                    if (!name.isNullOrBlank()) return name
                }
            }
        } catch (_: Exception) {
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "upload.bin"
    }

    fun uriToMultipartPart(context: Context, uri: Uri, fieldName: String = "file"): MultipartBody.Part? {
        return try {
            val fileName = getDisplayName(context, uri)
            val mime = context.contentResolver.getType(uri) ?: when {
                fileName.endsWith(".pdf", true) -> "application/pdf"
                fileName.endsWith(".xlsx", true) -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                fileName.endsWith(".csv", true) -> "text/csv"
                fileName.endsWith(".png", true) -> "image/png"
                else -> "image/jpeg"
            }
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
            val body = bytes.toRequestBody(mime.toMediaTypeOrNull())
            MultipartBody.Part.createFormData(fieldName, fileName, body)
        } catch (_: Exception) {
            null
        }
    }
}

