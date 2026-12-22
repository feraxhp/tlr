package com.feraxhp.tlr.transit.sync

import kotlin.math.abs
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.serialization.Serializable

import com.feraxhp.tlr.transit.BogotaTransitCalendar
import com.feraxhp.tlr.transit.TransitAgency
import com.feraxhp.tlr.transit.TransitRoute
import com.feraxhp.tlr.transit.TransitRouteIndex
import com.feraxhp.tlr.transit.isCicloviaVariant
import com.feraxhp.tlr.transit.isFestivoVariant
import com.feraxhp.tlr.transit.normalizeVariantLongName
import com.feraxhp.tlr.transit.sharesPipeEndpoint


private const val DEFAULT_CARRY_MISSING_ROUTE_MAX_DAYS = 14

private val PATCH_HYPHEN_PAIR_REGEX = Regex("^([A-Z])(\\d+[A-Z]?)-([A-Z])(\\d+[A-Z]?)$")
private val PATCH_TWO_LETTER_REGEX  = Regex("^([A-Z])([A-Z])(\\d+[A-Z]?)$")
private val PATCH_ONE_LETTER_REGEX  = Regex("^([A-Z])(\\d+[A-Z]?)$")
private val GTFS_DATE_8_REGEX       = Regex("^\\d{8}$")

@Serializable
data class GtfsRouteHeader(
    val id: String,
    val shortName: String,
    val longName: String,
    val agencyId: Int,
)

/**
 * Compact persisted patch built directly from the first ~13 KB of `GTFS.zip` (`calendar_dates.txt`
 * and `routes.txt`), used when the prebuilt full index is unavailable or older than upstream GTFS.
 */
@Serializable
data class GtfsRouteIdPatch(
    val version: String,
    val gtfsLastModified: String = "",
    val routes: List<GtfsRouteHeader> = emptyList(),
    val holidays: List<String> = emptyList(),
)

/**
 * Result of applying a [GtfsRouteIdPatch] onto an existing [TransitRouteIndex].
 */
data class GtfsPatchApplyResult(
    val index: TransitRouteIndex,
    val addedRouteIdsCount: Int,
    val updatedHolidaysCount: Int,
)

private data class PatchParsedCode(
    val isPaired: Boolean,
    val letters: Set<Char>,
    val numericCore: String,
)

/**
 * Parses `routes.txt` and optional `calendar_dates.txt` extracted via partial ZIP streaming
 * into a cacheable [GtfsRouteIdPatch].
 */
fun parseGtfsRouteIdPatch(
    version: String,
    gtfsLastModified: String,
    routesTxt: String,
    calendarDatesTxt: String?,
): GtfsRouteIdPatch {
    val routes   = parseRoutesCsv(routesTxt)
    val holidays = calendarDatesTxt?.let(::parseHolidayDatesFromCalendarDatesCsv).orEmpty()
    return GtfsRouteIdPatch(
        version = version,
        gtfsLastModified = gtfsLastModified,
        routes = routes,
        holidays = holidays,
    )
}

/**
 * Dynamically aliases newly rotated GTFS `route_id`s from [patch] onto matching canonical
 * [TransitRoute] entries in this index, and refreshes official holiday dates when present.
 *
 * Existing `gtfsRouteIds`, geometries, stops, and schedules remain intact so live GTFS-RT buses
 * immediately resolve even when TransMilenio rotates numeric `route_id`s before a full index sync.
 */
