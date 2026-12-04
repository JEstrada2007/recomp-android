package com.recomp.app.nutrition

import java.text.Normalizer
import java.util.Locale
import kotlin.math.roundToInt

data class Nutrients(
    val kcal: Double,
    val protein: Double,
    val carbs: Double?,
    val fat: Double?,
    val fiber: Double?
) {
    init {
        require(listOfNotNull(kcal, protein, carbs, fat, fiber).all { it.isFinite() && it >= 0 })
    }

    fun portion(grams: Double): Nutrients {
        require(grams.isFinite() && grams > 0 && grams <= 10000)
        val factor = grams / 100.0
        return Nutrients(kcal * factor, protein * factor, carbs?.times(factor),
            fat?.times(factor), fiber?.times(factor))
    }

    fun roundedCalories(): Int = kcal.roundToInt()
}

data class Food(val fdcId: Long, val name: String, val aliases: String, val per100g: Nutrients)

object FoodCatalog {
    private const val HEADER = "fdc_id\tname\taliases\tkcal\tprotein\tcarbs\tfat\tfiber"

    fun parse(lines: Sequence<String>): List<Food> {
        val iterator = lines.iterator()
        require(iterator.hasNext() && iterator.next() == HEADER) { "Formato de catálogo desconocido" }
        val ids = HashSet<Long>()
        val result = mutableListOf<Food>()
        while (iterator.hasNext()) {
            val row = iterator.next()
            if (row.isBlank()) continue
            val fields = row.split('\t', limit = 8)
            require(fields.size == 8)
            fun optional(index: Int): Double? = fields[index].takeIf { it.isNotEmpty() }?.toDouble()
            val id = fields[0].toLong()
            require(id > 0 && ids.add(id) && fields[1].isNotBlank())
            result.add(Food(id, fields[1], fields[2], Nutrients(fields[3].toDouble(),
                fields[4].toDouble(), optional(5), optional(6), optional(7))))
        }
        return result
    }

    fun search(foods: List<Food>, query: String, limit: Int = 12): List<Food> {
        require(limit > 0)
        val terms = normalize(query).split(Regex("\\s+")).filter { it.isNotBlank() }
        if (terms.isEmpty()) return emptyList()
        return foods.asSequence().filter {
            val target = normalize(it.name + " " + it.aliases)
            terms.all { term -> target.contains(term) }
        }.take(limit).toList()
    }

    private fun normalize(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "").lowercase(Locale.ROOT).trim()
}

/** Null means not measured, not zero. Return known subtotal and missing count. */
data class KnownTotal(val grams: Double, val missing: Int)
fun totalKnown(values: List<Double?>): KnownTotal =
    KnownTotal(values.filterNotNull().sum(), values.count { it == null })
