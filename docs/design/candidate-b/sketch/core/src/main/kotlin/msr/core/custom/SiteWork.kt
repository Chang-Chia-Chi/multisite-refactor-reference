package msr.core.custom

import jakarta.inject.Singleton
import org.jdbi.v3.core.Jdbi
import java.time.LocalDateTime

/**
 * The site of one unit of work. A data value: bind it, stamp it, log it.
 * Never compare it or branch on it (hard rule 1). Variants never receive it at all.
 */
data class SiteContext(val siteId: String)

/**
 * The one time value of a unit of work. `now` is wall-clock time in the business time zone,
 * the zone the DATE columns are stored in (what legacy SQL got from SYSDATE). Never an Instant.
 */
data class QueryContext(val now: LocalDateTime)

/** Where a unit of work gets its `now`. Production: [DbTimeSource]. Tests: FixedTimeSource (app test sources) or `{ t }`. */
fun interface TimeSource {
    fun now(): LocalDateTime
}

/**
 * Production clock (ADR 0002): `SELECT SYSDATE FROM dual`, once per unit of work.
 * Keeps legacy SYSDATE semantics and has no app/DB clock skew. A DATE read as LocalDateTime
 * goes through ojdbc11 without any zone conversion, so the JVM default zone does not matter.
 */
@Singleton
class DbTimeSource(private val jdbi: Jdbi) : TimeSource {
    override fun now(): LocalDateTime = TODO("not implemented")
    // jdbi.withHandle { it.createQuery("SELECT SYSDATE FROM dual").mapTo(LocalDateTime::class.java).one() }
}

/**
 * One unit of work for one site. Every core flow takes it as its first parameter and passes it down.
 *
 * Only [Resolver.open] creates one: the constructor is `internal`, and core is its own Maven module,
 * so nothing in app, capability or tests can call it (ADR 0001). Holding a SiteWork therefore proves:
 *  - the site is declared under `sites:` (an undeclared id threw in open, no fallback to `default`),
 *  - the clock was read exactly once (every query in the unit binds the same `now`),
 *  - the site's profile is already resolved (lookups below are map reads, nothing can be missing).
 *
 * Immutable. Safe to hand to another thread or coroutine; nothing about the site lives in ambient state.
 */
class SiteWork internal constructor(
    val site: SiteContext,
    val ctx: QueryContext,
    internal val profile: CompiledSite,
) {
    /**
     * This site's policy at [point], bound once at startup.
     * Typed by the point object, so the call site has no KClass and no cast:
     *
     *     val rule = work.policy(PriorityRule)     // PriorityRule's companion object is the point
     */
    fun <T : Any> policy(point: PolicyPoint<T>): T = TODO("not implemented")
    // point.type.cast(profile.policies.getValue(point))
    // getValue cannot miss: startup proved every point resolves for every declared site.
}
