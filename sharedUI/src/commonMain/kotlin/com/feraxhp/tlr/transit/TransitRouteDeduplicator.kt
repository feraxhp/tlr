package com.feraxhp.tlr.transit


private const val HALF_LOOP_SUBSET_THRESHOLD        = 0.70
private const val SHORT_TURN_SUBSET_THRESHOLD       = 0.85
private const val CROSS_CODE_SUBSET_THRESHOLD       = 0.90
private const val SPECIAL_SCHEDULE_OVERLAP_THRESHOLD = 0.70

private val HYPHEN_PAIR_CODE_REGEX = Regex("^([A-Z])(\\d+[A-Z]?)-([A-Z])(\\d+[A-Z]?)$")
private val TWO_LETTER_CODE_REGEX  = Regex("^([A-Z])([A-Z])(\\d+[A-Z]?)$")
private val ONE_LETTER_CODE_REGEX  = Regex("^([A-Z])(\\d+[A-Z]?)$")
private val LEADING_ROUTE_CODE_RE  = Regex("^[a-z]{1,2}\\d+[a-z]?\\s+")
private val ALNUM_TOKEN_REGEX      = Regex("[A-Z0-9]+")

private enum class RouteCodeKind {
    PAIRED_TWO_LETTER,
    HYPHEN_PAIR,
    SINGLE_LETTER,
    OTHER,
}

private data class ParsedRouteCode(
    val kind: RouteCodeKind,
    val letters: Set<Char>,
    val numericCore: String,
)

private data class VariantKey(
    val agencyId: Int,
    val shortName: String,
    val longName: String,
)

/**
 * Deduplicates official TransMilenio GTFS routes across three global, agency-scoped passes:
 *
 * 1. Exact schedule-variant merging for weekday/weekend, Sunday `"Ciclovía"`, and `"Festivo"`
 *    duplicates sharing the same `(agency, shortName, normalizedLongName)`.
 * 2. Same-code half-loop, short-turn, and renamed special-schedule absorption into the active
 *    round-trip (`||`) parent route.
 * 3. Cross-code paired-family canonicalization (e.g. `MK86`/`M86`/`K86`/`M86-K86`,
 *    `ML82`/`M82`/`M82-L82`, `KA306`/`A306`/`K306`) whenever a paired round-trip (`||`) route
 *    strictly covers its split single-letter or hyphenated variants within the same agency.
 *
 * Every absorbed GTFS `route_id` is preserved in [TransitRoute.gtfsRouteIds], every absorbed or
 * paired directional short code is exposed via [TransitRoute.aliasShortNames], and every distinct
 * variant geometry (such as Ciclovía detours) is retained in [TransitRoute.variantGeometriesByGtfsId].
 */
internal fun mergeScheduleVariants(dtos: List<CompactGtfsRouteDto>): List<TransitRoute> {
    if (dtos.isEmpty()) return emptyList()

    val grouped = LinkedHashMap<VariantKey, MutableList<CompactGtfsRouteDto>>(dtos.size)
    dtos.forEach { dto ->
        val key = VariantKey(
            agencyId = dto.agencyId,
            shortName = dto.shortName.trim().uppercase(),
            longName = normalizeVariantLongName(dto.longName),
        )
        grouped.getOrPut(key) { ArrayList(2) }.add(dto)
    }

    val exactMerged = grouped.values.map(::buildExactMergedRoute)
    val sameCodeDeduped = absorbSubsumedLoopVariants(exactMerged)
    val familyDeduped   = mergePairedCodeFamilies(sameCodeDeduped)

    return familyDeduped
        .map(::withDerivedAliasShortNames)
        .sortedWith(TransitRouteIndex.ROUTE_COMPARATOR)
}

/**
 * Deduplicates legacy one-way half-loop routes (e.g. `16-7 Portal Eldorado`, `16-7 La Estancia`),
 * short-turn `||` pull-in variants, and renamed `"Ciclovía"`/`"Festivo"` variants into their full
 * round-trip (`||`) parent route within the same `(agency, shortName)` pair.
 */
