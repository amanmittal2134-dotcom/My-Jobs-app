package com.example.engine

import com.example.data.JobLead
import kotlin.math.roundToInt

enum class SalaryExperienceTier(
    val label: String,
    val shortLabel: String,
    val sortOrder: Int,
) {
    FRESHER("0–1 yr (Fresher)", "0–1y", 0),
    JUNIOR("1–3 yrs (Junior)", "1–3y", 1),
    MID("3–5 yrs (Mid)", "3–5y", 2),
    SENIOR("5+ yrs (Senior)", "5+y", 3),
    UNSPECIFIED("Exp Unlisted", "N/A", 4),
}

enum class SalaryDisplayUnit(
    val shortLabel: String,
    val axisSuffix: String,
    val fullLabel: String,
) {
    INR_LPA("₹ LPA", "L", "INR Lakhs / Year"),
    USD_K("\$K / yr", "K", "USD Thousands / Year"),
}

enum class SalaryChartViewMode(val label: String) {
    BY_ROLE_AND_EXPERIENCE("Role × Exp"),
    BY_ROLE_RANGE("Min–Max Range"),
    BY_EXPERIENCE_PROGRESSION("Exp Curve"),
}

data class ParsedSalaryOffer(
    val minLpa: Double,
    val maxLpa: Double,
    val midLpa: Double,
    val minUsdK: Double,
    val maxUsdK: Double,
    val midUsdK: Double,
    val rawDisplay: String,
    val sourceCurrency: String,
    val indianCurrency: Boolean,
)

data class SalaryLeadObservation(
    val lead: JobLead,
    val roleCategory: String,
    val experienceTier: SalaryExperienceTier,
    val offer: ParsedSalaryOffer,
)

data class SalaryCellStats(
    val roleCategory: String,
    val experienceTier: SalaryExperienceTier,
    val sampleCount: Int,
    val avgLpa: Double,
    val minLpa: Double,
    val maxLpa: Double,
    val medianLpa: Double,
    val avgUsdK: Double,
    val minUsdK: Double,
    val maxUsdK: Double,
    val medianUsdK: Double,
    val topCompany: String,
    val observations: List<SalaryLeadObservation>,
) {
    fun avgFor(unit: SalaryDisplayUnit): Double =
        if (unit == SalaryDisplayUnit.INR_LPA) avgLpa else avgUsdK

    fun minFor(unit: SalaryDisplayUnit): Double =
        if (unit == SalaryDisplayUnit.INR_LPA) minLpa else minUsdK

    fun maxFor(unit: SalaryDisplayUnit): Double =
        if (unit == SalaryDisplayUnit.INR_LPA) maxLpa else maxUsdK
}

data class RoleSalarySummary(
    val roleCategory: String,
    val totalCount: Int,
    val overallAvgLpa: Double,
    val overallMinLpa: Double,
    val overallMaxLpa: Double,
    val overallAvgUsdK: Double,
    val overallMinUsdK: Double,
    val overallMaxUsdK: Double,
    val byExperience: Map<SalaryExperienceTier, SalaryCellStats>,
) {
    fun avgFor(unit: SalaryDisplayUnit): Double =
        if (unit == SalaryDisplayUnit.INR_LPA) overallAvgLpa else overallAvgUsdK

    fun minFor(unit: SalaryDisplayUnit): Double =
        if (unit == SalaryDisplayUnit.INR_LPA) overallMinLpa else overallMinUsdK

    fun maxFor(unit: SalaryDisplayUnit): Double =
        if (unit == SalaryDisplayUnit.INR_LPA) overallMaxLpa else overallMaxUsdK
}

data class ExperienceTierSummary(
    val tier: SalaryExperienceTier,
    val totalCount: Int,
    val avgLpa: Double,
    val minLpa: Double,
    val maxLpa: Double,
    val avgUsdK: Double,
    val minUsdK: Double,
    val maxUsdK: Double,
    val topRole: String,
    val observations: List<SalaryLeadObservation>,
) {
    fun avgFor(unit: SalaryDisplayUnit): Double =
        if (unit == SalaryDisplayUnit.INR_LPA) avgLpa else avgUsdK

    fun minFor(unit: SalaryDisplayUnit): Double =
        if (unit == SalaryDisplayUnit.INR_LPA) minLpa else minUsdK

    fun maxFor(unit: SalaryDisplayUnit): Double =
        if (unit == SalaryDisplayUnit.INR_LPA) maxLpa else maxUsdK
}

