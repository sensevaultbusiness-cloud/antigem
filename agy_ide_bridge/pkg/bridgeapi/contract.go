package bridgeapi

// Go bridge API contract (spec Feature G §G.12).
// The bridge exposes search, model details, downloads, installation,
// hosts, runtimes and agent compatibility checks.

// ModelSummary is a search result summary.
type ModelSummary struct {
	ID          string `json:"id"`
	Name        string `json:"name"`
	Runtime     string `json:"runtime"`
	Artifact    string `json:"artifact"`
	Host        string `json:"host"`
	Installed   bool   `json:"installed"`
}

// ModelDetails is the full model record.
type ModelDetails struct {
	ID          string `json:"id"`
	Name        string `json:"name"`
	Runtime     string `json:"runtime"`
	Host        string `json:"host"`
	Revision    string `json:"revision"`
	Quantization string `json:"quantization"`
	Files       []string `json:"files"`
	License     string `json:"license"`
}

// DownloadInfo describes a downloadable artifact.
type DownloadInfo struct {
	ModelID  string `json:"modelId"`
	URL      string `json:"url"`
	SizeBytes int64  `json:"sizeBytes"`
	Checksum string `json:"checksum"`
}

// Host is a reachable host (device, workstation, server).
type Host struct {
	ID    string `json:"id"`
	Kind  string `json:"kind"` // "device", "workstation", "server"
	Label string `json:"label"`
}

// Runtime is a reachable runtime (llamacpp, ollama, vllm, sglang, mlx-lm, ...).
type Runtime struct {
	ID    string `json:"id"`
	Kind  string `json:"kind"` // "local", "remote"
	Label string `json:"label"`
}

// CompatCheck is the result of an agent compatibility check.
type CompatCheck struct {
	ModelID  string `json:"modelId"`
	Agent    string `json:"agent"` // "claude-code", "cursor", "opencode", ...
	Compatible bool `json:"compatible"`
	Reasons  []string `json:"reasons,omitempty"`
}

// BridgeAPI is the contract implemented by the Go bridge.
type BridgeAPI interface {
	Search(query string) ([]ModelSummary, error)
	GetDetails(id string) (*ModelDetails, error)
	Download(id string) (*DownloadInfo, error)
	Install(id string) error
	ListHosts() ([]Host, error)
	ListRuntimes() ([]Runtime, error)
	CheckAgentCompatibility(modelID string, agent string) (*CompatCheck, error)
}