fun TransitRouteIndex.applyRouteIdPatch(patch: GtfsRouteIdPatch): GtfsPatchApplyResult {
    if (routes.isEmpty() || patch.routes.isEmpty()) {
        return GtfsPatchApplyResult(
            index = this,
            addedRouteIdsCount = 0,
            updatedHolidaysCount = 0,
        )
    }

    val mutableRoutes = routes.toMutableList()
    val knownGtfsIds  = HashSet<String>(routeByGtfsId.keys)

    // Pre-index canonical routes by (agency, uppercase code) and (agency, numericCore).
    val indicesByAgencyCode = HashMap<Pair<TransitAgency, String>, MutableList<Int>>()
    val indicesByAgencyCore = HashMap<Pair<TransitAgency, String>, MutableList<Int>>()

    mutableRoutes.forEachIndexed { idx, route ->
        val canonicalCode = route.shortName.trim().uppercase()
        indicesByAgencyCode.getOrPut(route.agency to canonicalCode) { ArrayList(2) }.add(idx)
        route.aliasShortNames.forEach { alias ->
            val normAlias = alias.trim().uppercase()
            if (normAlias.isNotEmpty()) {
                indicesByAgencyCode.getOrPut(route.agency to normAlias) { ArrayList(2) }.add(idx)
            }
        }
        parsePatchCode(canonicalCode)?.let { parsed ->
            indicesByAgencyCore.getOrPut(route.agency to parsed.numericCore) { ArrayList(2) }.add(idx)
        }
    }

    var addedRouteIds = 0

    patch.routes.forEach { header ->
        val newId = header.id.trim()
        if (newId.isEmpty() || (newId in knownGtfsIds)) return@forEach

        val agency = TransitAgency.fromId(header.agencyId)
        val code   = header.shortName.trim().uppercase()
        if (code.isEmpty()) return@forEach

        val targetIdx = resolveTargetRouteIndex(
            header = header,
            agency = agency,
            code = code,
            routes = mutableRoutes,
            indicesByAgencyCode = indicesByAgencyCode,
            indicesByAgencyCore = indicesByAgencyCore,
        ) ?: return@forEach

        val existing = mutableRoutes[targetIdx]
        val nextIds  = LinkedHashSet<String>(existing.gtfsRouteIds.size + 1).apply {
            addAll(existing.gtfsRouteIds)
            add(newId)
        }
        val isCiclovia = isCicloviaVariant(header.longName)
        val isFestivo  = isFestivoVariant(header.longName)
        val nextCicloviaIds = if (isCiclovia) {
            LinkedHashSet<String>(existing.cicloviaGtfsIds.size + 1).apply {
                addAll(existing.cicloviaGtfsIds)
                add(newId)
            }
        } else {
            existing.cicloviaGtfsIds
        }
        val nextFestivoIds = if (isFestivo) {
            LinkedHashSet<String>(existing.festivoGtfsIds.size + 1).apply {
                addAll(existing.festivoGtfsIds)
                add(newId)
            }
        } else {
            existing.festivoGtfsIds
        }
        val nextAliases = if (code != existing.shortName.trim().uppercase()) {
            LinkedHashSet<String>(existing.aliasShortNames.size + 1).apply {
                addAll(existing.aliasShortNames)
                add(code)
            }
        } else {
            existing.aliasShortNames
        }

        mutableRoutes[targetIdx] = existing.copy(
            gtfsRouteIds = nextIds,
            aliasShortNames = nextAliases,
            cicloviaGtfsIds = nextCicloviaIds,
            festivoGtfsIds = nextFestivoIds,
        )
        knownGtfsIds.add(newId)
        addedRouteIds++
    }

    val parsedPatchHolidays = BogotaTransitCalendar.parseHolidayDates(patch.holidays)
    val mergedHolidays = when {
        parsedPatchHolidays.isEmpty() -> holidayDates
        parsedPatchHolidays.size >= 10 -> parsedPatchHolidays
        else -> holidayDates + parsedPatchHolidays
    }
    val addedHolidays = (mergedHolidays - holidayDates).size
    val nextVersion   = pickNewerGtfsVersion(version, patch.version)

    val updatedIndex = if ((addedRouteIds == 0) && (mergedHolidays == holidayDates) && (nextVersion == version)) {
        this
    } else {
        TransitRouteIndex(
            version = nextVersion,
            routes = mutableRoutes,
            holidayDates = mergedHolidays,
            serviceMode = serviceMode,
        )
    }

    return GtfsPatchApplyResult(
        index = updatedIndex,
        addedRouteIdsCount = addedRouteIds,
        updatedHolidaysCount = addedHolidays,
    )
}

