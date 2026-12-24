package modelhubapi

import (
	"encoding/json"
	"net/http"
	"net/url"
	"strings"
)

// ---------------------------------------------------------------------------
// Request / response types (JSON-tagged, per spec §12 bridge API contract)
// ---------------------------------------------------------------------------

// SourceInfo describes one catalog source (connector).
type SourceInfo struct {
	ID          string `json:"id"`
	Name        string `json:"name"`
	Enabled     bool   `json:"enabled"`
	LastRefresh string `json:"lastRefresh"`
}

// SourceError is a non-fatal per-source error in search results.
type SourceError struct {
	SourceID string `json:"sourceId"`
	Message  string `json:"message"`
}

// ModelSummary is a search result summary.
type ModelSummary struct {
	ID        string `json:"id"`
	Name      string `json:"name"`
	Runtime   string `json:"runtime"`
	Artifact  string `json:"artifact"`
	Host      string `json:"host"`
	Installed bool   `json:"installed"`
}

// ModelDetails is the full model record.
type ModelDetails struct {
	ID           string   `json:"id"`
	Name         string   `json:"name"`
	Runtime      string   `json:"runtime"`
	Host         string   `json:"host"`
	Revision     string   `json:"revision"`
	Quantization string   `json:"quantization"`
	Files        []string `json:"files"`
	License      string   `json:"license"`
}

// FileInfo describes one file of a repository/variant.
type FileInfo struct {
	RepoID     string `json:"repoId"`
	FilePath   string `json:"filePath"`
	FileFormat string `json:"fileFormat"`
	SizeBytes  int64  `json:"sizeBytes"`
	Checksum   string `json:"checksum"`
}

// ArtifactManifest is the resolved immutable manifest for an artifact.
type ArtifactManifest struct {
	RepoID     string     `json:"repoId"`
	FilePath   string     `json:"filePath"`
	Revision   string     `json:"revision"`
	Files      []FileInfo `json:"files"`
	TotalBytes int64      `json:"totalBytes"`
}

// DownloadInfo describes a downloadable artifact.
type DownloadInfo struct {
	ModelID   string `json:"modelId"`
	URL       string `json:"url"`
	SizeBytes int64  `json:"sizeBytes"`
	Checksum  string `json:"checksum"`
}

// DownloadTaskInfo is a persisted download task.
type DownloadTaskInfo struct {
	ID              string `json:"id"`
	ModelID         string `json:"modelId"`
	FilePath        string `json:"filePath"`
	Status          string `json:"status"`
	TotalBytes      int64  `json:"totalBytes"`
	DownloadedBytes int64  `json:"downloadedBytes"`
	URL             string `json:"url,omitempty"`
	DestinationPath string `json:"destinationPath,omitempty"`
	Revision        string `json:"revision,omitempty"`
}

// Host is a reachable host (device, workstation, server).
type Host struct {
	ID    string `json:"id"`
	Kind  string `json:"kind"`
	Label string `json:"label"`
}

// Runtime is a reachable runtime.
type Runtime struct {
	ID    string `json:"id"`
	Kind  string `json:"kind"`
	Label string `json:"label"`
}

// ModelHealth is the health of a loaded model.
type ModelHealth struct {
	ModelID string `json:"modelId"`
	Status  string `json:"status"`
	Runtime string `json:"runtime,omitempty"`
}

// CapabilityTestResult is the outcome of an agent capability test.
type CapabilityTestResult struct {
	ModelID  string `json:"modelId"`
	TestType string `json:"testType"`
	Passed   bool   `json:"passed"`
	Detail   string `json:"detail,omitempty"`
}

// ModelCapabilities are the declared/observed capability claims.
type ModelCapabilities struct {
	ModelID          string `json:"modelId"`
	ToolCalling      string `json:"toolCalling"`
	StructuredOutput string `json:"structuredOutput"`
	Vision           string `json:"vision"`
	Audio            string `json:"audio"`
	Thinking         string `json:"thinking"`
}