data class SalaryAnalyticsSnapshot(
    val totalLeadsAnalyzed: Int,
    val leadsWithSalary: Int,
    val recommendedUnit: SalaryDisplayUnit,
    val activeTiers: List<SalaryExperienceTier>,
    val roleSummaries: List<RoleSalarySummary>,
    val experienceSummaries: List<ExperienceTierSummary>,
    val observations: List<SalaryLeadObservation>,
    val overallAvgLpa: Double,
    val overallAvgUsdK: Double,
    val highestOfferLpa: Double,
    val highestOfferUsdK: Double,
    val highestOfferRole: String,
    val highestOfferCompany: String,
)

object SalaryAnalyticsEngine {

    private const val INR_PER_USD = 85.0
    private const val USD_PER_EUR = 1.08
    private const val USD_PER_GBP = 1.26

    private val LPA_REGEX = Regex(
        """(?:₹|INR|Rs\.?)?\s*(\d{1,3}(?:\.\d{1,2})?)\s*(?:(?:[-–to]{1,4})\s*(?:₹|INR|Rs\.?)?\s*(\d{1,3}(?:\.\d{1,2})?))?\s*(?:LPA|L\.P\.A\.?|Lakhs?(?:\s*P\.?A\.?)?|Lacs?(?:\s*P\.?A\.?)?|Lac(?:\s*P\.?A\.?)?|L\b(?=\s*(?:PA|P\.A\.|per\s+annum|salary|ctc)))""",
        RegexOption.IGNORE_CASE,
    )

    private val FOREIGN_CURRENCY_REGEX = Regex(
        """([$£€]|USD|EUR|GBP)\s*(\d{1,3}(?:,\d{3})*(?:\.\d{1,2})?)\s*([kK])?(?:\s*(?:[-–to]{1,4})\s*(?:[$£€]|USD|EUR|GBP)?\s*(\d{1,3}(?:,\d{3})*(?:\.\d{1,2})?)\s*([kK])?)?(?:\s*(?:/|\bper\b)?\s*(yr|year|annum|pa|p\.a\.|mo|month|pm|p\.m\.|hr|hour)\b)?""",
        RegexOption.IGNORE_CASE,
    )

    private val INR_EXPLICIT_REGEX = Regex(
        """(?:₹|INR|Rs\.?)\s*(\d[\d,]*(?:\.\d{1,2})?)\s*([kK])?(?:\s*(?:[-–to]{1,4})\s*(?:₹|INR|Rs\.?)?\s*(\d[\d,]*(?:\.\d{1,2})?)\s*([kK])?)?(?:\s*(?:/|\bper\b)?\s*(yr|year|annum|pa|p\.a\.|mo|month|pm|p\.m\.|stipend)\b)?""",
        RegexOption.IGNORE_CASE,
    )

    private val MONTHLY_K_REGEX = Regex(
        """\b(\d{2,3})\s*([kK])\s*(?:(?:[-–to]{1,4})\s*(\d{2,3})\s*([kK]))?\s*(?:/|\bper\b)\s*(mo|month|pm|p\.m\.|yr|year|annum)\b""",
        RegexOption.IGNORE_CASE,
    )

