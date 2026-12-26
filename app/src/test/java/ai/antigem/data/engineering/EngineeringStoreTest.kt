package ai.antigem.data.engineering

import ai.antigem.data.engineering.model.ENGINEERING_SCHEMA_VERSION
import ai.antigem.data.engineering.model.EngineeringPhase
import ai.antigem.data.engineering.model.EngineeringProjectProfile
import ai.antigem.data.engineering.model.EngineeringRun
import ai.antigem.data.engineering.model.EngineeringRunDocument
import ai.antigem.data.engineering.model.EvidenceArtifact
import ai.antigem.data.engineering.model.RequirementRecord
import ai.antigem.data.engineering.model.ReviewAttempt
import ai.antigem.data.engineering.model.RouteStatus
import ai.antigem.data.engineering.model.RunStatus
import ai.antigem.data.engineering.model.SourceRef
import ai.antigem.data.engineering.model.SpecDocumentRef
import ai.antigem.data.engineering.model.SubmoduleState
import ai.antigem.data.engineering.model.WorkerObservation
import ai.antigem.data.engineering.store.EngineeringStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

/**
 * P02 acceptance (spec §60): profiles, runs, phases, ledger, observations, approvals, evidence and review attempts
 * survive process recreation (a fresh store on the same directory); migrations are additive and never erase;
 * a corrupt or newer-schema document is quarantined with its bytes preserved; and no model carries a secret field.
 * Pure JVM: runs anywhere (this host's kotlinc harness and the app's CI suite alike).
 */
class EngineeringStoreTest {

    private val dirs = mutableListOf<File>()

    private fun tempDir(): File =
        java.nio.file.Files.createTempDirectory("eng-store-").toFile().also { dirs += it }

    @org.junit.After fun cleanup() {
        dirs.forEach { it.deleteRecursively() }
        dirs.clear()
    }

    private fun profile() = EngineeringProjectProfile(
        projectId = "p-1", title = "Expense Tracker APK", goal = "ship it",
        specDocument = SpecDocumentRef(uri = "content://spec", importedPath = "/ws/spec.md", sha256 = "ab12", revision = 3, grantPersisted = true),
        source = SourceRef(kind = "ZIP_ARCHIVE", workspacePath = "/ws/source", archiveSha256 = "cd34", submoduleState = SubmoduleState.SUBMODULES_INITIALIZED),
        preferredAgent = "OPENCODE", modelPolicyId = "mp-1")

    private fun runDoc() = EngineeringRunDocument(
        run = EngineeringRun(runId = "r-1", projectId = "p-1", status = RunStatus.RUNNING_PHASE, activePhase = "P03", workerKind = "OPENCODE"),
        phases = listOf(EngineeringPhase(phaseId = "P03", order = 3, status = "RUNNING", dependencies = listOf("P02"))),
        requirements = listOf(RequirementRecord(
            requirementId = "SPEC-0107", sourceSha256 = "ab12", sectionAnchor = "§50.1",
            normalizedRequirement = "profile binds independently", status = "IN_PROGRESS",
            evidenceRefs = mapOf("e-1" to "ef56"))),
        evidence = listOf(EvidenceArtifact(artifactId = "e-1", kind = "FILE_DIFF", path = "/ws/diff.patch", sha256 = "ef56", sourceRunId = "r-1")),
        reviewAttempts = listOf(ReviewAttempt(attemptId = "ra-1", taskId = "k_1", reviewerId = "m_rev", outcome = "PASS", at = 42)))

    // 1. every entity survives recreation of the store (process death in miniature)
    @Test fun profilesRunsPhasesLedgerEvidenceAndAttemptsSurviveRecreation() {
        val dir = tempDir()
        EngineeringStore.open(dir).let { s ->
            s.upsertProfile(profile())
            s.saveRun(runDoc())
            s.updateApprovals { it.copy(requests = listOf(ai.antigem.data.engineering.model.ApprovalRequest(requestId = "ap-1", actionType = "git-push", scope = "stage0-closure", riskTier = "HIGH"))) }
            s.saveObservations(s.loadObservations().copy(
                workers = listOf(WorkerObservation(agentKind = "OPENCODE", modelIdentity = "nvidia/model-x", modelIdentityVerified = true)),
                providerRoutes = listOf(ai.antigem.data.engineering.model.ProviderRouteObservation(routeId = "rt-1", agentKind = "OPENCODE", status = RouteStatus.RATE_LIMITED))))
        }
        // a brand-new store instance on the same directory == app restarted / process died
        val reopened = EngineeringStore.open(dir)
        assertEquals(listOf(profile()), reopened.loadProfiles().profiles)
        assertEquals(listOf(runDoc()), listOf(reopened.loadRun("r-1")))
        assertEquals("OPENCODE", reopened.listRuns().single().workerKind)
        assertEquals("IN_PROGRESS", reopened.loadRun("r-1")!!.requirements.single().status)
        assertEquals("PASS", reopened.loadRun("r-1")!!.reviewAttempts.single().outcome)
        assertEquals("HIGH", reopened.loadApprovals().requests.single().riskTier)
        assertEquals(RouteStatus.RATE_LIMITED, reopened.loadObservations().providerRoutes.single().status)
        assertEquals(ENGINEERING_SCHEMA_VERSION, reopened.loadProfiles().schemaVersion)
        assertTrue("no namespace quarantined on a clean save/load cycle", reopened.quarantined.isEmpty())
    }