internal fun absorbSubsumedLoopVariants(routes: List<TransitRoute>): List<TransitRoute> {
    if (routes.size < 2) return routes

    val byAgencyAndCode = LinkedHashMap<Pair<TransitAgency, String>, MutableList<TransitRoute>>(routes.size)
    routes.forEach { route ->
        val key = route.agency to route.shortName.trim().uppercase()
        byAgencyAndCode.getOrPut(key) { ArrayList(2) }.add(route)
    }

    val result = ArrayList<TransitRoute>(routes.size)

    byAgencyAndCode.values.forEach { group ->
        if (group.size == 1) {
            result.add(group.first())
            return@forEach
        }

        val pipeRoutes = group
            .filter { "||" in it.longName }
            .sortedWith(
                compareBy<TransitRoute>(
                    { isSpecialScheduleVariant(it.longName) },
                    { -it.stops.size },
                    { it.id },
                ),
            )
        val nonPipeRoutes = group.filter { "||" !in it.longName }

        if (pipeRoutes.isEmpty()) {
            result.addAll(group)
            return@forEach
        }

        // 1. Absorb short-turn `||` and renamed Ciclovía/Festivo `||` variants into regular `||` parents.
        val survivingPipes = ArrayList<TransitRoute>(pipeRoutes.size)
        pipeRoutes.forEach { candidate ->
            val candidateIsSpecial = isCicloviaOrFestivoVariant(candidate.longName)
            val parentIdx = survivingPipes.indexOfFirst { parent ->
                val parentIsSpecial = isCicloviaOrFestivoVariant(parent.longName)
                if (candidateIsSpecial && !parentIsSpecial) {
                    val childInParent = stopOverlapRatio(candidate, parent)
                    val parentInChild = stopOverlapRatio(parent, candidate)
                    (minOf(childInParent, parentInChild) >= SPECIAL_SCHEDULE_OVERLAP_THRESHOLD) ||
                        ((childInParent >= SHORT_TURN_SUBSET_THRESHOLD) && sharesPipeEndpoint(candidate.longName, parent.longName))
                } else {
                    (parent.stops.size >= candidate.stops.size) &&
                        (stopOverlapRatio(candidate, parent) >= SHORT_TURN_SUBSET_THRESHOLD) &&
                        sharesPipeEndpoint(candidate.longName, parent.longName)
                }
            }
            if (parentIdx >= 0) {
                survivingPipes[parentIdx] = mergeChildIntoParent(survivingPipes[parentIdx], candidate)
            } else {
                survivingPipes.add(candidate)
            }
        }

        // 2. Absorb non-`||` half-loop routes whose stops are covered by a strictly longer `||` route.
        val survivingNonPipes = ArrayList<TransitRoute>(nonPipeRoutes.size)
        nonPipeRoutes.forEach { child ->
            var bestIdx     = -1
            var bestOverlap = 0.0
            survivingPipes.forEachIndexed { idx, parent ->
                if (parent.stops.size <= child.stops.size) return@forEachIndexed
                val overlap = stopOverlapRatio(child, parent)
                if ((overlap >= HALF_LOOP_SUBSET_THRESHOLD) && (overlap > bestOverlap)) {
                    bestOverlap = overlap
                    bestIdx     = idx
                }
            }
            if (bestIdx >= 0) {
                survivingPipes[bestIdx] = mergeChildIntoParent(survivingPipes[bestIdx], child)
            } else {
                survivingNonPipes.add(child)
            }
        }

        result.addAll(survivingPipes)
        result.addAll(survivingNonPipes)
    }

    return result
}

/**
 * Merges split-code route families sharing the same `(agency, numericCore)` into their canonical
 * paired round-trip (`||`) route while keeping distinct directional services (e.g. TransMilenio
 * `B12`/`G12`, or SITP routes whose full directional legs extend beyond a short-turn `||` variant)
 * strictly separate.
 */