    fun analyze(leads: List<JobLead>): SalaryAnalyticsSnapshot {
        val observations = leads.mapNotNull { lead ->
            val offer = parseOfferedSalary(lead) ?: return@mapNotNull null
            val role = normalizeRoleCategory(lead.jobTitle)
            val tier = classifyExperienceTier(lead.experience, lead.jobTitle, lead.jobDescription)
            SalaryLeadObservation(
                lead = lead,
                roleCategory = role,
                experienceTier = tier,
                offer = offer,
            )
        }

        if (observations.isEmpty()) {
            val indianMajority = leads.count {
                ApifyNormalizer.isIndianLocation(it.location) || it.sourcePlatform == "NAUKRI_JOBS"
            } >= (leads.size / 2.0)
            return SalaryAnalyticsSnapshot(
                totalLeadsAnalyzed = leads.size,
                leadsWithSalary = 0,
                recommendedUnit = if (indianMajority) SalaryDisplayUnit.INR_LPA else SalaryDisplayUnit.USD_K,
                activeTiers = emptyList(),
                roleSummaries = emptyList(),
                experienceSummaries = emptyList(),
                observations = emptyList(),
                overallAvgLpa = 0.0,
                overallAvgUsdK = 0.0,
                highestOfferLpa = 0.0,
                highestOfferUsdK = 0.0,
                highestOfferRole = "",
                highestOfferCompany = "",
            )
        }

        val indianCount = observations.count { it.offer.indianCurrency }
        val recommendedUnit = if (indianCount * 2 >= observations.size) {
            SalaryDisplayUnit.INR_LPA
        } else {
            SalaryDisplayUnit.USD_K
        }

        val activeTiers = SalaryExperienceTier.entries.filter { tier ->
            observations.any { it.experienceTier == tier }
        }

        val roleSummaries = observations
            .groupBy { it.roleCategory }
            .map { (role, roleObs) ->
                val byExp = roleObs
                    .groupBy { it.experienceTier }
                    .mapValues { (tier, cellObs) -> buildCellStats(role, tier, cellObs) }
                val sortedLpas = roleObs.map { it.offer.midLpa }.sorted()
                RoleSalarySummary(
                    roleCategory = role,
                    totalCount = roleObs.size,
                    overallAvgLpa = roleObs.map { it.offer.midLpa }.average(),
                    overallMinLpa = roleObs.minOf { it.offer.minLpa },
                    overallMaxLpa = roleObs.maxOf { it.offer.maxLpa },
                    overallAvgUsdK = roleObs.map { it.offer.midUsdK }.average(),
                    overallMinUsdK = roleObs.minOf { it.offer.minUsdK },
                    overallMaxUsdK = roleObs.maxOf { it.offer.maxUsdK },
                    byExperience = byExp,
                )
            }
            .sortedWith(
                compareByDescending<RoleSalarySummary> { it.totalCount }
                    .thenByDescending { it.overallAvgLpa }
            )

        val experienceSummaries = activeTiers.map { tier ->
            val tierObs = observations.filter { it.experienceTier == tier }
            val topRole = tierObs
                .groupBy { it.roleCategory }
                .maxByOrNull { (_, list) -> list.map { it.offer.midLpa }.average() }
                ?.key
                .orEmpty()
            ExperienceTierSummary(
                tier = tier,
                totalCount = tierObs.size,
                avgLpa = tierObs.map { it.offer.midLpa }.average(),
                minLpa = tierObs.minOf { it.offer.minLpa },
                maxLpa = tierObs.maxOf { it.offer.maxLpa },
                avgUsdK = tierObs.map { it.offer.midUsdK }.average(),
                minUsdK = tierObs.minOf { it.offer.minUsdK },
                maxUsdK = tierObs.maxOf { it.offer.maxUsdK },
                topRole = topRole,
                observations = tierObs,
            )
        }.sortedBy { it.tier.sortOrder }

        val topObservation = observations.maxByOrNull { it.offer.maxLpa }
        return SalaryAnalyticsSnapshot(
            totalLeadsAnalyzed = leads.size,
            leadsWithSalary = observations.size,
            recommendedUnit = recommendedUnit,
            activeTiers = activeTiers,
            roleSummaries = roleSummaries,
            experienceSummaries = experienceSummaries,
            observations = observations,
            overallAvgLpa = observations.map { it.offer.midLpa }.average(),
            overallAvgUsdK = observations.map { it.offer.midUsdK }.average(),
            highestOfferLpa = topObservation?.offer?.maxLpa ?: 0.0,
            highestOfferUsdK = topObservation?.offer?.maxUsdK ?: 0.0,
            highestOfferRole = topObservation?.roleCategory.orEmpty(),
            highestOfferCompany = topObservation?.lead?.companyName.orEmpty(),
        )
    }

