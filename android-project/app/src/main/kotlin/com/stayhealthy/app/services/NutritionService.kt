package com.stayhealthy.app.services

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.stayhealthy.shared.MacroParser
import com.stayhealthy.shared.MealMacroInput

/**
 * Decouples meal macro acquisition from UI & Firestore.
 * Phase 1: Opens Shared Gem and parses clipboard output via MacroParser.
 * Phase 2: Swap implementation to call Gemini Flash-Lite Structured Output API.
 */
interface NutritionInputProvider {
    fun parseClipboardText(rawText: String): MealMacroInput?
}

class SharedGemNutritionService(
    private val sharedGemUrl: String,
) : NutritionInputProvider {
    fun buildOpenGemIntent(): Intent =
        Intent(Intent.ACTION_VIEW, Uri.parse(sharedGemUrl))

    fun readAndParseClipboard(context: Context): MealMacroInput? {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clipText = clipboard?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
            ?: return null
        return parseClipboardText(clipText)
    }

    override fun parseClipboardText(rawText: String): MealMacroInput? =
        MacroParser.parse(rawText)
}
