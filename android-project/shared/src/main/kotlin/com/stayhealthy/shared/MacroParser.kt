package com.stayhealthy.shared

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/**
 * Shared nutrition input model decoupling UI/Firestore from the AI provider.
 * Phase 1 parses this from the Shared Gem clipboard output; Phase 2 fills it from Gemini API.
 */
@Serializable
data class MealMacroInput(
    val mealName: String,
    val protein: Int,
    val carbs: Int,
    val fat: Int,
    val calories: Int = MacroParser.calculateCalories(protein, carbs, fat),
)

object MacroParser {
    private val MACRO_REGEX = Regex(
        pattern = """MACRO\s*\|\s*([^|\n]+?)\s*\|\s*P:\s*(\d+(?:\.\d+)?)g?\s*\|\s*C:\s*(\d+(?:\.\d+)?)g?\s*\|\s*F:\s*(\d+(?:\.\d+)?)g?""",
        option = RegexOption.IGNORE_CASE,
    )

    fun calculateCalories(protein: Int, carbs: Int, fat: Int): Int =
        (protein * 4) + (carbs * 4) + (fat * 9)

    fun parse(rawText: String): MealMacroInput? {
        val match = MACRO_REGEX.find(rawText) ?: return null
        val mealName = match.groupValues[1].trim()
        if (mealName.isEmpty()) return null

        val protein = match.groupValues[2].toDoubleOrNull()?.roundToInt() ?: return null
        val carbs = match.groupValues[3].toDoubleOrNull()?.roundToInt() ?: return null
        val fat = match.groupValues[4].toDoubleOrNull()?.roundToInt() ?: return null

        return MealMacroInput(
            mealName = mealName,
            protein = protein,
            carbs = carbs,
            fat = fat,
            calories = calculateCalories(protein, carbs, fat),
        )
    }
}