    private fun buildCellStats(
        role: String,
        tier: SalaryExperienceTier,
        cellObs: List<SalaryLeadObservation>,
    ): SalaryCellStats {
        val sortedLpas = cellObs.map { it.offer.midLpa }.sorted()
        val sortedUsdKs = cellObs.map { it.offer.midUsdK }.sorted()
        val topCompany = cellObs.maxByOrNull { it.offer.midLpa }?.lead?.companyName.orEmpty()
        return SalaryCellStats(
            roleCategory = role,
            experienceTier = tier,
            sampleCount = cellObs.size,
            avgLpa = sortedLpas.average(),
            minLpa = cellObs.minOf { it.offer.minLpa },
            maxLpa = cellObs.maxOf { it.offer.maxLpa },
            medianLpa = medianOf(sortedLpas),
            avgUsdK = sortedUsdKs.average(),
            minUsdK = cellObs.minOf { it.offer.minUsdK },
            maxUsdK = cellObs.maxOf { it.offer.maxUsdK },
            medianUsdK = medianOf(sortedUsdKs),
            topCompany = topCompany,
            observations = cellObs,
        )
    }

    private fun medianOf(sorted: List<Double>): Double {
        if (sorted.isEmpty()) return 0.0
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2.0
    }

    fun parseOfferedSalary(lead: JobLead): ParsedSalaryOffer? {
        val indianHint = ApifyNormalizer.isIndianLocation(lead.location) ||
            lead.sourcePlatform == "NAUKRI_JOBS"

        val candidates = listOf(
            lead.salaryText,
            lead.stageNotes,
            lead.jobTitle,
            lead.jobDescription,
        )
        for (candidate in candidates) {
            if (candidate.isBlank()) continue
            val parsed = parseSalaryString(candidate, preferIndianCurrency = indianHint)
            if (parsed != null) return parsed
        }
        return null
    }