internal fun mergePairedCodeFamilies(routes: List<TransitRoute>): List<TransitRoute> {
    if (routes.size < 2) return routes

    val passthrough = ArrayList<TransitRoute>()
    val byAgencyCore = LinkedHashMap<Pair<TransitAgency, String>, MutableList<Pair<ParsedRouteCode, TransitRoute>>>()

    routes.forEach { route ->
        val parsed = parseRouteCode(route.shortName)
        if (parsed.kind == RouteCodeKind.OTHER) {
            passthrough.add(route)
        } else {
            byAgencyCore.getOrPut(route.agency to parsed.numericCore) { ArrayList(2) }
                .add(parsed to route)
        }
    }

    val result = ArrayList<TransitRoute>(routes.size)
    result.addAll(passthrough)

    byAgencyCore.values.forEach { entries ->
        val distinctCodes = entries.mapTo(HashSet(entries.size)) { it.second.shortName.trim().uppercase() }
        if (distinctCodes.size < 2) {
            entries.forEach { result.add(it.second) }
            return@forEach
        }

        val pairedParents = entries
            .filter { (code, route) ->
                ((code.kind == RouteCodeKind.PAIRED_TWO_LETTER) || (code.kind == RouteCodeKind.HYPHEN_PAIR)) &&
                    ("||" in route.longName)
            }
            .sortedWith(
                compareBy<Pair<ParsedRouteCode, TransitRoute>>(
                    { isSpecialScheduleVariant(it.second.longName) },
                    { if (it.first.kind == RouteCodeKind.PAIRED_TWO_LETTER) 0 else 1 },
                    { -it.second.stopKeySet.size },
                    { -it.second.stops.size },
                    { it.second.id },
                ),
            )

        if (pairedParents.isEmpty()) {
            entries.forEach { result.add(it.second) }
            return@forEach
        }

        val parentIds = pairedParents.mapTo(HashSet(pairedParents.size)) { it.second.id }
        val siblings  = entries.filter { it.second.id !in parentIds }

        // 1. Deduplicate paired parents (e.g. `M82-L82 Ciclovía` -> `ML82`, `M86-K86 Ciclovía` -> `MK86`).
        val survivingParents = ArrayList<Pair<ParsedRouteCode, TransitRoute>>(pairedParents.size)
        pairedParents.forEach { (childCode, childRoute) ->
            val childIsSpecial = isCicloviaOrFestivoVariant(childRoute.longName)
            val parentIdx = survivingParents.indexOfFirst { (parentCode, parentRoute) ->
                if (!childCode.letters.all { it in parentCode.letters }) return@indexOfFirst false
                val parentIsSpecial = isCicloviaOrFestivoVariant(parentRoute.longName)
                val overlap         = stopOverlapRatio(childRoute, parentRoute)
                if (childIsSpecial && !parentIsSpecial) {
                    (overlap >= SPECIAL_SCHEDULE_OVERLAP_THRESHOLD) &&
                        sharesPipeEndpoint(childRoute.longName, parentRoute.longName)
                } else {
                    (parentRoute.stopKeySet.size >= childRoute.stopKeySet.size) &&
                        (overlap >= CROSS_CODE_SUBSET_THRESHOLD) &&
                        sharesPipeEndpoint(childRoute.longName, parentRoute.longName)
                }
            }
            if (parentIdx >= 0) {
                val (parentCode, parentRoute) = survivingParents[parentIdx]
                survivingParents[parentIdx] = parentCode to mergeChildIntoParent(parentRoute, childRoute)
            } else {
                survivingParents.add(childCode to childRoute)
            }
        }

        // 2. Absorb single-letter siblings covered by a regular paired `||` parent.
        val survivingSiblings = ArrayList<TransitRoute>(siblings.size)
        siblings.forEach { (childCode, childRoute) ->
            val childIsSpecial = isCicloviaOrFestivoVariant(childRoute.longName)
            var bestIdx        = -1
            var bestOverlap    = 0.0

            survivingParents.forEachIndexed { idx, (parentCode, parentRoute) ->
                if (!childCode.letters.all { it in parentCode.letters }) return@forEachIndexed
                if (isSpecialScheduleVariant(parentRoute.longName)) return@forEachIndexed

                val overlap = stopOverlapRatio(childRoute, parentRoute)
                val matches = if (childIsSpecial) {
                    (overlap >= SPECIAL_SCHEDULE_OVERLAP_THRESHOLD) &&
                        sharesPipeEndpoint(childRoute.longName, parentRoute.longName)
                } else {
                    (parentRoute.stopKeySet.size >= childRoute.stopKeySet.size) &&
                        (overlap >= CROSS_CODE_SUBSET_THRESHOLD) &&
                        sharesPipeEndpoint(childRoute.longName, parentRoute.longName)
                }
                if (matches && (overlap > bestOverlap)) {
                    bestOverlap = overlap
                    bestIdx     = idx
                }
            }

            if (bestIdx >= 0) {
                val (parentCode, parentRoute) = survivingParents[bestIdx]
                survivingParents[bestIdx] = parentCode to mergeChildIntoParent(parentRoute, childRoute)
            } else {
                survivingSiblings.add(childRoute)
            }
        }

        survivingParents.forEach { result.add(it.second) }
        result.addAll(survivingSiblings)
    }

    return result
}