/**
 * Preserves historical GTFS `route_id`s from [previousIndex] that disappeared in this snapshot
 * (for example when TransMilenio's static `GTFS.zip` oscillates between alternate schedule dumps
 * while the live GTFS-RT feed still broadcasts yesterday's numeric `route_id`s).
 *
 * First, every missing `gtfsRouteId` from [previousIndex] is aliased onto its matching canonical
 * route in `this` via [applyRouteIdPatch] while keeping `this.version` and `this.holidayDates`.
 * Next, when [carryMissingRoutes] is `true` and [previousIndex] is within [maxCarryAgeDays] of
 * `this.version`, any canonical route from [previousIndex] that still has none of its
 * `gtfsRouteIds` resolved in the patched index (and has non-empty stops) is carried forward so
 * temporarily vanished routes remain searchable and trackable.
 */
fun TransitRouteIndex.preserveHistoricalRouteIdsFrom(
    previousIndex: TransitRouteIndex,
    carryMissingRoutes: Boolean = true,
    maxCarryAgeDays: Int = DEFAULT_CARRY_MISSING_ROUTE_MAX_DAYS,
): TransitRouteIndex {
    if (routes.isEmpty() || previousIndex.routes.isEmpty()) return this

    val missingHeaders = ArrayList<GtfsRouteHeader>()
    val seenIds        = HashSet<String>(routeByGtfsId.keys)

    previousIndex.routes.forEach { prevRoute ->
        prevRoute.gtfsRouteIds.forEach { gtfsId ->
            if (!seenIds.add(gtfsId)) return@forEach

            val baseLongName = prevRoute.variantGeometriesByGtfsId[gtfsId]
                ?.longName
                ?.takeIf { it.isNotBlank() }
                ?: prevRoute.longName
            val variantLongName = when {
                (gtfsId in prevRoute.cicloviaGtfsIds) && !isCicloviaVariant(baseLongName) ->
                    "$baseLongName Ciclovia"
                (gtfsId in prevRoute.festivoGtfsIds) && !isFestivoVariant(baseLongName) ->
                    "$baseLongName Festivo"
                else -> baseLongName
            }

            missingHeaders.add(
                GtfsRouteHeader(
                    id = gtfsId,
                    shortName = prevRoute.shortName,
                    longName = variantLongName,
                    agencyId = prevRoute.agency.id,
                ),
            )
        }
    }

    val patched = if (missingHeaders.isEmpty()) {
        this
    } else {
        applyRouteIdPatch(
            GtfsRouteIdPatch(
                version = version,
                routes = missingHeaders,
            ),
        ).index
    }

    if (!carryMissingRoutes || !isWithinCarryAgeDays(version, previousIndex.version, maxCarryAgeDays)) {
        return patched
    }

    val knownRouteIds = HashSet<String>(patched.routeById.keys)
    val knownGtfsIds  = HashSet<String>(patched.routeByGtfsId.keys)
    val carriedRoutes = ArrayList<TransitRoute>()

    previousIndex.routes.forEach { prevRoute ->
        if (prevRoute.stops.isEmpty()) return@forEach
        if (prevRoute.id in knownRouteIds) return@forEach
        if (prevRoute.id in knownGtfsIds) return@forEach

        val unresolvedGtfsIds = prevRoute.gtfsRouteIds.filterTo(LinkedHashSet()) { it !in knownGtfsIds }
        if (unresolvedGtfsIds.isEmpty()) return@forEach

        val carried = if (unresolvedGtfsIds.size == prevRoute.gtfsRouteIds.size) {
            prevRoute
        } else {
            prevRoute.copy(
                gtfsRouteIds = unresolvedGtfsIds,
                cicloviaGtfsIds = prevRoute.cicloviaGtfsIds.filterTo(LinkedHashSet()) { it in unresolvedGtfsIds },
                festivoGtfsIds = prevRoute.festivoGtfsIds.filterTo(LinkedHashSet()) { it in unresolvedGtfsIds },
            )
        }
        carriedRoutes.add(carried)
        knownRouteIds.add(carried.id)
        knownGtfsIds.addAll(carried.gtfsRouteIds)
    }

    if (carriedRoutes.isEmpty()) return patched

    val combinedRoutes = ArrayList<TransitRoute>(patched.routes.size + carriedRoutes.size).apply {
        addAll(patched.routes)
        addAll(carriedRoutes)
        sortWith(TransitRouteIndex.ROUTE_COMPARATOR)
    }

    return TransitRouteIndex(
        version = patched.version,
        routes = combinedRoutes,
        holidayDates = patched.holidayDates,
        serviceMode = patched.serviceMode,
    )
}

