package msr.legacy

// LEGACY. Compiled, run only by the shadow test (app test scope). Never imported by main code: the
// app module has legacy as a <scope>test</scope> dependency, so an import from main does not compile.
//
// Layout of the legacy Maven module (three drifted copies of one planning module):
//   msr/legacy/SiteHolder.kt                     ambient site id (smell: ThreadLocal)
//   msr/legacy/sitea/planning/OrderPlanner.kt    copy deployed at site A
//   msr/legacy/siteb/planning/OrderPlanner.kt    copy deployed at site B
//   msr/legacy/sitec/planning/OrderPlanner.kt    copy deployed at site C
// Each copy has its own PlanOrder class and its own toPlanOrders() helper (copied, slightly different).

/** Set by the old servlet filter from the request header; read anywhere below. Smell: ambient state. */
object SiteHolder {
    private val current = ThreadLocal<String>()
    fun set(siteId: String) = current.set(siteId)
    fun get(): String = current.get() ?: error("no site on this thread")
    fun clear() = current.remove()
}
