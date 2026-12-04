package com.recomp.app.nutrition

import org.junit.Assert.*
import org.junit.Test

class NutritionTest {
    @Test fun portionScalesAllNutrients() {
        val p = Nutrients(200.0, 20.0, 30.0, 5.0, 4.0).portion(150.0)
        assertEquals(300, p.roundedCalories())
        assertEquals(30.0, p.protein, 0.000001)
        assertEquals(45.0, p.carbs!!, 0.000001)
        assertEquals(7.5, p.fat!!, 0.000001)
        assertEquals(6.0, p.fiber!!, 0.000001)
    }
    @Test fun unknownRemainsUnknown() {
        assertNull(Nutrients(100.0, 2.0, null, 0.0, null).portion(50.0).carbs)
        assertEquals(KnownTotal(12.0, 1), totalKnown(listOf(12.0, null, 0.0)))
    }
    @Test fun rejectsInvalidValues() {
        assertTrue(runCatching { Nutrients(Double.NaN, 1.0, null, null, null) }.isFailure)
        assertTrue(runCatching { Nutrients(1.0, 1.0, null, null, null).portion(0.0) }.isFailure)
        assertTrue(runCatching { Nutrients(1.0, 1.0, null, null, null).portion(Double.POSITIVE_INFINITY) }.isFailure)
    }
    @Test fun catalogSearchAndMissingValues() {
        val foods = FoodCatalog.parse(sequenceOf("fdc_id\tname\taliases\tkcal\tprotein\tcarbs\tfat\tfiber",
            "1\tRice, cooked\tarroz cocido\t130\t2.7\t28\t0.3\t",
            "2\tEgg, cooked\thuevo cocido\t155\t13\t1.1\t11\t0"))
        assertEquals(1L, FoodCatalog.search(foods, "ARROZ cócido").single().fdcId)
        assertNull(foods.first().per100g.fiber)
        assertEquals(0.0, foods.last().per100g.fiber!!, 0.0)
        assertTrue(FoodCatalog.search(foods, "").isEmpty())
    }
    @Test fun duplicateIdsRejected() {
        val header = "fdc_id\tname\taliases\tkcal\tprotein\tcarbs\tfat\tfiber"
        val row = "1\tRice\tarroz\t130\t2.7\t28\t0.3\t"
        assertTrue(runCatching { FoodCatalog.parse(sequenceOf(header, row, row)) }.isFailure)
    }
}