internal fun isCicloviaVariant(longName: String): Boolean {
    return foldVariantText(longName).endsWith("ciclovia")
}

internal fun isFestivoVariant(longName: String): Boolean {
    return foldVariantText(longName).endsWith("festivo")
}

internal fun normalizeVariantLongName(longName: String): String {
    var folded = foldVariantText(longName)
    if (folded.endsWith("ciclovia")) {
        folded = folded.removeSuffix("ciclovia").trim()
    } else if (folded.endsWith("festivo")) {
        folded = folded.removeSuffix("festivo").trim()
    }
    return folded
}

internal fun extractRouteAliasShortNames(
    shortName: String,
    longName: String,
    absorbedShortNames: Set<String> = emptySet(),
): Set<String> {
    val canonical = shortName.trim().uppercase()
    val aliases   = LinkedHashSet<String>()

    absorbedShortNames.forEach { raw ->
        val normalized = raw.trim().uppercase()
        if (normalized.isNotEmpty() && (normalized != canonical)) {
            aliases.add(normalized)
        }
    }

    val parsed = parseRouteCode(canonical)
    if ((parsed.kind == RouteCodeKind.PAIRED_TWO_LETTER) || (parsed.kind == RouteCodeKind.HYPHEN_PAIR)) {
        val longTokens = if ("||" in longName) {
            ALNUM_TOKEN_REGEX.findAll(longName.uppercase()).mapTo(HashSet()) { it.value }
        } else {
            emptySet()
        }

        parsed.letters.forEach { letter ->
            val halfCode = "$letter${parsed.numericCore}"
            val shouldAdd = (parsed.kind == RouteCodeKind.HYPHEN_PAIR) || (halfCode in longTokens)
            if (shouldAdd && (halfCode != canonical)) {
                aliases.add(halfCode)
            }
        }
    }

    return aliases
}

private fun buildExactMergedRoute(variants: List<CompactGtfsRouteDto>): TransitRoute {
    val regularVariants = variants.filterNot { isCicloviaOrFestivoVariant(it.longName) }
    val primaryPool     = regularVariants.ifEmpty { variants }
    val primary         = primaryPool.maxWith(compareBy<CompactGtfsRouteDto>({ it.stops.size }, { it.id }))
    val gtfsIds         = variants.mapTo(LinkedHashSet(variants.size)) { it.id }

    val parsedStops = primary.stops.mapNotNull(::parseStopToken)
    val stopKeySet  = HashSet<String>(parsedStops.size * 2)
    val wagonByStop = HashMap<String, String>()

    parsedStops.forEach { stop ->
        stopKeySet.add(stop.stopKey)
        if (stop.wagonHint != null) {
            wagonByStop[stop.stopKey] = stop.wagonHint
        }
    }

    val variantGeometries = LinkedHashMap<String, RouteVariantGeometry>()
    val cicloviaIds       = LinkedHashSet<String>()
    val festivoIds        = LinkedHashSet<String>()
    var mergedSchedule    = RouteSchedule.Empty
    var cicloviaSched     = RouteSchedule.Empty

    // Preserve schedules, variant classifications, secondary wagon hints, and distinct
    // polylines/stop lists (e.g. Ciclovía detours and Festivo variants).
    variants.forEach { variant ->
        val variantSched = parseRouteSchedule(variant.schedule, variant.splitSchedule)
        val variantKind  = classifyVariantKind(variant.longName)
        mergedSchedule   = mergedSchedule.merge(variantSched)

        if (variantKind == RouteVariantKind.CICLOVIA) {
            cicloviaIds.add(variant.id)
            cicloviaSched = cicloviaSched.merge(variantSched)
        } else if (variantKind == RouteVariantKind.FESTIVO) {
            festivoIds.add(variant.id)
        }

        val variantStops = if (variant === primary) parsedStops else variant.stops.mapNotNull(::parseStopToken)
        if (variant !== primary) {
            variantStops.forEach { parsed ->
                if ((parsed.wagonHint != null) && (parsed.stopKey in stopKeySet) && (parsed.stopKey !in wagonByStop)) {
                    wagonByStop[parsed.stopKey] = parsed.wagonHint
                }
            }
        }

        val shouldKeepVariantGeometry = (variantKind != RouteVariantKind.REGULAR) ||
            ((variant !== primary) && variant.polyline.isNotEmpty() && (variant.polyline != primary.polyline))
        if (shouldKeepVariantGeometry && variantStops.isNotEmpty()) {
            variantGeometries[variant.id] = RouteVariantGeometry(
                stops = variantStops,
                encodedPolyline = variant.polyline.ifEmpty { primary.polyline },
                kind = variantKind,
                schedule = variantSched,
                longName = variant.longName.trim(),
            )
        }
    }

    return TransitRoute(
        id = primary.id,
        gtfsRouteIds = gtfsIds,
        shortName = primary.shortName.trim(),
        longName = primary.longName.trim(),
        agency = TransitAgency.fromId(primary.agencyId),
        colorHex = primary.colorHex.ifBlank { "#1976D2" },
        stops = parsedStops,
        encodedPolyline = primary.polyline,
        stopKeySet = stopKeySet,
        wagonByStopKey = wagonByStop,
        variantGeometriesByGtfsId = variantGeometries,
        schedule = mergedSchedule,
        cicloviaSchedule = cicloviaSched.takeUnless { it.isEmpty },
        cicloviaGtfsIds = cicloviaIds,
        festivoGtfsIds = festivoIds,
    )
}

