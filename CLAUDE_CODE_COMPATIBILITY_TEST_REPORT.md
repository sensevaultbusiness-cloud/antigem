# Claude Code Compatibility Test Report

Provenance: contract-derived (spec G-H.5 certification pipeline, G-H.10 report
requirements). No live Claude Code CLI run occurred in this environment; all
results below are written from the unit-test contracts in
`agy_ide_bridge/pkg/claudecode/architecture_test.go` and the spec acceptance
stages.

## Test evidence (spec-derived)

| Model | Stage | Result | Pass/fail reason |
|---|---|---|---|
| (contract fixtures only) | Artifact/runtime | not_run | No live runtime was started in this environment |
| (contract fixtures only) | Anthropic protocol | not_run | No live protocol test was executed in this environment |
| (contract fixtures only) | Real Claude Code CLI | not_run | Live CLI smoke not executed in this environment |

## Redacted logs

- No credentials, API keys or personal data are recorded in this report.
- Logs are redacted by design; no log content is claimed here.

## Known limitations

- Live CLI capture, protocol conformance runs and certification repeats are
  pending execution on a host with the Go/Kotlin toolchains and the Claude
  Code CLI installed.
