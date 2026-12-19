package com.example.finalproject.util

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions

/**
 * 100% on-device screenshot OCR helper powered by ML Kit Chinese Text Recognition.
 * Never uploads images or extracted text to any external server.
 */
object ScreenshotOcrHelper {

    fun recognizeFromUri(
        context: Context,
        imageUri: Uri,
        onSuccess: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        val image = try {
            InputImage.fromFilePath(context, imageUri)
        } catch (e: Exception) {
            onError("無法讀取所選圖片，請重新選擇")
            return
        }

        val recognizer = TextRecognition.getClient(
            ChineseTextRecognizerOptions.Builder().build()
        )
        recognizer.process(image)
            .addOnSuccessListener { visionText ->
                val extracted = visionText.text
                    .lines()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .joinToString("\n")
                if (extracted.isBlank()) {
                    onError("圖片中未辨識到清晰文字，建議裁切或手動貼上")
                } else {
                    onSuccess(extracted)
                }
            }
            .addOnFailureListener {
                onError("本機文字辨識失敗，請稍後再試")
            }
            .addOnCompleteListener {
                recognizer.close()
            }
    }
}