// SourceCredentials is accepted via the secure channel for a source auth call.
// The token/login are stored by the service and never echoed in responses.
type SourceCredentials struct {
	Token  string `json:"token,omitempty"`
	Login  string `json:"login,omitempty"`
	Domain string `json:"domain,omitempty"`
}

// searchRequest is the body of POST /api/modelhub/search.
type searchRequest struct {
	Query   string         `json:"query"`
	Sources []string       `json:"sources"`
	Filters map[string]any `json:"filters"`
	Sort    string         `json:"sort"`
	Page    int            `json:"page"`
}

// resolveRequest is the body of POST /api/modelhub/resolve.
type resolveRequest struct {
	SourceID string `json:"sourceId"`
	RepoID   string `json:"repoId"`
	FilePath string `json:"filePath"`
	Revision string `json:"revision"`
}

// startDownloadRequest is the body of POST /api/modelhub/downloads.
type startDownloadRequest struct {
	SourceID string `json:"sourceId"`
	RepoID   string `json:"repoId"`
	FilePath string `json:"filePath"`
	Revision string `json:"revision"`
}

// ---------------------------------------------------------------------------
// ModelHubService interface (spec §12 logical operations)
// ---------------------------------------------------------------------------

type ModelHubService interface {
	Sources() ([]SourceInfo, error)
	SetSourceEnabled(id string, enabled bool) error
	SetSourceDisabled(id string) error
	SetSourceAuth(id string, creds SourceCredentials) error
	RefreshSource(id string) error
	Search(query string, sources []string, filters map[string]any, sort string, page int) ([]ModelSummary, []SourceError, error)
	ModelDetails(sourceID, repoID string) (*ModelDetails, error)
	ModelFiles(sourceID, repoID, revision string) ([]FileInfo, error)
	ResolveArtifact(sourceID, repoID, filePath, revision string) (*ArtifactManifest, error)
	StartDownload(sourceID, repoID, filePath, revision string) (*DownloadInfo, error)
	DownloadTasks() ([]DownloadTaskInfo, error)
	DownloadTask(id string) (*DownloadTaskInfo, error)
	PauseDownload(id string) error
	ResumeDownload(id string) error
	CancelDownload(id string) error
	VerifyDownload(id string) error
	RemoveInstallation(id string) error
	Hosts() ([]Host, error)
	PairHost(host Host) error
	RefreshHost(id string) error
	Runtimes() ([]Runtime, error)
	InstallRuntime(id string) error
	UpdateRuntime(id string) error
	HostRuntimes(hostID string) ([]Runtime, error)
	LoadModel(modelID string) error
	UnloadModel(modelID string) error
	ModelHealth(modelID string) (*ModelHealth, error)
	RunCapabilityTest(modelID, testType string) (*CapabilityTestResult, error)
	ModelCapabilities(modelID string) (*ModelCapabilities, error)
}

// ---------------------------------------------------------------------------
// Validation helpers
// ---------------------------------------------------------------------------

// safeID reports whether s is a safe route/record identifier:
// non-empty, no "/", no "." or "..", no control characters,
// no leading/trailing space.
func safeID(s string) bool {
	if s == "" || s == "." || s == ".." || strings.Contains(s, "/") {
		return false
	}
	for _, r := range s {
		if r < 0x20 || r == 0x7f {
			return false
		}
	}
	return !strings.HasPrefix(s, " ") && !strings.HasSuffix(s, " ")
}

// safeSourceURL reports whether raw is an http(s) URL with a host.
func safeSourceURL(raw string) bool {
	u, err := url.Parse(raw)
	if err != nil {
		return false
	}
	if u.Scheme != "http" && u.Scheme != "https" {
		return false
	}
	return u.Hostname() != ""
}

// ---------------------------------------------------------------------------
// Envelope helpers
// ---------------------------------------------------------------------------