    fun parseSalaryString(raw: String, preferIndianCurrency: Boolean = true): ParsedSalaryOffer? {
        val text = raw.trim()
        if (text.isBlank()) return null
        if (text.equals("not disclosed", ignoreCase = true)) return null

        // 1. INR LPA / Lakhs / Lacs
        LPA_REGEX.find(text)?.let { m ->
            val v1 = m.groupValues[1].toDoubleOrNull() ?: return@let
            val v2 = m.groupValues[2].toDoubleOrNull() ?: v1
            val minLpa = minOf(v1, v2)
            val maxLpa = maxOf(v1, v2)
            if (minLpa in 0.5..250.0 && maxLpa in 0.5..300.0) {
                return buildFromLpa(minLpa, maxLpa, m.value.trim(), "INR", indian = true)
            }
        }

        // 2. Foreign currencies (USD / EUR / GBP)
        FOREIGN_CURRENCY_REGEX.find(text)?.let { m ->
            val symbol = m.groupValues[1].uppercase()
            val n1 = parseRawNumeric(m.groupValues[2], hasKSuffix = m.groupValues[3].isNotEmpty())
            val n2 = if (m.groupValues[4].isNotEmpty()) {
                val rawSecond = parseRawNumeric(m.groupValues[4], false)
                val secondHasK = m.groupValues[5].isNotEmpty() || (m.groupValues[3].isNotEmpty() && rawSecond != null && rawSecond < 1000.0)
                parseRawNumeric(m.groupValues[4], hasKSuffix = secondHasK)
            } else null

            if (n1 != null) {
                val rawMin = minOf(n1, n2 ?: n1)
                val rawMax = maxOf(n1, n2 ?: n1)
                val period = m.groupValues[6].lowercase()
                val fxToUsd = when {
                    symbol == "€" || symbol == "EUR" -> USD_PER_EUR
                    symbol == "£" || symbol == "GBP" -> USD_PER_GBP
                    else -> 1.0
                }
                val currencyLabel = when {
                    symbol == "€" || symbol == "EUR" -> "EUR"
                    symbol == "£" || symbol == "GBP" -> "GBP"
                    else -> "USD"
                }

                val (annualUsdMin, annualUsdMax) = when {
                    period.startsWith("hr") || period.startsWith("hour") ->
                        (rawMin * 2080.0 * fxToUsd) to (rawMax * 2080.0 * fxToUsd)
                    period.startsWith("mo") || period == "pm" || period == "p.m." ->
                        (rawMin * 12.0 * fxToUsd) to (rawMax * 12.0 * fxToUsd)
                    else -> {
                        val effectiveMin = if (rawMin in 20.0..600.0 && m.groupValues[3].isEmpty() && period.isEmpty()) rawMin * 1000.0 else rawMin
                        val effectiveMax = if (rawMax in 20.0..600.0 && m.groupValues[5].isEmpty() && period.isEmpty()) rawMax * 1000.0 else rawMax
                        (effectiveMin * fxToUsd) to (effectiveMax * fxToUsd)
                    }
                }

                if (annualUsdMin in 3_000.0..1_000_000.0 && annualUsdMax in 3_000.0..1_200_000.0) {
                    return buildFromUsdK(annualUsdMin / 1000.0, annualUsdMax / 1000.0, m.value.trim(), currencyLabel, indian = false)
                }
            }
        }

        // 3. Explicit INR symbol/prefix (₹ / INR / Rs.) - handles monthly, annual, and k-notation
        INR_EXPLICIT_REGEX.find(text)?.let { m ->
            val n1 = parseRawNumeric(m.groupValues[1], hasKSuffix = m.groupValues[2].isNotEmpty())
            val n2 = if (m.groupValues[3].isNotEmpty()) {
                val rawSecond = parseRawNumeric(m.groupValues[3], false)
                val secondHasK = m.groupValues[4].isNotEmpty() || (m.groupValues[2].isNotEmpty() && rawSecond != null && rawSecond < 1000.0)
                parseRawNumeric(m.groupValues[3], hasKSuffix = secondHasK)
            } else null

            if (n1 != null) {
                val rawMin = minOf(n1, n2 ?: n1)
                val rawMax = maxOf(n1, n2 ?: n1)
                val period = m.groupValues[5].lowercase()
                val isMonthly = period.startsWith("mo") || period == "pm" || period == "p.m." || period == "stipend" ||
                    (!period.startsWith("yr") && !period.startsWith("year") && !period.startsWith("pa") &&
                        !period.startsWith("p.a") && !period.startsWith("annum") && rawMax in 5_000.0..250_000.0)
                val isShortLpaNumber = !isMonthly && m.groupValues[2].isEmpty() && rawMax in 1.0..150.0 &&
                    (period.startsWith("yr") || period.startsWith("pa") || period.startsWith("p.a") || period.startsWith("annum"))

                val (minLpa, maxLpa) = when {
                    isMonthly -> (rawMin * 12.0 / 100_000.0) to (rawMax * 12.0 / 100_000.0)
                    isShortLpaNumber -> rawMin to rawMax
                    else -> (rawMin / 100_000.0) to (rawMax / 100_000.0)
                }
                if (minLpa in 0.5..250.0 && maxLpa in 0.5..300.0) {
                    return buildFromLpa(minLpa, maxLpa, m.value.trim(), "INR", indian = true)
                }
            }
        }

        // 4. Generic k-notation with explicit period (e.g. "50k - 80k / month" or "90k - 120k / yr")
        MONTHLY_K_REGEX.find(text)?.let { m ->
            val v1 = m.groupValues[1].toDoubleOrNull()?.times(1000.0) ?: return@let
            val v2 = m.groupValues[3].toDoubleOrNull()?.times(1000.0) ?: v1
            val rawMin = minOf(v1, v2)
            val rawMax = maxOf(v1, v2)
            val period = m.groupValues[5].lowercase()
            val isMonthly = period.startsWith("mo") || period == "pm" || period == "p.m."
            return if (preferIndianCurrency) {
                val factor = if (isMonthly) 12.0 / 100_000.0 else 1.0 / 100_000.0
                val minLpa = rawMin * factor
                val maxLpa = rawMax * factor
                if (minLpa in 0.5..250.0 && maxLpa in 0.5..300.0) {
                    buildFromLpa(minLpa, maxLpa, m.value.trim(), "INR", indian = true)
                } else null
            } else {
                val factor = if (isMonthly) 12.0 / 1000.0 else 1.0 / 1000.0
                val minUsdK = rawMin * factor
                val maxUsdK = rawMax * factor
                if (minUsdK in 4.0..1000.0 && maxUsdK in 4.0..1200.0) {
                    buildFromUsdK(minUsdK, maxUsdK, m.value.trim(), "USD", indian = false)
                } else null
            }
        }

        return null
    }

