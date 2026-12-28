package ai.antigem.ui.engineering

import ai.antigem.data.engineering.approval.EngineeringApprovalPolicy
import ai.antigem.data.engineering.environment.CapabilityPackRegistry
import ai.antigem.data.engineering.environment.DeclaredPackHealthProbe
import ai.antigem.data.engineering.model.EngineeringProjectProfile
import ai.antigem.data.engineering.model.RunStatus
import ai.antigem.data.engineering.runner.EngineeringRunController
import ai.antigem.data.engineering.runner.RunForegroundService
import ai.antigem.data.engineering.runner.EngineeringStateMachine
import ai.antigem.data.engineering.store.EngineeringStore
import ai.antigem.data.engineering.worker.WorkerAdapterRegistry
import ai.antigem.i18n.L
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * The Engineering Assistant page (spec P12/§57): a thin control-plane UI over the durable store — the dashboard with
 * the one-trigger action (§19.2: Start/Resume/Continue), and the panels for Project binding, the Requirement Ledger,
 * Worker status, Model Policy, the Environment Center, Evidence, and the Approval inbox. Every panel reads the real
 * domain objects (EngineeringStore, WorkerAdapterRegistry, CapabilityPackRegistry, the P08 approval policy) — nothing
 * here invents data, and nothing is a stub.
 */
sealed interface EngineeringRoute {
    data object Dashboard : EngineeringRoute
    data object ProjectBinding : EngineeringRoute
    data object RequirementLedger : EngineeringRoute
    data object WorkerStatus : EngineeringRoute
    data object ModelPolicy : EngineeringRoute
    data object EnvironmentCenter : EngineeringRoute
    data object EvidenceViewer : EngineeringRoute
    data object Approval : EngineeringRoute
}

@Composable
fun EngineeringScreen(isVisible: Boolean, onClose: () -> Unit) {
    val store = remember { EngineeringStore.attached() }
    var revision by remember { mutableIntStateOf(0) }
    val stack = remember { mutableStateListOf<EngineeringRoute>(EngineeringRoute.Dashboard) }
    val route = stack.lastOrNull() ?: EngineeringRoute.Dashboard
    BackHandler(enabled = isVisible) {
        if (stack.size > 1) stack.removeAt(stack.lastIndex) else onClose()
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { if (stack.size > 1) stack.removeAt(stack.lastIndex) else onClose() }) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = L.engineering.screen.back)
                }
                Text(
                    text = when (route) {
                        EngineeringRoute.Dashboard -> L.engineering.screen.title
                        EngineeringRoute.ProjectBinding -> L.engineering.screen.project
                        EngineeringRoute.RequirementLedger -> L.engineering.screen.requirements
                        EngineeringRoute.WorkerStatus -> L.engineering.screen.worker
                        EngineeringRoute.ModelPolicy -> L.engineering.screen.modelPolicy
                        EngineeringRoute.EnvironmentCenter -> L.engineering.screen.environment
                        EngineeringRoute.EvidenceViewer -> L.engineering.screen.evidence
                        EngineeringRoute.Approval -> L.engineering.screen.approvals
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 4.dp)
                )
            }
            HorizontalDivider()
            when (route) {
                EngineeringRoute.Dashboard -> EngineeringDashboard(store, revision, { revision++ }, { stack.add(it) })
                EngineeringRoute.ProjectBinding -> ProjectBindingPanel(store, revision)
                EngineeringRoute.RequirementLedger -> RequirementLedgerPanel(store, revision)
                EngineeringRoute.WorkerStatus -> WorkerStatusPanel(isVisible)
                EngineeringRoute.ModelPolicy -> ModelPolicyPanel(store, revision)
                EngineeringRoute.EnvironmentCenter -> EnvironmentCenterPanel()
                EngineeringRoute.EvidenceViewer -> EvidencePanel(store, revision)
                EngineeringRoute.Approval -> ApprovalPanel(store, revision, { revision++ })
            }
        }
    }
}

