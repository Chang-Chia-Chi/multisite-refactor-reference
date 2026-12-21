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

internal const val PROFILE_RESOURCE = "site-config/site-profiles.yaml"

internal data class ProfileDocument(
    val default: Layer = Layer(),
    val sites: LinkedHashMap<String, Layer>,
)

internal data class Layer(
    val orderFilters: LinkedHashMap<String, List<FilterUse>> = LinkedHashMap(),
    val policies: LinkedHashMap<String, PolicyUse> = LinkedHashMap(),
)

internal data class FilterUse(val use: String, val params: JsonNode? = null, val enabled: Boolean = true)

internal data class PolicyUse(val use: String, val params: JsonNode? = null)

// Not the Quarkus-managed ObjectMapper: Quarkus turns FAIL_ON_UNKNOWN_PROPERTIES off by default.
internal val strictMapper: ObjectMapper = YAMLMapper.builder()
    .addModule(KotlinModule.Builder().enable(KotlinFeature.StrictNullChecks).build())
    .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
    .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
    .enable(DeserializationFeature.FAIL_ON_NULL_CREATOR_PROPERTIES)
    .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
    .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
    .build()

internal val jsonMapper: ObjectMapper = ObjectMapper().registerModule(KotlinModule.Builder().build())

internal fun parseProfile(yaml: String): ProfileDocument = try {
    strictMapper.readValue(yaml)
} catch (e: JsonProcessingException) {
    throw ProfileException(listOf("$PROFILE_RESOURCE: ${e.originalMessage} (${e.location?.let { "line ${it.lineNr}" }})"))
}

internal fun loadProfileDocument(): ProfileDocument {
    val stream = Thread.currentThread().contextClassLoader.getResourceAsStream(PROFILE_RESOURCE)
        ?: ProfileDocument::class.java.classLoader.getResourceAsStream(PROFILE_RESOURCE)
        ?: error("$PROFILE_RESOURCE not found on the classpath")
    return parseProfile(stream.use { it.readBytes().decodeToString() })
}
