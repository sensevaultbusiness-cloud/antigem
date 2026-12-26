package ai.antigem.data.engineering

import ai.antigem.data.engineering.ledger.EvidenceRegistry
import ai.antigem.data.engineering.ledger.RequirementLedger
import ai.antigem.data.engineering.ledger.WorkerBootstrapBuilder
import ai.antigem.data.engineering.ledger.WorkerReportValidator
import ai.antigem.data.engineering.model.EvidenceArtifact
import ai.antigem.data.engineering.model.EvidenceLevel
import ai.antigem.data.engineering.model.EngineeringProjectProfile
import ai.antigem.data.engineering.model.EngineeringRun
import ai.antigem.data.engineering.model.EngineeringRunDocument
import ai.antigem.data.engineering.model.RequirementRecord
import ai.antigem.data.engineering.model.SpecDocumentRef
import ai.antigem.data.engineering.store.EngineeringStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * P06 acceptance (spec §60; tests §23.8.1): the bootstrap is compact and path-based (spec/never inlined, content://
 * rejected), the ledger retains every requirement id through dedup, VERIFIED demands real evidence at the declared
 * level (a worker's sentence proves nothing), waivers are explicit, and a malformed or failing phase report can
 * never close a phase.
 */
class RequirementLedgerTest {

    private val dirs = mutableListOf<File>()
    private fun tempDir(): File = Files.createTempDirectory("eng-p6-").toFile().also { dirs += it }
    @org.junit.After fun cleanup() { dirs.forEach { it.deleteRecursively() }; dirs.clear() }

    private fun storeWithRun(): EngineeringStore {
        val store = EngineeringStore.open(File(tempDir(), "store"))
        store.saveRun(EngineeringRunDocument(run = EngineeringRun(runId = "r-6", projectId = "p-6")))
        return store
    }

    private fun req(id: String, evidenceType: String = EvidenceLevel.COMMAND_EXIT) = RequirementRecord(
        requirementId = id, sourceSha256 = "ab12", sectionAnchor = "§51.1", normalizedRequirement = "requirement $id", evidenceType = evidenceType)

    // ---- the ledger (§51.1 no-loss)

    @Test fun ledgerRetainsEveryIdThroughDedupeAndSummarizesCompactly() {
        val ledger = RequirementLedger(storeWithRun())
        ledger.ingest("r-6", listOf(req("SPEC-0001"), req("SPEC-0002")))
        ledger.ingest("r-6", listOf(req("SPEC-0002"), req("SPEC-0003"))) // duplicate id: existing record untouched
        val s = ledger.summary("r-6")!!
        assertEquals(3, s.total) // every id traceable, none merged away
        assertEquals(listOf("SPEC-0001", "SPEC-0002", "SPEC-0003"), s.ids)
        assertEquals(3, s.byStatus["UNMAPPED"])
        assertTrue(s.open == 3 && s.verified == 0)
    }

    @Test fun verifiedDemandsRealEvidenceAtTheDeclaredLevel() {
        val ledger = RequirementLedger(storeWithRun())
        ledger.ingest("r-6", listOf(req("SPEC-0007", evidenceType = EvidenceLevel.TEST_RESULT), req("SPEC-0001")))
        // a worker's own sentence is rank 0: it can never verify a TEST_RESULT requirement
        assertFalse(ledger.verify("r-6", "SPEC-0007", EvidenceLevel.WORKER_SELF_REPORT, "worker said done", "hash"))
        assertEquals("UNMAPPED", ledger.record("r-6", "SPEC-0007")!!.status)
        // real test evidence verifies it and records the hash
        assertTrue(ledger.verify("r-6", "SPEC-0007", EvidenceLevel.TEST_RESULT, "tests-out.log", "ef56"))
        val r = ledger.record("r-6", "SPEC-0007")!!
        assertEquals("VERIFIED", r.status)
        assertEquals("ef56", r.evidenceRefs["tests-out.log"])
        // and a waiver is explicit with rationale (§51.1), never silently applied
        ledger.waive("r-6", "SPEC-0001", "out of scope for this revision")
        assertEquals("WAIVED_BY_USER", ledger.record("r-6", "SPEC-0001")!!.status)
        assertEquals("out of scope for this revision", ledger.record("r-6", "SPEC-0001")!!.waiverRationale)
    }

    @Test fun implementedRecordsEvidenceButDoesNotVerify() {
        val ledger = RequirementLedger(storeWithRun())
        ledger.ingest("r-6", listOf(req("SPEC-0009")))
        ledger.implemented("r-6", "SPEC-0009", "P03", "diff.patch", "cd78")
        val r = ledger.record("r-6", "SPEC-0009")!!
        assertEquals("IMPLEMENTED", r.status) // change artifact exists, but only evidence promotes to VERIFIED
        assertEquals("P03", r.phaseId)
    }

    // ---- the bootstrap envelope (§9.1.1: paths and hashes only)

    private fun profile(specPath: String = "/ws/specs/spec.md") = EngineeringProjectProfile(
        projectId = "p-6", title = "Ledger Fixture",
        specDocument = SpecDocumentRef(importedPath = specPath, sha256 = "ab12"),
        source = ai.antigem.data.engineering.model.SourceRef(workspacePath = "/ws/project"))

    @Test fun bootstrapIsCompactPathBasedAndNeverInlinesContent() {
        val env = WorkerBootstrapBuilder.build(profile(), phaseId = "P03", workUnitId = "wu-1",
            reportPath = "/ws/reports/p03.json", requiredModelLabel = "OPENCODE/nvidia/model-x via account-a").getOrThrow()
        assertTrue("envelope stays compact", env.length <= WorkerBootstrapBuilder.MAX_ENVELOPE_CHARS)
        assertTrue("spec by path + hash, never contents", env.contains("/ws/specs/spec.md") && env.contains("ab12"))
        assertTrue("workspace root by path", env.contains("/ws/project"))
        assertTrue("phase and work unit ids", env.contains("P03") && env.contains("wu-1"))
        assertTrue("bounded section reading instructed", env.contains("bounded sections"))
        assertTrue("exact model route named", env.contains("OPENCODE/nvidia/model-x via account-a"))
        assertFalse("no source code inlined", env.contains("fun main"))
    }

    @Test fun bootstrapRejectsContentUrisAndUnpinnedSpecs() {
        assertTrue(WorkerBootstrapBuilder.build(profile(specPath = "content://spec"), "P03", "wu-1", "/ws/r.json", "m").isFailure)
        val unpinned = profile().copy(specDocument = profile().specDocument.copy(sha256 = ""))
        assertTrue(WorkerBootstrapBuilder.build(unpinned, "P03", "wu-1", "/ws/r.json", "m").isFailure)
    }

    // ---- the phase report contract (§51.3: malformed never closes)

    private fun validReportJson(status: String = "completed", tests: String = """[{"name":"unit","status":"passed","evidenceRef":"t.log"}]""",
                                modelVerified: Boolean = true, checkpoint: String? = "\"cp-1\"", blocked: String = "[]") =
        """{"schemaVersion":1,"runId":"r-6","phaseId":"P03","status":"$status",
            "worker":{"agent":"opencode","sessionId":"s1","modelCanonicalId":"m","modelIdentityVerified":$modelVerified},
            "requirementsImplemented":["SPEC-0009"],"requirementsVerified":["SPEC-0007"],"requirementsBlocked":$blocked,
            "changedFiles":[{"path":"a.kt","change":"edit","sha256":"h"}],
            "commands":[{"commandRef":"cmd-1","exitCode":0}],"tests":$tests,
            "checkpointId":$checkpoint,"nextActionProposal":"next"}"""

    @Test fun wellFormedReportValidatesAndClosesTheGate() {
        val v = WorkerReportValidator.parse(validReportJson())
        assertTrue(v is WorkerReportValidator.Verdict.Valid)
        val report = (v as WorkerReportValidator.Verdict.Valid).report
        assertTrue(WorkerReportValidator.gateClosesPhase(report))
    }

    @Test fun malformedOrLyingReportsNeverCloseThePhase() {
        // not JSON at all
        assertTrue(WorkerReportValidator.parse("{oops") is WorkerReportValidator.Verdict.Invalid)
        // missing required identity
        assertTrue(WorkerReportValidator.parse(validReportJson().replace("\"runId\":\"r-6\",", "")) is WorkerReportValidator.Verdict.Invalid)
        // unverified model identity (§49.1)
        assertTrue(WorkerReportValidator.parse(validReportJson(modelVerified = false)) is WorkerReportValidator.Verdict.Invalid)
        // 'completed' without a checkpoint
        assertTrue(WorkerReportValidator.parse(validReportJson(checkpoint = null)) is WorkerReportValidator.Verdict.Invalid)
        // well-formed but a failed test ⇒ the gate refuses completion (§9.5.2)
        val failing = WorkerReportValidator.parse(validReportJson(tests = """[{"name":"unit","status":"failed","evidenceRef":"t.log"}]"""))
        assertTrue(failing is WorkerReportValidator.Verdict.Valid)
        assertFalse(WorkerReportValidator.gateClosesPhase((failing as WorkerReportValidator.Verdict.Valid).report))
        // well-formed but blocked requirements ⇒ the gate refuses
        val blocked = WorkerReportValidator.parse(validReportJson(blocked = """["SPEC-0100"]"""))
        assertFalse(WorkerReportValidator.gateClosesPhase((blocked as WorkerReportValidator.Verdict.Valid).report))
        // and 'no tests at all' is not completion evidence either (§17.5)
        val noTests = WorkerReportValidator.parse(validReportJson(tests = "[]"))
        assertFalse(WorkerReportValidator.gateClosesPhase((noTests as WorkerReportValidator.Verdict.Valid).report))
    }

    // ---- the evidence registry (§47.1 EvidenceVault: references + hashes, never contents)

    @Test fun evidenceRegistryRecordsAndLinksByRequirement() {
        val store = storeWithRun()
        RequirementLedger(store).ingest("r-6", listOf(req("SPEC-0009")))
        val reg = EvidenceRegistry(store)
        reg.register("r-6", EvidenceArtifact(artifactId = "e-1", kind = EvidenceLevel.FILE_DIFF, path = "/ws/diff.patch",
            sha256 = "cd78", sourceRunId = "r-6", sourceRequirementId = "SPEC-0009"))
        assertEquals("cd78", reg.artifact("r-6", "e-1")!!.sha256)
        assertEquals(1, reg.evidenceFor("r-6", "SPEC-0009").size)
        // summary carries counts only — the compact Assistant view
        assertEquals(1, RequirementLedger(store).summary("r-6")!!.total)
    }
}
