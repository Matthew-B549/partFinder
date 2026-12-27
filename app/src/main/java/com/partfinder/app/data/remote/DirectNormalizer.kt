package com.partfinder.app.data.remote

import com.partfinder.app.domain.model.Component
import com.partfinder.app.domain.model.ComponentCategory
import com.partfinder.app.domain.model.LifecycleStatus

/**
 * Normalizes messy DigiKey v4 & Mouser API fields into the unified [Component] model
 * and merges distributor offers by normalized MPN.
 */
object DirectNormalizer {

    private val footprintRules: List<Pair<Regex, (MatchResult) -> String>> = listOf(
        Regex("\\b0201\\b") to { "0201" },
        Regex("\\b0402\\b") to { "0402" },
        Regex("\\b0603\\b") to { "0603" },
        Regex("\\b0805\\b") to { "0805" },
        Regex("\\b1206\\b") to { "1206" },
        Regex("\\b1210\\b") to { "1210" },
        Regex("\\b2512\\b") to { "2512" },
        Regex("SOT-?23-?6|TSOT-?23-?6") to { "SOT-23-6" },
        Regex("SOT-?23-?5|TSOT-?23-?5|SC-?74A") to { "SOT-23-5" },
        Regex("SOT-?23(-?3)?|TO-?236") to { "SOT-23" },
        Regex("SOT-?223") to { "SOT-223" },
        Regex("VSSOP-?8|MSOP-?8") to { "VSSOP-8" },
        Regex("SOIC-?8|8-?SOIC|8-?SO\\b") to { "SOIC-8" },
        Regex("SOIC-?14|14-?SOIC") to { "SOIC-14" },
        Regex("SOIC-?16|16-?SOIC") to { "SOIC-16" },
        Regex("TSSOP-?(\\d+)|(\\d+)-?TSSOP") to { m ->
            val pins = m.groupValues[1].ifBlank { m.groupValues[2] }
            "TSSOP-$pins"
        },
        Regex("(?:V|W|U|T|ML)?QFN-?(\\d+)|(\\d+)-?(?:V|W|U|T)?QFN|TDSON-?8") to { m ->
            val pins = m.groupValues[1].ifBlank { m.groupValues[2] }.ifBlank { "8" }
            "QFN-$pins"
        },
        Regex("LQFP-?(\\d+)|(\\d+)-?LQFP") to { m ->
            val pins = m.groupValues[1].ifBlank { m.groupValues[2] }
            "LQFP-$pins"
        },
        Regex("TO-?220") to { "TO-220" },
        Regex("TO-?252|DPAK") to { "DPAK" },
        Regex("TO-?263|D2PAK") to { "D2PAK" },
    )

    fun normalizeFootprint(raw: String): String {
        val upper = raw.uppercase().trim()
        if (upper.isBlank()) return "Unknown"
        for ((regex, mapper) in footprintRules) {
            val match = regex.find(upper)
            if (match != null) return mapper(match)
        }
        return raw.trim().take(20)
    }

    fun normalizeLifecycle(raw: String): LifecycleStatus {
        val s = raw.lowercase()
        return when {
            s.contains("obsolete") || s.contains("end of life") || s.contains("eol") || s.contains("discontinued") ->
                LifecycleStatus.OBSOLETE
            s.contains("not for new") || s.contains("nrnd") || s.contains("last time buy") ->
                LifecycleStatus.NRND
            s.contains("preliminary") || s.contains("new product") ->
                LifecycleStatus.PRELIMINARY
            s.contains("active") || s.contains("in production") ->
                LifecycleStatus.ACTIVE
            else -> LifecycleStatus.UNKNOWN
        }
    }

    fun inferCategory(categoryText: String, description: String): ComponentCategory {
        val s = "$categoryText $description".lowercase()
        return when {
            s.contains("resistor") || Regex("\\bres\\b").containsMatchIn(s) -> ComponentCategory.RESISTOR
            s.contains("capacitor") || Regex("\\bcap\\b").containsMatchIn(s) || s.contains("mlcc") ->
                ComponentCategory.CAPACITOR
            s.contains("op amp") || s.contains("op-amp") || s.contains("opamp") || s.contains("operational amplifier") ->
                ComponentCategory.OP_AMP
            s.contains("mosfet") || s.contains("fet - single") || s.contains("n-ch") || s.contains("p-ch") ->
                ComponentCategory.MOSFET
            s.contains("voltage regulator") || s.contains("ldo") || s.contains("reg linear") || s.contains("buck") ->
                ComponentCategory.VOLTAGE_REGULATOR
            s.contains("microcontroller") || s.contains("mcu") -> ComponentCategory.MICROCONTROLLER
            else -> ComponentCategory.OTHER
        }
    }

    fun parsePrice(raw: String?): Double? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.replace(Regex("[^0-9.]"), "")
        return cleaned.toDoubleOrNull()
    }

    fun parseStock(raw: String?): Int {
        if (raw.isNullOrBlank()) return 0
        val match = Regex("\\d+").find(raw.replace(",", ""))
        return match?.value?.toIntOrNull() ?: 0
    }

    fun mergeComponents(
        digiKeyList: List<Component>,
        mouserList: List<Component>,
    ): List<Component> {
        val byMpn = LinkedHashMap<String, Component>()

        fun ingest(part: Component) {
            val key = part.mpn.trim().uppercase()
            if (key.isBlank()) return
            val existing = byMpn[key]
            if (existing == null) {
                byMpn[key] = part
                return
            }

            val mergedOffers = existing.offers.toMutableList()
            for (offer in part.offers) {
                val idx = mergedOffers.indexOfFirst { it.distributor == offer.distributor }
                if (idx == -1) {
                    mergedOffers += offer
                } else if (offer.stockCount > mergedOffers[idx].stockCount) {
                    mergedOffers[idx] = offer
                }
            }

            byMpn[key] = existing.copy(
                description = existing.description.ifBlank { part.description },
                packageFootprint = if (existing.packageFootprint == "Unknown") part.packageFootprint else existing.packageFootprint,
                category = if (existing.category == ComponentCategory.OTHER) part.category else existing.category,
                lifecycleStatus = if (existing.lifecycleStatus == LifecycleStatus.UNKNOWN) part.lifecycleStatus else existing.lifecycleStatus,
                imageUrl = existing.imageUrl ?: part.imageUrl,
                attributes = part.attributes + existing.attributes,
                offers = mergedOffers,
            )
        }

        digiKeyList.forEach(::ingest)
        mouserList.forEach(::ingest)
        return byMpn.values.toList()
    }
}
