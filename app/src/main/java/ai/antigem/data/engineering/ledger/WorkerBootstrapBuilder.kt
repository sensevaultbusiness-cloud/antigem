package ai.antigem.data.engineering.ledger

import ai.antigem.data.engineering.model.EngineeringProjectProfile

/**
 * Builds the compact, path-based bootstrap envelope the Worker Model receives (spec §9.1.1, §1.5): stable paths and
 * hashes only — the specification and repository are NEVER inlined into the prompt; the worker reads them itself with
 * its own tools. The envelope is deliberately small: a hard compactness ceiling guards against accidental context
 * flooding (§1.4/§23.8.1).
 */
object WorkerBootstrapBuilder {

    const val MAX_ENVELOPE_CHARS = 4_000

    data class Envelope(
        val projectId: String,
        val phaseId: String,
        val workUnitId: String,
        val specPath: String,
        val specSha256: String,
        val workspaceRoot: String,
        val instructionsPath: String,
        val reportPath: String,
        val requiredModelLabel: String
    )

    fun build(
        profile: EngineeringProjectProfile,
        phaseId: String,
        workUnitId: String,
        reportPath: String,
        requiredModelLabel: String
    ): Result<String> = runCatching {
        val e = Envelope(
            projectId = profile.projectId, phaseId = phaseId, workUnitId = workUnitId,
            specPath = profile.specDocument.importedPath, specSha256 = profile.specDocument.sha256,
            workspaceRoot = profile.source.workspacePath, instructionsPath = profile.instructionsPath,
            reportPath = reportPath, requiredModelLabel = requiredModelLabel)
        require(e.specPath.isNotBlank() && !e.specPath.startsWith("content://")) { "the staged spec path must be a real file (§50.3)" }
        require(e.specSha256.isNotBlank()) { "spec SHA-256 must be pinned before delegation" }
        val text = buildString {
            appendLine("You are the implementation Worker Model for AntiGem project: ${profile.title}.")
            appendLine()
            appendLine("Read the project instructions and implementation specification yourself using your native file tools:")
            appendLine("- Specification: ${e.specPath}")
            appendLine("- Specification SHA-256: ${e.specSha256}")
            appendLine("- Source/workspace root: ${e.workspaceRoot}")
            appendLine("- Repository instructions: inspect AGENTS.md and the repository's README/build docs first.")
            appendLine("- Current phase: ${e.phaseId}")
            appendLine("- Work unit: ${e.workUnitId}")
            if (e.instructionsPath.isNotBlank()) appendLine("- Project instructions: ${e.instructionsPath}")
            appendLine()
            appendLine("Do not assume the specification text has been pasted into this prompt. Read it from the path above, in bounded sections from beginning to end; extract every requirement, prohibition and acceptance criterion into your requirement ledger with stable ids. Do not dump the repository or generated/build/cache directories into one context.")
            appendLine()
            appendLine("Before editing: report the repository identity, branch/revision, dirty state and a dependency-aware plan for this phase. Then implement only the authorized phase scope, using your own terminal/tools for commands, tests and builds.")
            appendLine()
            appendLine("At phase end, create the structured report at ${e.reportPath} using the required schema (schemaVersion 1): status, requirements implemented/verified/blocked, changedFiles, commands with exit codes, tests with status, checkpointId, nextActionProposal. Never report a test as passed unless it ran. ${e.requiredModelLabel} is the required exact model route for this work unit.")
        }
        require(text.length <= MAX_ENVELOPE_CHARS) {
            "bootstrap envelope grew past the compactness ceiling (${text.length} > $MAX_ENVELOPE_CHARS chars): paths only, never contents (§1.4)"
        }
        text
    }
}