func writeJSON(w http.ResponseWriter, status int, data any) {
	w.Header().Set("Content-Type", "application/json")
	w.WriteHeader(status)
	_ = json.NewEncoder(w).Encode(data)
}

func writeError(w http.ResponseWriter, status int, msg string) {
	writeJSON(w, status, map[string]string{"error": msg})
}

// requireID writes a 400 and reports whether the ID is safe.
func requireID(w http.ResponseWriter, id string) bool {
	if !safeID(id) {
		writeError(w, http.StatusBadRequest, "invalid id: "+id)
		return false
	}
	return true
}

// notFound writes a 404 error response.
func notFound(w http.ResponseWriter, msg string) {
	writeError(w, http.StatusNotFound, msg)
}

// ---------------------------------------------------------------------------
// modelhubAPI: HTTP handlers wired to the ModelHubService
// ---------------------------------------------------------------------------

type modelhubAPI struct {
	svc ModelHubService
}

// decodeBody decodes a JSON request body into v; on failure it writes a
// 400 error and returns false.
func decodeBody(w http.ResponseWriter, r *http.Request, v any) bool {
	if err := json.NewDecoder(r.Body).Decode(v); err != nil {
		writeError(w, http.StatusBadRequest, "invalid JSON body")
		return false
	}
	return true
}

func maxInt(v, fallback int) int {
	if v < 1 {
		return fallback
	}
	return v
}

func (api *modelhubAPI) getSources(w http.ResponseWriter, r *http.Request) {
	sources, err := api.svc.Sources()
	if err != nil {
		writeError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, sources)
}