    // 2. atomic run update: phase + requirement commit together in one document write
    @Test fun updateRunCommitsPhaseAndRequirementTogether() {
        val dir = tempDir()
        val s = EngineeringStore.open(dir)
        s.saveRun(runDoc())
        val updated = s.updateRun("r-1") { d ->
            d.copy(
                run = d.run.copy(status = RunStatus.PHASE_VERIFY),
                phases = d.phases.map { it.copy(status = "VERIFYING") },
                requirements = d.requirements.map { it.copy(status = "VERIFIED") })
        }!!
        assertEquals(RunStatus.PHASE_VERIFY, updated.run.status)
        assertEquals("VERIFYING", updated.phases.single().status)
        assertEquals("VERIFIED", updated.requirements.single().status)
        // and the same view survives a restart
        val reopened = EngineeringStore.open(dir)
        assertEquals("VERIFIED", reopened.loadRun("r-1")!!.requirements.single().status)
    }

    // 3. a document from a NEWER schema is quarantined: never erased, writes refused
    @Test fun newerSchemaDocumentIsQuarantinedNotErased() {
        val dir = tempDir()
        val s = EngineeringStore.open(dir)
        s.upsertProfile(profile())
        val file = File(dir, "profiles.json")
        val newer = file.readText().replace("\"schema_version\":$ENGINEERING_SCHEMA_VERSION", "\"schema_version\":${ENGINEERING_SCHEMA_VERSION + 99}")
        file.writeText(newer)
        val reopened = EngineeringStore.open(dir)
        assertTrue(reopened.quarantined.contains("profiles.json"))
        assertEquals("memory stays empty for the quarantined namespace", 0, reopened.loadProfiles().profiles.size)
        try {
            reopened.upsertProfile(profile())
            fail("writes to a quarantined namespace must be refused")
        } catch (_: IllegalStateException) {
        }
        assertEquals("the newer document's bytes are preserved untouched", newer, file.readText())
    }

    // 4. corrupt JSON is quarantined the same way — no data erasure on a bad write
    @Test fun corruptDocumentIsQuarantinedNotErased() {
        val dir = tempDir()
        val s = EngineeringStore.open(dir)
        s.saveRun(runDoc())
        val file = File(dir, "run-r-1.json")
        val garbage = "{not json at all"
        file.writeText(garbage)
        val reopened = EngineeringStore.open(dir)
        assertTrue(reopened.quarantined.contains("run-r-1.json"))
        assertNull(reopened.loadRun("r-1"))
        assertEquals(garbage, file.readText())
        try {
            reopened.saveRun(runDoc()); fail("writes to a quarantined run must be refused")
        } catch (_: IllegalStateException) {
        }
    }

    // 5. forward compatibility: unknown keys added by a future version are ignored, not fatal (additive migration)
    @Test fun unknownKeysFromFutureVersionsAreIgnored() {
        val dir = tempDir()
        val s = EngineeringStore.open(dir)
        s.upsertProfile(profile())
        val file = File(dir, "profiles.json")
        file.writeText(file.readText().dropLast(1) + ",\"future_field\":{\"nested\":[1,2,3]}}")
        val reopened = EngineeringStore.open(dir)
        assertEquals("p-1", reopened.loadProfiles().profiles.single().projectId)
        assertTrue(reopened.quarantined.isEmpty())
    }

    // 6. missing documents are simply empty (a fresh install is not an error)
    @Test fun freshDirectoryIsEmptyNotError() {
        val s = EngineeringStore.open(tempDir())
        assertEquals(0, s.loadProfiles().profiles.size)
        assertNull(s.loadRun("nope"))
        assertEquals(0, s.listRuns().size)
        assertEquals(0, s.loadApprovals().requests.size)
        assertEquals(0, s.loadObservations().workers.size)
    }

    // 7. the no-secret invariant: no model field is named like a secret container
    @Test fun noSecretFieldsInDomainModels() {
        val modelClasses = listOf(
            EngineeringProjectProfile::class, SpecDocumentRef::class, SourceRef::class,
            ai.antigem.data.engineering.model.OutputRef::class, ai.antigem.data.engineering.model.ModelRouteRef::class,
            ai.antigem.data.engineering.model.TaskModelPolicy::class, EngineeringRun::class, EngineeringPhase::class,
            RequirementRecord::class, WorkerObservation::class,
            ai.antigem.data.engineering.model.ProviderRouteObservation::class, EvidenceArtifact::class,
            ai.antigem.data.engineering.model.ApprovalRequest::class, ReviewAttempt::class)
        val forbidden = Regex("(?i)(api_?key|secret|password|token|bearer|keystore|private_?key)")
        modelClasses.forEach { c ->
            c.java.declaredFields.forEach { f ->
                assertFalse("${c.java.simpleName}.${f.name} looks like a secret container", forbidden.containsMatchIn(f.name))
            }
        }
    }

    // 8. a run document keeps its own snapshot of what it references: ids and hashes travel with the record
    @Test fun requirementRecordsCarrySourceAnchorsAndEvidenceHashes() {
        val dir = tempDir()
        val s = EngineeringStore.open(dir)
        s.saveRun(runDoc())
        val r = EngineeringStore.open(dir).loadRun("r-1")!!.requirements.single()
        assertEquals("ab12", r.sourceSha256)
        assertEquals("§50.1", r.sectionAnchor)
        assertEquals(1, r.evidenceRefs.size)
        assertEquals("ef56", r.evidenceRefs.values.single())
        assertEquals("SPEC-0107", r.requirementId) // immutable id, never renumbered (§51.1)
    }
}