    private fun parseRawNumeric(raw: String, hasKSuffix: Boolean): Double? {
        val num = raw.replace(",", "").toDoubleOrNull() ?: return null
        return if (hasKSuffix) num * 1000.0 else num
    }

    private fun buildFromLpa(
        minLpa: Double,
        maxLpa: Double,
        rawDisplay: String,
        currency: String,
        indian: Boolean,
    ): ParsedSalaryOffer {
        val midLpa = (minLpa + maxLpa) / 2.0
        val minUsdK = (minLpa * 100.0) / INR_PER_USD
        val maxUsdK = (maxLpa * 100.0) / INR_PER_USD
        val midUsdK = (midLpa * 100.0) / INR_PER_USD
        return ParsedSalaryOffer(
            minLpa = minLpa,
            maxLpa = maxLpa,
            midLpa = midLpa,
            minUsdK = minUsdK,
            maxUsdK = maxUsdK,
            midUsdK = midUsdK,
            rawDisplay = rawDisplay,
            sourceCurrency = currency,
            indianCurrency = indian,
        )
    }

    private fun buildFromUsdK(
        minUsdK: Double,
        maxUsdK: Double,
        rawDisplay: String,
        currency: String,
        indian: Boolean,
    ): ParsedSalaryOffer {
        val midUsdK = (minUsdK + maxUsdK) / 2.0
        val minLpa = (minUsdK * INR_PER_USD) / 100.0
        val maxLpa = (maxUsdK * INR_PER_USD) / 100.0
        val midLpa = (midUsdK * INR_PER_USD) / 100.0
        return ParsedSalaryOffer(
            minLpa = minLpa,
            maxLpa = maxLpa,
            midLpa = midLpa,
            minUsdK = minUsdK,
            maxUsdK = maxUsdK,
            midUsdK = midUsdK,
            rawDisplay = rawDisplay,
            sourceCurrency = currency,
            indianCurrency = indian,
        )
    }

    fun classifyExperienceTier(
        experience: String,
        jobTitle: String,
        description: String = "",
    ): SalaryExperienceTier {
        val primary = "$experience $jobTitle".lowercase()
        val yearMatch = Regex("""(\d{1,2})\s*(?:\+|[-–to]{1,4}\s*(\d{1,2}))?\s*(?:yrs|years|yr)\b""", RegexOption.IGNORE_CASE)
            .find("$experience ${jobTitle} ${description.take(400)}")

        if (yearMatch != null) {
            val minYrs = yearMatch.groupValues[1].toIntOrNull()
            val maxYrs = yearMatch.groupValues[2].toIntOrNull()
            val anchor = when {
                minYrs != null && maxYrs != null -> (minYrs + maxYrs) / 2.0
                minYrs != null -> minYrs.toDouble()
                else -> null
            }
            if (anchor != null) {
                return when {
                    anchor <= 1.0 -> SalaryExperienceTier.FRESHER
                    anchor <= 3.0 -> SalaryExperienceTier.JUNIOR
                    anchor < 5.0 -> SalaryExperienceTier.MID
                    else -> SalaryExperienceTier.SENIOR
                }
            }
        }

        return when {
            "fresher" in primary || "intern" in primary || "trainee" in primary || "entry" in primary || "graduate" in primary ->
                SalaryExperienceTier.FRESHER
            "junior" in primary || "associate" in primary || "jr." in primary || "jr " in primary ->
                SalaryExperienceTier.JUNIOR
            "senior" in primary || "sr." in primary || "sr " in primary || "lead" in primary ||
                "staff" in primary || "principal" in primary || "architect" in primary || "head" in primary || "manager" in primary ->
                SalaryExperienceTier.SENIOR
            "mid" in primary || "ii" in primary || "sde-2" in primary || "sde 2" in primary ->
                SalaryExperienceTier.MID
            else -> SalaryExperienceTier.UNSPECIFIED
        }
    }

