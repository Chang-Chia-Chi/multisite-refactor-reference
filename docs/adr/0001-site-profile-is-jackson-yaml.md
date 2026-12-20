# 0001 Site profile is a Jackson YAML resource, not SmallRye config

## Context

The spec says "use the existing config mechanism if it fits". A site profile's `params` is
polymorphic: its type depends on `use`, and it must be parsed strictly (unknown field, wrong type,
missing value all fail) into that variant's data class, with errors that name the layer and path.

## Decision

`src/main/resources/site-config/site-profiles.yaml` is read once at startup by a strict Jackson
YAMLMapper (`core/profile/Profile.kt`): unknown properties, duplicate keys, nulls and scalar
coercion are errors. `params` stays a JSON tree until the compiler parses it into the variant's
`paramType` and runs Bean Validation, per layer.

## Consequences

- No `application.properties` keys for sites; Quarkus config profiles do not apply to it.
- Jackson YAML and the Kotlin module are dependencies (versions from the Quarkus BOM).

## Rejected

SmallRye `@ConfigMapping` with quarkus-config-yaml: params flatten to string keys
(`params.statuses[0]`), strict per-variant parsing needs a hand converter anyway, and the error
path of a value is lost.

## Reverse when

The target codebase already parses typed, strict, nested config another way: use that.
