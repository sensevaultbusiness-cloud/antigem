package ai.antigem.ui.engineering

/**
 * The stable page-id registry (spec P12; SPEC-0095: navigation registry contract tests, unique stable IDs
 * across surfaces). The ids match the real integration points: `overviewPage(id)` in PageOverview.kt and the
 * FloatingSwitcherWidget selection map, plus the new Engineering UI pages (EngineeringScreen + its panels:
 * ProjectBinding, RequirementLedger, WorkerStatus, ModelPolicy, EnvironmentCenter, EvidenceViewer, Approval).
 *
 * Pure Kotlin on purpose: this registry is the harness-testable contract; the Compose wiring (AppViewMode,
 * overviewPage branches, switcher mapping) is Android/Compose and verified by CI.
 */
object EngineeringPages {

    /** The pre-existing app page ids (must remain functional). */
    val LEGACY_IDS: List<String> = listOf(
        "chat", "ide", "terminal", "browser", "notes", "files", "run", "private", "network", "teams"
    )

    /** The new Engineering UI page ids. */
    val ENGINEERING_IDS: List<String> = listOf(
        "engineering",
        "engineering_project",
        "engineering_requirements",
        "engineering_worker",
        "engineering_model_policy",
        "engineering_environment",
        "engineering_evidence",
        "engineering_approval"
    )

    /** Every stable page id across all surfaces; must be unique (SPEC-0095). */
    val ALL_IDS: List<String> = (LEGACY_IDS + ENGINEERING_IDS).distinct()

    /** The default switcher/overview selection when nothing is saved. */
    const val DEFAULT_ID = "chat"

    fun isKnown(id: String): Boolean = ALL_IDS.contains(id)

    /** True only when every id is known and the list has no duplicates. */
    fun isUnique(): Boolean = ALL_IDS.toSet().size == ALL_IDS.size

    /** Saved switcher/overview id validation: a known saved id is kept, anything else falls back to the default. */
    fun normalizeSavedId(saved: String?): String {
        if (saved != null && isKnown(saved)) return saved
        return DEFAULT_ID
    }
}
