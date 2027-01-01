package com.stayhealthy.app.services

import android.content.Context

object SharedGemConfig {
    private const val GENERIC_GEMINI_URL = "https://gemini.google.com/app"
    const val DEFAULT_SHARED_GEM_URL =
        "https://gemini.google.com/customize/skills/d/16t1YFzqswiOMGXvhdbwKO6uz6-QXWvKf?usp=sharing"
    const val DEFAULT_NUTRITION_PROMPT =
        "Bạn là chuyên gia dinh dưỡng am hiểu ẩm thực Việt Nam. " +
            "Khi tôi gửi ảnh bữa ăn (có thể kèm ghi chú khẩu phần), hãy ước lượng tổng Protein, Carbs, Fat (đơn vị gram, làm tròn số nguyên). " +
            "KHÔNG giải thích dài dòng, chỉ trả về duy nhất 1 dòng theo đúng cấu trúc:\n" +
            "MACRO|Tên món ăn ngắn gọn|P:số|C:số|F:số"

    private const val PREFS_NAME = "stay_healthy_prefs"
    private const val KEY_SHARED_GEM_URL = "shared_gem_url"

    fun getUrl(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_SHARED_GEM_URL, null)?.trim()
        return if (saved.isNullOrEmpty() || saved == GENERIC_GEMINI_URL) {
            DEFAULT_SHARED_GEM_URL
        } else {
            saved
        }
    }

    fun saveUrl(context: Context, url: String) {
        val normalized = url.trim().ifEmpty { DEFAULT_SHARED_GEM_URL }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SHARED_GEM_URL, normalized)
            .apply()
    }

    fun isCustomGemConfigured(url: String): Boolean {
        val trimmed = url.trim()
        return trimmed.isNotEmpty() && trimmed != GENERIC_GEMINI_URL
    }
}
