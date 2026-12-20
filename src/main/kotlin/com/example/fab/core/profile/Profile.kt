package com.example.fab.core.profile

import com.fasterxml.jackson.core.JsonProcessingException
import com.fasterxml.jackson.core.StreamReadFeature
import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.MapperFeature
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.dataformat.yaml.YAMLMapper
import com.fasterxml.jackson.module.kotlin.KotlinFeature
import com.fasterxml.jackson.module.kotlin.KotlinModule
import com.fasterxml.jackson.module.kotlin.readValue

/*
 * The site profile as written in site-config/site-profiles.yaml (CORE 8). INTERNAL to core.
 *
 * Jackson YAML, not Quarkus config (docs/adr/0001): `params` is polymorphic (its type depends on `use`)
 * and must be deserialized strictly into that variant's data class.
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
    /** policy point name to entry */
    val policies: Map<String, PolicyUse> = emptyMap(),
)

/** `params` stays raw here; the compiler parses it into the variant's paramType, per layer. */
internal data class FilterUse(val use: String, val params: JsonNode? = null, val enabled: Boolean = true)

internal data class PolicyUse(val use: String, val params: JsonNode? = null)

/**
 * Strict mapper for the profile and every `params` block: unknown field, a key written twice, a null
 * for a non-null value and scalar coercion (`days: "7"`) are all errors.
 * Not the Quarkus-managed ObjectMapper: Quarkus turns FAIL_ON_UNKNOWN_PROPERTIES off by default.
 */
internal val strictMapper: ObjectMapper = YAMLMapper.builder()
    .addModule(KotlinModule.Builder().enable(KotlinFeature.StrictNullChecks).build())
    .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
    .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
    .enable(DeserializationFeature.FAIL_ON_NULL_CREATOR_PROPERTIES)
    .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
    .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
    .build()

/** Canonical JSON for explain(): one line per params value. */
internal val jsonMapper: ObjectMapper = ObjectMapper().registerModule(KotlinModule.Builder().build())

/** Parse errors (unknown field, duplicate key, wrong shape) become a ProfileException like every other. */
internal fun parseProfile(yaml: String): ProfileDocument = try {
    strictMapper.readValue(yaml)
} catch (e: JsonProcessingException) {
    throw ProfileException(listOf("$PROFILE_RESOURCE: ${e.originalMessage} (${e.location?.let { "line ${it.lineNr}" }})"))
}

/** The one loader. Used by startup, ProfileMatrixIT and the site-literal scan: one list of sites. */
internal fun loadProfileDocument(): ProfileDocument {
    val stream = Thread.currentThread().contextClassLoader.getResourceAsStream(PROFILE_RESOURCE)
        ?: ProfileDocument::class.java.classLoader.getResourceAsStream(PROFILE_RESOURCE)
        ?: error("$PROFILE_RESOURCE not found on the classpath")
    return parseProfile(stream.use { it.readBytes().decodeToString() })
}