private fun withDerivedAliasShortNames(route: TransitRoute): TransitRoute {
    val aliases = extractRouteAliasShortNames(
        shortName = route.shortName,
        longName = route.longName,
        absorbedShortNames = route.aliasShortNames,
    )
    return if (aliases == route.aliasShortNames) route else route.copy(aliasShortNames = aliases)
}

private fun mergeChildIntoParent(
    parent: TransitRoute,
    child: TransitRoute,
): TransitRoute {
    val mergedIds = LinkedHashSet<String>(parent.gtfsRouteIds.size + child.gtfsRouteIds.size).apply {
        addAll(parent.gtfsRouteIds)
        addAll(child.gtfsRouteIds)
    }

    val parentCode    = parent.shortName.trim().uppercase()
    val childCode     = child.shortName.trim().uppercase()
    val mergedAliases = LinkedHashSet<String>(parent.aliasShortNames.size + child.aliasShortNames.size + 1).apply {
        addAll(parent.aliasShortNames)
        addAll(child.aliasShortNames)
        if (childCode.isNotEmpty() && (childCode != parentCode)) {
            add(childCode)
        }
    }

    val mergedWagons = if (child.wagonByStopKey.isEmpty()) {
        parent.wagonByStopKey
    } else {
        HashMap(parent.wagonByStopKey).apply {
            child.wagonByStopKey.forEach { (stopKey, hint) ->
                if ((stopKey in parent.stopKeySet) && (stopKey !in this)) {
                    put(stopKey, hint)
                }
            }
        }
    }

    val childKind = classifyVariantKind(child.longName)
    val mergedCicloviaIds = LinkedHashSet<String>(parent.cicloviaGtfsIds.size + child.cicloviaGtfsIds.size + 1).apply {
        addAll(parent.cicloviaGtfsIds)
        addAll(child.cicloviaGtfsIds)
        if (childKind == RouteVariantKind.CICLOVIA) add(child.id)
    }
    val mergedFestivoIds = LinkedHashSet<String>(parent.festivoGtfsIds.size + child.festivoGtfsIds.size + 1).apply {
        addAll(parent.festivoGtfsIds)
        addAll(child.festivoGtfsIds)
        if (childKind == RouteVariantKind.FESTIVO) add(child.id)
    }

    val mergedSchedule = parent.schedule.merge(child.schedule)
    var mergedCicloviaSched = parent.cicloviaSchedule ?: RouteSchedule.Empty
    if (child.cicloviaSchedule != null) {
        mergedCicloviaSched = mergedCicloviaSched.merge(child.cicloviaSchedule)
    }
    if (childKind == RouteVariantKind.CICLOVIA) {
        mergedCicloviaSched = mergedCicloviaSched.merge(child.schedule)
    }

    val mergedGeometries = LinkedHashMap<String, RouteVariantGeometry>(
        parent.variantGeometriesByGtfsId.size + child.variantGeometriesByGtfsId.size + 1,
    ).apply {
        putAll(parent.variantGeometriesByGtfsId)
        val shouldKeepChild = (childKind != RouteVariantKind.REGULAR) ||
            (child.encodedPolyline.isNotEmpty() && (child.encodedPolyline != parent.encodedPolyline))
        if (shouldKeepChild && child.stops.isNotEmpty()) {
            put(
                child.id,
                RouteVariantGeometry(
                    stops = child.stops,
                    encodedPolyline = child.encodedPolyline.ifEmpty { parent.encodedPolyline },
                    kind = childKind,
                    schedule = child.schedule,
                    longName = child.longName,
                ),
            )
        }
        child.variantGeometriesByGtfsId.forEach { (gtfsId, geom) ->
            val keep = (geom.kind != RouteVariantKind.REGULAR) ||
                (geom.encodedPolyline.isNotEmpty() && (geom.encodedPolyline != parent.encodedPolyline))
            if (keep && geom.stops.isNotEmpty()) {
                put(gtfsId, geom)
            }
        }
    }

    return parent.copy(
        gtfsRouteIds = mergedIds,
        aliasShortNames = mergedAliases,
        wagonByStopKey = mergedWagons,
        variantGeometriesByGtfsId = mergedGeometries,
        schedule = mergedSchedule,
        cicloviaSchedule = mergedCicloviaSched.takeUnless { it.isEmpty },
        cicloviaGtfsIds = mergedCicloviaIds,
        festivoGtfsIds = mergedFestivoIds,
    )
}

