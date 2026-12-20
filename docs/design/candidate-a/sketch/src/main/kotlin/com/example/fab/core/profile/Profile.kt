package com.example.fab.core.profile

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper

/**
 * The site profile as written in site-config/site-profiles.yaml (CORE 8). INTERNAL.
 *
 * Why Jackson YAML and not Quarkus config (ADR 0001): `params` is polymorphic (its type depends on
 * `use`) and must be deserialized strictly into that variant's data class. SmallRye @ConfigMapping
 * flattens it to string keys (`params.statuses[0]`), which loses typed, strict, per-variant parsing.
 * Jackson is already on the Quarkus classpath; only the YAML dataformat and the Kotlin module are added.
 *
 * Order matters (SQL order follows it): Jackson builds LinkedHashMap for maps and keeps list order.
 */
internal const val PROFILE_RESOURCE = "site-config/site-profiles.yaml"

internal data class ProfileDocument(
    val default: Layer = Layer(),
    /** Declared sites. `C: {}` declares a site that uses defaults only. `C:` with no value fails (null). */
    val sites: Map<String, Layer>,
)

internal data class Layer(
    /** module name to filter entries, in declared order */
    val orderFilters: Map<String, List<FilterUse>> = emptyMap(),
    /** policy point to entry */
    val policies: Map<String, PolicyUse> = emptyMap(),
)

/** `params` stays raw here; the compiler parses it into the variant's paramType, per layer. */
internal data class FilterUse(val use: String, val params: JsonNode? = null, val enabled: Boolean = true)

internal data class PolicyUse(val use: String, val params: JsonNode? = null)

/**
 * Strict mapper, used for the profile and for every `params` block:
 * - FAIL_ON_UNKNOWN_PROPERTIES (unknown field in profile or params)
 * - StreamReadFeature.STRICT_DUPLICATE_DETECTION (a site or module key written twice)
 * - KotlinFeature.StrictNullChecks, FAIL_ON_NULL_FOR_PRIMITIVES, FAIL_ON_NULL_CREATOR_PROPERTIES
 * - scalar coercion off (`days: "7"` is an error, not 7)
 * Not the Quarkus-managed ObjectMapper: Quarkus turns FAIL_ON_UNKNOWN_PROPERTIES off by default.
 */
internal val strictMapper: ObjectMapper = TODO("YAMLMapper.builder() ... .build()")

internal fun parseProfile(yaml: String): ProfileDocument = TODO("strictMapper.readValue(yaml)")

/** The one loader. Used by startup, ProfileMatrixTest and the site-literal scan: one list of sites. */
internal fun loadProfileDocument(): ProfileDocument = TODO("read PROFILE_RESOURCE from the classpath, parseProfile")
