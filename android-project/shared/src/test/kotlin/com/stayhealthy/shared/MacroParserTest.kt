package com.stayhealthy.shared

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MacroParserTest {
    @Test
    fun parsesExactGemLine() {
        val result = MacroParser.parse("MACRO|Cơm tấm sườn bì chả|P:38|C:72|F:22")
        assertEquals(
            MealMacroInput(
                mealName = "Cơm tấm sườn bì chả",
                protein = 38,
                carbs = 72,
                fat = 22,
                calories = 638,
            ),
            result,
        )
    }

    @Test
    fun parsesNoisyOutputWithDecimalsUnitsAndWhitespace() {
        val noisy = """
            Đây là ước lượng cho bữa ăn của bạn:
            macro | Phở bò tái nạm | P: 32.6g | C: 58.2g | F: 14.4g
            Chúc bạn tập tốt!
        """.trimIndent()

        val result = MacroParser.parse(noisy)
        assertEquals(
            MealMacroInput(
                mealName = "Phở bò tái nạm",
                protein = 33,
                carbs = 58,
                fat = 14,
                calories = 490,
            ),
            result,
        )
    }

    @Test
    fun returnsNullForInvalidInput() {
        assertNull(MacroParser.parse("Hôm nay ăn bún bò Huế"))
        assertNull(MacroParser.parse("MACRO||P:10|C:20|F:5"))
    }
}