private fun classifyVariantKind(longName: String): RouteVariantKind = when {
    isCicloviaVariant(longName) -> RouteVariantKind.CICLOVIA
    isFestivoVariant(longName)  -> RouteVariantKind.FESTIVO
    else                        -> RouteVariantKind.REGULAR
}

private fun parseRouteSchedule(
    rawEnvelope: Map<String, List<Int>>,
    rawSplit: Map<String, List<Int>> = emptyMap(),
): RouteSchedule {
    if (rawEnvelope.isEmpty() && rawSplit.isEmpty()) return RouteSchedule.Empty

    fun parseBucket(key: String): List<TimeWindowMinutes> {
        val encoded = rawSplit[key]?.takeIf { it.size >= 2 } ?: rawEnvelope[key] ?: return emptyList()
        if (encoded.size < 2) return emptyList()
        val parsed = ArrayList<TimeWindowMinutes>(encoded.size / 2)
        var idx    = 0
        while ((idx + 1) < encoded.size) {
            val start = encoded[idx]
            val end   = encoded[idx + 1]
            if (end >= start) {
                parsed.add(TimeWindowMinutes(startMinute = start, endMinute = end))
            }
            idx += 2
        }
        return RouteSchedule.normalizeWindows(parsed)
    }

    return RouteSchedule(
        weekdayWindows = parseBucket(ServiceDayType.WEEKDAY.gtfsKey),
        saturdayWindows = parseBucket(ServiceDayType.SATURDAY.gtfsKey),
        sundayHolidayWindows = parseBucket(ServiceDayType.SUNDAY_HOLIDAY.gtfsKey),
    )
}

private fun parseRouteCode(rawShortName: String): ParsedRouteCode {
    val code = rawShortName.trim().uppercase()

    HYPHEN_PAIR_CODE_REGEX.matchEntire(code)?.let { match ->
        val firstNum  = match.groupValues[2]
        val secondNum = match.groupValues[4]
        if (firstNum == secondNum) {
            return ParsedRouteCode(
                kind = RouteCodeKind.HYPHEN_PAIR,
                letters = setOf(match.groupValues[1][0], match.groupValues[3][0]),
                numericCore = firstNum,
            )
        }
    }

    TWO_LETTER_CODE_REGEX.matchEntire(code)?.let { match ->
        return ParsedRouteCode(
            kind = RouteCodeKind.PAIRED_TWO_LETTER,
            letters = setOf(match.groupValues[1][0], match.groupValues[2][0]),
            numericCore = match.groupValues[3],
        )
    }

    ONE_LETTER_CODE_REGEX.matchEntire(code)?.let { match ->
        return ParsedRouteCode(
            kind = RouteCodeKind.SINGLE_LETTER,
            letters = setOf(match.groupValues[1][0]),
            numericCore = match.groupValues[2],
        )
    }

    return ParsedRouteCode(
        kind = RouteCodeKind.OTHER,
        letters = emptySet(),
        numericCore = code,
    )
}