/** The one primary action per run state (§19.2): Start when ready, Resume when paused, Continue otherwise. */
@Composable
private fun EngineeringDashboard(
    store: EngineeringStore,
    revision: Int,
    onChanged: () -> Unit,
    onOpen: (EngineeringRoute) -> Unit
) {
    val profiles = remember(revision) { store.loadProfiles().profiles }
    val runs = remember(revision) { store.listRuns() }
    val pendingApprovals = remember(revision) { store.loadApprovals().requests.count { it.decision == null } }
    val profile = profiles.firstOrNull { it.active } ?: profiles.firstOrNull()
    val liveRun = profile?.let { p -> runs.firstOrNull { it.projectId == p.projectId && it.status !in EngineeringStateMachine.TERMINAL } }
    val context = androidx.compose.ui.platform.LocalContext.current
    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
        item {
            Text(
                text = profile?.title?.takeIf { it.isNotBlank() } ?: L.engineering.screen.noProject,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            profile?.description?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 2.dp))
            }
            Spacer(Modifier.height(12.dp))
            if (profile != null) {
                // the one real trigger (§19.2): Start creates a DRAFT run, Resume/Continue re-enter the spine
                // from a pause (a legal state-machine transition), Pause/Stop apply to an actively running run.
                val controller = remember { EngineeringRunController(store) }
                if (liveRun == null) {
                    Button(onClick = {
                        controller.start(profile.projectId); RunForegroundService.sync(context); onChanged()
                    }) { Text(L.engineering.screen.start) }
                } else if (liveRun.status in EngineeringStateMachine.PAUSED) {
                    Button(onClick = {
                        controller.transition(liveRun.runId, RunStatus.READY); RunForegroundService.sync(context); onChanged()
                    }) {
                        Text(
                            if (liveRun.status == RunStatus.PAUSED_APPROVAL || liveRun.status == RunStatus.PAUSED_MODEL_ROUTE)
                                L.engineering.screen.continueRun
                            else L.engineering.screen.resume
                        )
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = {
                            controller.transition(liveRun.runId, RunStatus.PAUSED_USER_INPUT); RunForegroundService.sync(context); onChanged()
                        }) { Text(L.engineering.screen.pause) }
                        TextButton(onClick = {
                            controller.transition(liveRun.runId, RunStatus.CANCELLED); RunForegroundService.sync(context); onChanged()
                        }) { Text(L.engineering.screen.stop) }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = if (liveRun == null) L.engineering.screen.noRuns
                else "${L.engineering.screen.runState}: ${liveRun.status}",
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = L.engineering.screen.pendingApprovals(pendingApprovals),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 2.dp)
            )
            Spacer(Modifier.height(16.dp))
        }
        val panels = listOf(
            L.engineering.screen.project to EngineeringRoute.ProjectBinding,
            L.engineering.screen.requirements to EngineeringRoute.RequirementLedger,
            L.engineering.screen.worker to EngineeringRoute.WorkerStatus,
            L.engineering.screen.modelPolicy to EngineeringRoute.ModelPolicy,
            L.engineering.screen.environment to EngineeringRoute.EnvironmentCenter,
            L.engineering.screen.evidence to EngineeringRoute.EvidenceViewer,
            L.engineering.screen.approvals to EngineeringRoute.Approval
        )
        items(panels) { (title, target) ->
            Row(
                Modifier.fillMaxWidth().clickable { onOpen(target) }.padding(vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text("›", style = MaterialTheme.typography.bodyLarge)
            }
            HorizontalDivider()
        }
    }
}