func (api *modelhubAPI) setSourceEnabled(w http.ResponseWriter, r *http.Request) {
	sourceID := r.PathValue("sourceId")
	if !requireID(w, sourceID) {
		return
	}
	if err := api.svc.SetSourceEnabled(sourceID, true); err != nil {
		writeError(w, http.StatusBadRequest, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, map[string]string{"status": "enabled"})
}

func (api *modelhubAPI) setSourceDisabled(w http.ResponseWriter, r *http.Request) {
	sourceID := r.PathValue("sourceId")
	if !requireID(w, sourceID) {
		return
	}
	if err := api.svc.SetSourceDisabled(sourceID); err != nil {
		writeError(w, http.StatusBadRequest, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, map[string]string{"status": "disabled"})
}

func (api *modelhubAPI) setSourceAuth(w http.ResponseWriter, r *http.Request) {
	sourceID := r.PathValue("sourceId")
	if !requireID(w, sourceID) {
		return
	}
	var creds SourceCredentials
	if !decodeBody(w, r, &creds) {
		return
	}
	if err := api.svc.SetSourceAuth(sourceID, creds); err != nil {
		writeError(w, http.StatusBadRequest, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, map[string]string{"status": "auth stored"})
}

func (api *modelhubAPI) refreshSource(w http.ResponseWriter, r *http.Request) {
	sourceID := r.PathValue("sourceId")
	if !requireID(w, sourceID) {
		return
	}
	if err := api.svc.RefreshSource(sourceID); err != nil {
		writeError(w, http.StatusBadRequest, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, map[string]string{"status": "refreshed"})
}

func (api *modelhubAPI) search(w http.ResponseWriter, r *http.Request) {
	var req searchRequest
	if !decodeBody(w, r, &req) {
		return
	}
	page := maxInt(req.Page, 1)
	summaries, sourceErrors, err := api.svc.Search(req.Query, req.Sources, req.Filters, req.Sort, page)
	if err != nil {
		writeError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"models": summaries, "sourceErrors": sourceErrors})
}

func (api *modelhubAPI) modelDetails(w http.ResponseWriter, r *http.Request) {
	sourceID := r.PathValue("sourceId")
	repoID := r.PathValue("repoId")
	if !requireID(w, sourceID) || !requireID(w, repoID) {
		return
	}
	details, err := api.svc.ModelDetails(sourceID, repoID)
	if err != nil {
		notFound(w, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, details)
}

func (api *modelhubAPI) modelFiles(w http.ResponseWriter, r *http.Request) {
	sourceID := r.PathValue("sourceId")
	repoID := r.PathValue("repoId")
	if !requireID(w, sourceID) || !requireID(w, repoID) {
		return
	}
	revision := r.URL.Query().Get("revision")
	files, err := api.svc.ModelFiles(sourceID, repoID, revision)
	if err != nil {
		notFound(w, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, files)
}

func (api *modelhubAPI) resolve(w http.ResponseWriter, r *http.Request) {
	var req resolveRequest
	if !decodeBody(w, r, &req) {
		return
	}
	if !safeID(req.SourceID) || !safeID(req.RepoID) || req.FilePath == "" {
		writeError(w, http.StatusBadRequest, "invalid resolve parameters")
		return
	}
	manifest, err := api.svc.ResolveArtifact(req.SourceID, req.RepoID, req.FilePath, req.Revision)
	if err != nil {
		notFound(w, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, manifest)
}

func (api *modelhubAPI) startDownload(w http.ResponseWriter, r *http.Request) {
	var req startDownloadRequest
	if !decodeBody(w, r, &req) {
		return
	}
	if !safeID(req.SourceID) || !safeID(req.RepoID) || req.FilePath == "" {
		writeError(w, http.StatusBadRequest, "invalid download parameters")
		return
	}
	info, err := api.svc.StartDownload(req.SourceID, req.RepoID, req.FilePath, req.Revision)
	if err != nil {
		notFound(w, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, info)
}

func (api *modelhubAPI) downloadTasksList(w http.ResponseWriter, r *http.Request) {
	tasks, err := api.svc.DownloadTasks()
	if err != nil {
		writeError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, tasks)
}

func (api *modelhubAPI) downloadTask(w http.ResponseWriter, r *http.Request) {
	id := r.PathValue("downloadId")
	if !requireID(w, id) {
		return
	}
	task, err := api.svc.DownloadTask(id)
	if err != nil {
		notFound(w, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, task)
}

func (api *modelhubAPI) pauseDownload(w http.ResponseWriter, r *http.Request) {
	id := r.PathValue("downloadId")
	if !requireID(w, id) {
		return
	}
	if err := api.svc.PauseDownload(id); err != nil {
		writeError(w, http.StatusBadRequest, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, map[string]string{"status": "paused"})
}

func (api *modelhubAPI) resumeDownload(w http.ResponseWriter, r *http.Request) {
	id := r.PathValue("downloadId")
	if !requireID(w, id) {
		return
	}
	if err := api.svc.ResumeDownload(id); err != nil {
		writeError(w, http.StatusBadRequest, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, map[string]string{"status": "resumed"})
}

func (api *modelhubAPI) cancelDownload(w http.ResponseWriter, r *http.Request) {
	id := r.PathValue("downloadId")
	if !requireID(w, id) {
		return
	}
	if err := api.svc.CancelDownload(id); err != nil {
		writeError(w, http.StatusBadRequest, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, map[string]string{"status": "cancelled"})
}

func (api *modelhubAPI) verifyDownload(w http.ResponseWriter, r *http.Request) {
	id := r.PathValue("downloadId")
	if !requireID(w, id) {
		return
	}
	if err := api.svc.VerifyDownload(id); err != nil {
		writeError(w, http.StatusBadRequest, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, map[string]string{"status": "verified"})
}

func (api *modelhubAPI) removeInstallation(w http.ResponseWriter, r *http.Request) {
	id := r.PathValue("installationId")
	if !requireID(w, id) {
		return
	}
	if err := api.svc.RemoveInstallation(id); err != nil {
		writeError(w, http.StatusBadRequest, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, map[string]string{"status": "removed"})
}

func (api *modelhubAPI) hostsList(w http.ResponseWriter, r *http.Request) {
	hosts, err := api.svc.Hosts()
	if err != nil {
		writeError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, hosts)
}

func (api *modelhubAPI) pairHost(w http.ResponseWriter, r *http.Request) {
	var host Host
	if !decodeBody(w, r, &host) {
		return
	}
	if err := api.svc.PairHost(host); err != nil {
		writeError(w, http.StatusBadRequest, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, map[string]string{"status": "paired"})
}

func (api *modelhubAPI) refreshHost(w http.ResponseWriter, r *http.Request) {
	hostID := r.PathValue("hostId")
	if !requireID(w, hostID) {
		return
	}
	if err := api.svc.RefreshHost(hostID); err != nil {
		writeError(w, http.StatusBadRequest, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, map[string]string{"status": "refreshed"})
}

func (api *modelhubAPI) runtimesList(w http.ResponseWriter, r *http.Request) {
	runtimes, err := api.svc.Runtimes()
	if err != nil {
		writeError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, runtimes)
}

func (api *modelhubAPI) installRuntime(w http.ResponseWriter, r *http.Request) {
	runtimeID := r.PathValue("runtimeId")
	if !requireID(w, runtimeID) {
		return
	}
	if err := api.svc.InstallRuntime(runtimeID); err != nil {
		writeError(w, http.StatusBadRequest, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, map[string]string{"status": "installed"})
}

func (api *modelhubAPI) updateRuntime(w http.ResponseWriter, r *http.Request) {
	runtimeID := r.PathValue("runtimeId")
	if !requireID(w, runtimeID) {
		return
	}
	if err := api.svc.UpdateRuntime(runtimeID); err != nil {
		writeError(w, http.StatusBadRequest, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, map[string]string{"status": "updated"})
}

func (api *modelhubAPI) hostRuntimes(w http.ResponseWriter, r *http.Request) {
	hostID := r.PathValue("hostId")
	if !requireID(w, hostID) {
		return
	}
	runtimes, err := api.svc.HostRuntimes(hostID)
	if err != nil {
		notFound(w, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, runtimes)
}

func (api *modelhubAPI) loadModel(w http.ResponseWriter, r *http.Request) {
	modelID := r.PathValue("modelId")
	if !requireID(w, modelID) {
		return
	}
	if err := api.svc.LoadModel(modelID); err != nil {
		writeError(w, http.StatusBadRequest, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, map[string]string{"status": "loaded"})
}

func (api *modelhubAPI) unloadModel(w http.ResponseWriter, r *http.Request) {
	modelID := r.PathValue("modelId")
	if !requireID(w, modelID) {
		return
	}
	if err := api.svc.UnloadModel(modelID); err != nil {
		writeError(w, http.StatusBadRequest, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, map[string]string{"status": "unloaded"})
}

func (api *modelhubAPI) modelHealth(w http.ResponseWriter, r *http.Request) {
	modelID := r.PathValue("modelId")
	if !requireID(w, modelID) {
		return
	}
	health, err := api.svc.ModelHealth(modelID)
	if err != nil {
		notFound(w, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, health)
}

// testTypeFromPath extracts the capability test type from the last path
// segment of a /api/modelhub/models/{modelId}/tests/{testType} route.
func testTypeFromPath(r *http.Request) string {
	parts := strings.Split(r.URL.Path, "/")
	for i, p := range parts {
		if p == "tests" && i+1 < len(parts) {
			return parts[i+1]
		}
	}
	return ""
}

func (api *modelhubAPI) runCapabilityTest(w http.ResponseWriter, r *http.Request) {
	modelID := r.PathValue("modelId")
	testType := testTypeFromPath(r)
	if !requireID(w, modelID) || !requireID(w, testType) {
		return
	}
	result, err := api.svc.RunCapabilityTest(modelID, testType)
	if err != nil {
		notFound(w, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, result)
}

func (api *modelhubAPI) modelCapabilities(w http.ResponseWriter, r *http.Request) {
	modelID := r.PathValue("modelId")
	if !requireID(w, modelID) {
		return
	}
	caps, err := api.svc.ModelCapabilities(modelID)
	if err != nil {
		notFound(w, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, caps)
}

// ---------------------------------------------------------------------------
// Route registration (spec §12 endpoint list)
// ---------------------------------------------------------------------------

// Register wires all /api/modelhub/* routes to the given service.
func Register(mux *http.ServeMux, svc ModelHubService) {
	api := &modelhubAPI{svc: svc}
	mux.HandleFunc("GET /api/modelhub/sources", api.getSources)
	mux.HandleFunc("POST /api/modelhub/sources/{sourceId}/enable", api.setSourceEnabled)
	mux.HandleFunc("POST /api/modelhub/sources/{sourceId}/disable", api.setSourceDisabled)
	mux.HandleFunc("POST /api/modelhub/sources/{sourceId}/auth", api.setSourceAuth)
	mux.HandleFunc("POST /api/modelhub/sources/{sourceId}/refresh", api.refreshSource)
	mux.HandleFunc("POST /api/modelhub/search", api.search)
	mux.HandleFunc("GET /api/modelhub/models/{sourceId}/{repoId}", api.modelDetails)
	mux.HandleFunc("GET /api/modelhub/models/{sourceId}/{repoId}/files", api.modelFiles)
	mux.HandleFunc("POST /api/modelhub/resolve", api.resolve)
	mux.HandleFunc("POST /api/modelhub/downloads", api.startDownload)
	mux.HandleFunc("GET /api/modelhub/downloads", api.downloadTasksList)
	mux.HandleFunc("GET /api/modelhub/downloads/{downloadId}", api.downloadTask)
	mux.HandleFunc("POST /api/modelhub/downloads/{downloadId}/pause", api.pauseDownload)
	mux.HandleFunc("POST /api/modelhub/downloads/{downloadId}/resume", api.resumeDownload)
	mux.HandleFunc("POST /api/modelhub/downloads/{downloadId}/cancel", api.cancelDownload)
	mux.HandleFunc("POST /api/modelhub/downloads/{downloadId}/verify", api.verifyDownload)
	mux.HandleFunc("POST /api/modelhub/installations/{installationId}/remove", api.removeInstallation)
	mux.HandleFunc("GET /api/modelhub/hosts", api.hostsList)
	mux.HandleFunc("POST /api/modelhub/hosts/pair", api.pairHost)
	mux.HandleFunc("POST /api/modelhub/hosts/{hostId}/refresh", api.refreshHost)
	mux.HandleFunc("GET /api/modelhub/runtimes", api.runtimesList)
	mux.HandleFunc("POST /api/modelhub/runtimes/{runtimeId}/install", api.installRuntime)
	mux.HandleFunc("POST /api/modelhub/runtimes/{runtimeId}/update", api.updateRuntime)
	mux.HandleFunc("GET /api/modelhub/hosts/{hostId}/runtimes", api.hostRuntimes)
	mux.HandleFunc("POST /api/modelhub/models/{modelId}/load", api.loadModel)
	mux.HandleFunc("POST /api/modelhub/models/{modelId}/unload", api.unloadModel)
	mux.HandleFunc("GET /api/modelhub/models/{modelId}/health", api.modelHealth)
	mux.HandleFunc("POST /api/modelhub/models/{modelId}/tests/inference", api.runCapabilityTest)
	mux.HandleFunc("POST /api/modelhub/models/{modelId}/tests/tool-use", api.runCapabilityTest)
	mux.HandleFunc("POST /api/modelhub/models/{modelId}/tests/claude-messages", api.runCapabilityTest)
	mux.HandleFunc("POST /api/modelhub/models/{modelId}/tests/claude-code", api.runCapabilityTest)
	mux.HandleFunc("POST /api/modelhub/models/{modelId}/tests/opencode", api.runCapabilityTest)
	mux.HandleFunc("GET /api/modelhub/models/{modelId}/capabilities", api.modelCapabilities)
}