private fun stopOverlapRatio(
    child: TransitRoute,
    parent: TransitRoute,
): Double {
    if (child.stopKeySet.isEmpty()) return 0.0
    var shared = 0
    child.stopKeySet.forEach { stopKey ->
        if (stopKey in parent.stopKeySet) shared++
    }
    return shared.toDouble() / child.stopKeySet.size.toDouble()
}

internal fun sharesPipeEndpoint(
    longNameA: String,
    longNameB: String,
): Boolean {
    val partsA = longNameA.split("||").map(::normalizeEndpointToken).filter { it.isNotEmpty() }
    val partsB = longNameB.split("||").map(::normalizeEndpointToken).filter { it.isNotEmpty() }
    if (partsA.isEmpty() || partsB.isEmpty()) return false
    return partsA.any { a ->
        partsB.any { b -> (a == b) || a.contains(b) || b.contains(a) }
    }
}

private fun normalizeEndpointToken(raw: String): String {
    return foldVariantText(raw)
        .replace(LEADING_ROUTE_CODE_RE, "")
        .removePrefix("estacion ")
        .removePrefix("est ")
        .removePrefix("portal ")
        .removeSuffix(" extension")
        .removeSuffix(" festivo")
        .removeSuffix(" ciclovia")
        .removeSuffix(" am")
        .removeSuffix(" pm")
        .replace("el dorado", "eldorado")
        .trim()
}

private fun isCicloviaOrFestivoVariant(longName: String): Boolean {
    return isCicloviaVariant(longName) || isFestivoVariant(longName)
}

private fun isSpecialScheduleVariant(longName: String): Boolean {
    val folded = foldVariantText(longName)
    return folded.contains("ciclovia") ||
        folded.contains("festivo") ||
        folded.contains("extension")
}

/**
 * Folds case, strips Unicode combining diacritical marks (NFD vs NFC safety, e.g.
 * `"Estacio\u0301n"` == `"Estación"`), normalizes Spanish accents, treats dots as separators
 * (`"Est.Las"` == `"Est. Las"`), and collapses whitespace.
 */
private fun foldVariantText(input: String): String {
    if (input.isEmpty()) return ""
    val sb        = StringBuilder(input.length)
    var prevSpace = true
    for (ch in input) {
        if (ch in '\u0300'..'\u036F') continue
        val folded = when (ch.lowercaseChar()) {
            'á', 'à', 'ä', 'â' -> 'a'
            'é', 'è', 'ë', 'ê' -> 'e'
            'í', 'ì', 'ï', 'î' -> 'i'
            'ó', 'ò', 'ö', 'ô' -> 'o'
            'ú', 'ù', 'ü', 'û' -> 'u'
            'ñ'                -> 'n'
            '.'                -> ' '
            else               -> ch.lowercaseChar()
        }
        if (folded.isWhitespace()) {
            if (!prevSpace) {
                sb.append(' ')
                prevSpace = true
            }
        } else {
            sb.append(folded)
            prevSpace = false
        }
    }
    val len = sb.length
    if ((len > 0) && (sb[len - 1] == ' ')) {
        sb.setLength(len - 1)
    }
    return sb.toString()
}

private fun parseStopToken(token: String): TransitRouteStop? {
    val sep = token.indexOf('|')
    return if (sep < 0) {
        val key = token.trim()
        if (key.isEmpty()) null else TransitRouteStop(stopKey = key, wagonHint = null)
    } else {
        val key  = token.substring(0, sep).trim()
        val hint = cleanWagonHint(token.substring(sep + 1))
        if (key.isEmpty()) null else TransitRouteStop(stopKey = key, wagonHint = hint)
    }
}

private fun cleanWagonHint(raw: String): String? {
    val cleaned = raw
        .trim()
        .removeSuffix("-nw")
        .removeSuffix("-ne")
        .removeSuffix("-sw")
        .removeSuffix("-se")
        .replace(Regex("\\s*-\\s*"), " - ")
        .trim()
    return cleaned.ifEmpty { null }
}