@Composable
private fun ProjectBindingPanel(store: EngineeringStore, revision: Int) {
    val profiles = remember(revision) { store.loadProfiles().profiles }
    if (profiles.isEmpty()) {
        EmptyHint(L.engineering.screen.noProfiles)
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
        items(profiles, key = { it.projectId }) { p: EngineeringProjectProfile ->
            Text(p.title.ifBlank { p.projectId }, fontWeight = FontWeight.SemiBold)
            Text(
                "${L.engineering.screen.spec}: " +
                    (p.specDocument.displayName.ifBlank { p.specDocument.sha256.take(12) }
                        .takeIf { it.isNotBlank() } ?: L.engineering.screen.noSpec),
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                "${L.engineering.screen.source}: " + p.source.workspacePath.ifBlank { p.source.repoUrl },
                style = MaterialTheme.typography.bodySmall
            )
            if (p.targets.isNotEmpty()) {
                Text("${L.engineering.screen.targets}: ${p.targets.joinToString()}", style = MaterialTheme.typography.bodySmall)
            }
            Text(
                "${L.engineering.screen.autonomy}: ${p.autonomy} · ${L.engineering.screen.revision}: ${p.profileRevision}",
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
private fun RequirementLedgerPanel(store: EngineeringStore, revision: Int) {
    val doc = remember(revision) { store.listRuns().maxByOrNull { it.startedAt }?.let { store.loadRun(it.runId) } }
    val requirements = doc?.requirements ?: emptyList()
    if (requirements.isEmpty()) {
        EmptyHint(L.engineering.screen.requirementsNone)
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
        item { Text(L.engineering.screen.requirementsCount(requirements.size), fontWeight = FontWeight.SemiBold); Spacer(Modifier.height(8.dp)) }
        items(requirements, key = { it.requirementId }) { r ->
            Text(r.requirementId, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(r.normalizedRequirement.take(160), style = MaterialTheme.typography.bodySmall)
            Text(
                "${L.engineering.screen.status}: ${r.status} · ${L.engineering.screen.evidenceType}: ${r.evidenceType}",
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun WorkerStatusPanel(isVisible: Boolean) {
    LaunchedEffect(isVisible) { if (isVisible) WorkerAdapterRegistry.probeAll() }
    val probes by WorkerAdapterRegistry.probes.collectAsState()
    if (probes.isEmpty()) {
        EmptyHint(L.engineering.screen.noProbes)
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
        items(probes.values.sortedBy { it.agentKind.name }, key = { it.agentKind.name }) { probe ->
            Text(
                probe.agentKind.name + if (probe.installed) "" else " · " + L.engineering.screen.notInstalled,
                fontWeight = FontWeight.SemiBold
            )
            if (probe.version.isNotBlank()) Text(probe.version, style = MaterialTheme.typography.bodySmall)
            if (probe.capabilities.isNotEmpty()) {
                Text("${L.engineering.screen.capabilities}: ${probe.capabilities.sorted().joinToString()}", style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun ModelPolicyPanel(store: EngineeringStore, revision: Int) {
    val policies = remember(revision) { store.loadProfiles().modelPolicies }
    if (policies.isEmpty()) {
        EmptyHint(L.engineering.screen.policiesNone)
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
        items(policies, key = { it.policyId }) { p ->
            Text(p.taskType, fontWeight = FontWeight.SemiBold)
            Text(
                "${p.preferredRoute.agentKind}:${p.preferredRoute.providerId}/${p.preferredRoute.providerModelId}",
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                (if (p.strictSameModel) L.engineering.screen.strictSameModel else L.engineering.screen.alternatesAllowed) +
                    " · ${L.engineering.screen.maxAttempts}: ${p.maxAttempts}",
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun EnvironmentCenterPanel() {
    val packs = remember { CapabilityPackRegistry.all() }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
        items(packs, key = { it.id }) { pack ->
            val health = DeclaredPackHealthProbe.check(pack)
            Text(pack.name, fontWeight = FontWeight.SemiBold)
            Text(
                "${L.engineering.screen.packState}: ${health.state}" +
                    (if (CapabilityPackRegistry.isInstalled(pack.id)) " · ${L.engineering.screen.installed}" else ""),
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun EvidencePanel(store: EngineeringStore, revision: Int) {
    val doc = remember(revision) { store.listRuns().maxByOrNull { it.startedAt }?.let { store.loadRun(it.runId) } }
    if (doc == null || (doc.evidence.isEmpty() && doc.egmReviews.isEmpty() && doc.reviewAttempts.isEmpty())) {
        EmptyHint(L.engineering.screen.evidenceNone)
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
        items(doc.evidence, key = { it.artifactId }) { e ->
            Text(e.kind, fontWeight = FontWeight.SemiBold)
            Text(e.path, style = MaterialTheme.typography.bodySmall)
            if (e.sha256.isNotBlank()) Text("sha256: ${e.sha256.take(16)}…", style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(10.dp))
        }
        items(doc.egmReviews, key = { it.phaseId + it.reviewer }) { review ->
            Text(L.engineering.screen.egmReview + ": " + review.phaseId, fontWeight = FontWeight.SemiBold)
            Text(
                "${review.reviewer} · " +
                    (if (review.passed) L.engineering.screen.passed else L.engineering.screen.failed),
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(10.dp))
        }
        items(doc.reviewAttempts, key = { it.attemptId }) { attempt ->
            Text(attempt.reviewerId + " · " + attempt.outcome, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun ApprovalPanel(store: EngineeringStore, revision: Int, onChanged: () -> Unit) {
    val requests = remember(revision) { store.loadApprovals().requests }
    if (requests.isEmpty()) {
        EmptyHint(L.engineering.screen.approvalsNone)
        return
    }
    val pendingFirst = requests.sortedBy { it.decision != null }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
        items(pendingFirst, key = { it.requestId }) { request ->
            Text(request.actionType, fontWeight = FontWeight.SemiBold)
            Text(request.scope.take(96), style = MaterialTheme.typography.bodySmall)
            Text(
                "${L.engineering.screen.risk}: ${request.riskTier} · " +
                    (request.decision ?: L.engineering.screen.pending),
                style = MaterialTheme.typography.bodySmall
            )
            if (request.decision == null) {
                Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        EngineeringApprovalPolicy.decideRequest(store, request.requestId, "ALLOW_ONCE", "user"); onChanged()
                    }) { Text(L.engineering.screen.allowOnce) }
                    TextButton(onClick = {
                        EngineeringApprovalPolicy.decideRequest(store, request.requestId, "ALLOW_PROJECT_RULE", "user"); onChanged()
                    }) { Text(L.engineering.screen.allowProjectRule) }
                    TextButton(onClick = {
                        EngineeringApprovalPolicy.decideRequest(store, request.requestId, "DENY", "user"); onChanged()
                    }) { Text(L.engineering.screen.deny) }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
private fun EmptyHint(text: String) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) { Text(text, style = MaterialTheme.typography.bodyMedium) }
}