private fun isWithinCarryAgeDays(
    currentVersion: String,
    previousVersion: String,
    maxDays: Int,
): Boolean {
    if (maxDays < 0) return false
    val currDate = parseGtfsVersionDate(currentVersion) ?: return true
    val prevDate = parseGtfsVersionDate(previousVersion) ?: return true
    return abs(prevDate.daysUntil(currDate)) <= maxDays
}

private fun parseGtfsVersionDate(version: String): LocalDate? {
    val num = extractComparableVersionNumber(version) ?: return null
    val year  = num / 10_000
    val month = (num / 100) % 100
    val day   = num % 100
    return runCatching { LocalDate(year, month, day) }.getOrNull()
}

private fun resolveTargetRouteIndex(
    header: GtfsRouteHeader,
    agency: TransitAgency,
    code: String,
    routes: List<TransitRoute>,
    indicesByAgencyCode: Map<Pair<TransitAgency, String>, List<Int>>,
    indicesByAgencyCore: Map<Pair<TransitAgency, String>, List<Int>>,
): Int? {
    val directCandidates = indicesByAgencyCode[agency to code].orEmpty().distinct()
    if (directCandidates.isNotEmpty()) {
        return pickBestCandidate(header, directCandidates, routes)
    }

    // Fallback for hyphenated/paired variants such as `M86-K86 Ciclovía` -> `MK86` or
    // `P85-M85` -> `PM85` within the same agency and numeric core.
    val parsedHeader = parsePatchCode(code) ?: return null
    val coreCandidates = indicesByAgencyCore[agency to parsedHeader.numericCore]
        .orEmpty()
        .distinct()
        .filter { idx ->
            val candidate     = routes[idx]
            val parsedCand    = parsePatchCode(candidate.shortName.trim().uppercase()) ?: return@filter false
            val parentIsPair  = parsedCand.isPaired && ("||" in candidate.longName)
            val lettersSubset = parsedHeader.letters.all { it in parsedCand.letters }
            parentIsPair && lettersSubset
        }
    if (coreCandidates.isEmpty()) return null
    return pickBestCandidate(header, coreCandidates, routes)
}

private fun pickBestCandidate(
    header: GtfsRouteHeader,
    candidateIndices: List<Int>,
    routes: List<TransitRoute>,
): Int? {
    if (candidateIndices.size == 1) {
        return candidateIndices.first()
    }

    val targetNormLong = normalizeVariantLongName(header.longName)
    val exactLongMatch = candidateIndices.firstOrNull { idx ->
        normalizeVariantLongName(routes[idx].longName) == targetNormLong
    }
    if (exactLongMatch != null) return exactLongMatch

    val endpointMatches = candidateIndices.filter { idx ->
        sharesPipeEndpoint(header.longName, routes[idx].longName)
    }
    if (endpointMatches.size == 1) {
        return endpointMatches.first()
    }

    // Prefer a canonical round-trip (`||`) parent if all endpoint matches include one.
    val pipeMatch = endpointMatches.firstOrNull { idx -> "||" in routes[idx].longName }
    if (pipeMatch != null) return pipeMatch

    return null
}

private fun parsePatchCode(code: String): PatchParsedCode? {
    PATCH_HYPHEN_PAIR_REGEX.matchEntire(code)?.let { match ->
        val num1 = match.groupValues[2]
        val num2 = match.groupValues[4]
        if (num1 == num2) {
            return PatchParsedCode(
                isPaired = true,
                letters = setOf(match.groupValues[1][0], match.groupValues[3][0]),
                numericCore = num1,
            )
        }
    }
    PATCH_TWO_LETTER_REGEX.matchEntire(code)?.let { match ->
        return PatchParsedCode(
            isPaired = true,
            letters = setOf(match.groupValues[1][0], match.groupValues[2][0]),
            numericCore = match.groupValues[3],
        )
    }
    PATCH_ONE_LETTER_REGEX.matchEntire(code)?.let { match ->
        return PatchParsedCode(
            isPaired = false,
            letters = setOf(match.groupValues[1][0]),
            numericCore = match.groupValues[2],
        )
    }
    return null
}