    fun normalizeRoleCategory(jobTitle: String): String {
        val lower = jobTitle.lowercase()
        return when {
            "ui/ux" in lower || "ux" in lower || "ui " in lower || "product design" in lower || "graphic design" in lower || "figma" in lower ->
                "UI/UX Design"
            "android" in lower || "ios" in lower || "flutter" in lower || "react native" in lower || "mobile" in lower || "kotlin" in lower ->
                "Mobile Eng"
            "full stack" in lower || "fullstack" in lower || "full-stack" in lower ->
                "Full Stack"
            "frontend" in lower || "front-end" in lower || "front end" in lower || "react" in lower || "angular" in lower || "vue" in lower ->
                "Frontend Eng"
            "backend" in lower || "back-end" in lower || "back end" in lower || "node" in lower || "java " in lower || "spring" in lower || "django" in lower || "golang" in lower ->
                "Backend Eng"
            "data scientist" in lower || "data analyst" in lower || "machine learning" in lower || "ml " in lower || "ai " in lower || "genai" in lower || "analytics" in lower ->
                "Data & AI"
            "devops" in lower || "sre" in lower || "cloud" in lower || "platform" in lower || "kubernetes" in lower ->
                "DevOps / Cloud"
            "qa" in lower || "test" in lower || "sdet" in lower || "automation" in lower ->
                "QA / SDET"
            "product manager" in lower || "product owner" in lower || "apm" in lower ->
                "Product Mgmt"
            "marketing" in lower || "growth" in lower || "seo" in lower || "content" in lower ->
                "Growth / Mktg"
            "sales" in lower || "business development" in lower || "bde" in lower || "account" in lower ->
                "Sales / BD"
            "software" in lower || "sde" in lower || "developer" in lower || "engineer" in lower ->
                "Software Eng"
            else -> {
                val stripped = jobTitle
                    .replace(Regex("""\b(senior|sr\.?|junior|jr\.?|lead|staff|associate|intern|remote|hybrid|urgent|hiring)\b""", RegexOption.IGNORE_CASE), "")
                    .replace(Regex("""[|/\-–()].*$"""), "")
                    .replace(Regex("""\s+"""), " ")
                    .trim()
                if (stripped.length >= 3) stripped.take(18) else "Other Roles"
            }
        }
    }

    fun formatValue(lpaValue: Double, unit: SalaryDisplayUnit): String {
        val display = if (unit == SalaryDisplayUnit.INR_LPA) {
            lpaValue
        } else {
            (lpaValue * 100.0) / INR_PER_USD
        }
        return when (unit) {
            SalaryDisplayUnit.INR_LPA -> {
                val rounded = (display * 10.0).roundToInt() / 10.0
                if (rounded % 1.0 == 0.0) "₹${rounded.toInt()}L" else "₹${rounded}L"
            }
            SalaryDisplayUnit.USD_K -> "$${display.roundToInt()}K"
        }
    }

    fun formatAxisTick(valueInUnit: Double, unit: SalaryDisplayUnit): String {
        return when (unit) {
            SalaryDisplayUnit.INR_LPA -> {
                val r = (valueInUnit * 10.0).roundToInt() / 10.0
                if (r % 1.0 == 0.0) "₹${r.toInt()}L" else "₹${r}L"
            }
            SalaryDisplayUnit.USD_K -> "$${valueInUnit.roundToInt()}K"
        }
    }

    fun toDisplayNumber(lpaValue: Double, unit: SalaryDisplayUnit): Double =
        if (unit == SalaryDisplayUnit.INR_LPA) lpaValue else (lpaValue * 100.0) / INR_PER_USD
}