internal fun parseRoutesCsv(routesTxt: String): List<GtfsRouteHeader> {
    val lines = routesTxt.removePrefix("\uFEFF").lineSequence().filter { it.isNotBlank() }.toList()
    if (lines.size < 2) return emptyList()

    val headerCols   = parseCsvLine(lines.first()).map { it.trim().lowercase() }
    val idIdx        = headerCols.indexOf("route_id")
    val shortNameIdx = headerCols.indexOf("route_short_name")
    val longNameIdx  = headerCols.indexOf("route_long_name")
    val agencyIdx    = headerCols.indexOf("agency_id")

    if ((idIdx < 0) || (shortNameIdx < 0)) return emptyList()

    val result = ArrayList<GtfsRouteHeader>(lines.size - 1)
    for (i in 1 until lines.size) {
        val cols      = parseCsvLine(lines[i])
        val id        = cols.getOrNull(idIdx)?.trim().orEmpty()
        val shortName = cols.getOrNull(shortNameIdx)?.trim().orEmpty()
        if (id.isEmpty() || shortName.isEmpty()) continue

        val longName = cols.getOrNull(longNameIdx)?.trim().orEmpty()
        val agencyId = cols.getOrNull(agencyIdx)?.trim()?.toIntOrNull() ?: 3

        result.add(
            GtfsRouteHeader(
                id = id,
                shortName = shortName,
                longName = longName,
                agencyId = agencyId,
            ),
        )
    }
    return result
}

internal fun parseHolidayDatesFromCalendarDatesCsv(calendarDatesTxt: String): List<String> {
    val lines = calendarDatesTxt.removePrefix("\uFEFF").lineSequence().filter { it.isNotBlank() }.toList()
    if (lines.size < 2) return emptyList()

    val headerCols = parseCsvLine(lines.first()).map { it.trim().lowercase() }
    val dateIdx    = headerCols.indexOf("date")
    val excIdx     = headerCols.indexOf("exception_type")
    if ((dateIdx < 0) || (excIdx < 0)) return emptyList()

    val holidays = LinkedHashSet<String>()
    for (i in 1 until lines.size) {
        val cols = parseCsvLine(lines[i])
        val exc  = cols.getOrNull(excIdx)?.trim().orEmpty()
        val raw  = cols.getOrNull(dateIdx)?.trim().orEmpty()
        if ((exc == "1") && GTFS_DATE_8_REGEX.matches(raw)) {
            holidays.add("${raw.substring(0, 4)}-${raw.substring(4, 6)}-${raw.substring(6, 8)}")
        }
    }
    return holidays.sorted()
}

internal fun parseCsvLine(line: String): List<String> {
    val result  = ArrayList<String>(8)
    val current = StringBuilder()
    var inQuotes = false
    var i        = 0

    while (i < line.length) {
        val ch = line[i]
        when {
            ch == '"' -> {
                if (inQuotes && ((i + 1) < line.length) && (line[i + 1] == '"')) {
                    current.append('"')
                    i++
                } else {
                    inQuotes = !inQuotes
                }
            }
            (ch == ',') && !inQuotes -> {
                result.add(current.toString())
                current.setLength(0)
            }
            else -> current.append(ch)
        }
        i++
    }
    result.add(current.toString())
    return result
}

/**
 * Compares GTFS version strings formatted as `YYYYMMDD` (or arbitrary strings with embedded
 * 8-digit dates) and returns the newer one.
 */
internal fun pickNewerGtfsVersion(a: String, b: String): String {
    val numA = extractComparableVersionNumber(a)
    val numB = extractComparableVersionNumber(b)
    return when {
        (numA != null) && (numB != null) -> if (numB > numA) b else a
        b.isNotBlank() && a.isBlank()    -> b
        else                             -> a
    }
}

internal fun isGtfsVersionNewer(candidate: String, current: String): Boolean {
    val candNum = extractComparableVersionNumber(candidate)
    val currNum = extractComparableVersionNumber(current)
    return when {
        (candNum != null) && (currNum != null) -> candNum > currNum
        candNum != null                        -> true
        else                                   -> false
    }
}

internal fun extractComparableVersionNumber(version: String): Int? {
    val digits = version.filter { it.isDigit() }
    return if (digits.length >= 8) digits.substring(0, 8).toIntOrNull() else null
}
