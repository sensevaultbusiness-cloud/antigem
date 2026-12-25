package modelhubapi

import (
	"crypto/rand"
	"crypto/sha256"
	"encoding/hex"
	"encoding/json"
	"fmt"
	"io"
	"net/http"
	"net/url"
	"os"
	"path/filepath"
	"regexp"
	"runtime"
	"strings"
	"sync"
	"time"
)

// ---------------------------------------------------------------------------
// Real service: live official-API sources, resumable downloads, persisted state
// ---------------------------------------------------------------------------

// httpDoer performs HTTP exchanges (*http.Client satisfies it; tests inject a fake).
type httpDoer interface {
	Do(req *http.Request) (*http.Response, error)
}

// RealServiceConfig points the real service at the official APIs; every field is
// overridable so contract tests run against httptest servers instead of the network.
type RealServiceConfig struct {
	HomeDir       string
	HFAPI         string // default https://huggingface.co/api
	HFDownload    string // default https://huggingface.co
	ModelScopeAPI string // default https://modelscope.cn/openapi/v1
	GitHubAPI     string // default https://api.github.com
	HTTPClient    httpDoer
}

func (c *RealServiceConfig) fill() {
	if c.HomeDir == "" {
		dir, err := os.UserHomeDir()
		if err == nil {
			c.HomeDir = dir
		} else {
			c.HomeDir = "."
		}
	}
	if c.HFAPI == "" {
		c.HFAPI = "https://huggingface.co/api"
	}
	if c.HFDownload == "" {
		c.HFDownload = "https://huggingface.co"
	}
	if c.ModelScopeAPI == "" {
		c.ModelScopeAPI = "https://modelscope.cn/openapi/v1"
	}
	if c.GitHubAPI == "" {
		c.GitHubAPI = "https://api.github.com"
	}
	if c.HTTPClient == nil {
		c.HTTPClient = http.DefaultClient
	}
}

// realService is the production ModelHubService: sources are live official APIs,
// downloads are resumable .part transfers verified and promoted atomically, and
// every mutation persists under <home>/modelhub so state survives restarts.
type realService struct {
	cfg         RealServiceConfig
	mu          sync.Mutex
	tok         map[string]string        // source id -> token (in memory only, never echoed or persisted)
	enabled     map[string]bool          // source id -> enabled (persisted in sources.json)
	lastRefresh map[string]string        // source id -> RFC3339
	stop        map[string]chan struct{} // download id -> stop channel (pause/cancel)
}

// NewRealService builds the production service (spec §12 contract) rooted at [homeDir].
func NewRealService(homeDir string, cfg *RealServiceConfig) ModelHubService {
	c := RealServiceConfig{}
	if cfg != nil {
		c = *cfg
	}
	if homeDir != "" {
		c.HomeDir = homeDir
	}
	c.fill()
	s := &realService{
		cfg: c, tok: map[string]string{}, enabled: map[string]bool{}, lastRefresh: map[string]string{}, stop: map[string]chan struct{}{},
	}
	s.loadSources()
	return s
}

func (s *realService) dir() string         { return filepath.Join(s.cfg.HomeDir, "modelhub") }
func (s *realService) dlDir() string       { return filepath.Join(s.dir(), "downloads") }
func (s *realService) sourcesFile() string { return filepath.Join(s.dir(), "sources.json") }

// ---- persisted source state ----

func (s *realService) loadSources() {
	s.mu.Lock()
	defer s.mu.Unlock()
	b, err := os.ReadFile(s.sourcesFile())
	if err != nil {
		for id := range sourceCatalog {
			s.enabled[id] = true
		}
		return
	}
	var st struct {
		Enabled map[string]bool `json:"enabled"`
	}
	if json.Unmarshal(b, &st) != nil || len(st.Enabled) == 0 {
		for id := range sourceCatalog {
			s.enabled[id] = true
		}
		return
	}
	s.enabled = st.Enabled
}

func (s *realService) persistSourcesLocked() {
	_ = os.MkdirAll(s.dir(), 0o700)
	b, _ := json.Marshal(struct {
		Enabled map[string]bool `json:"enabled"`
	}{Enabled: s.enabled})
	_ = os.WriteFile(s.sourcesFile(), b, 0o600)
}

// sourceCatalog: the six official sources (spec Feature G §4.1–§4.6).
var sourceCatalog = map[string]string{
	"huggingface":     "Hugging Face Hub",
	"modelscope":      "ModelScope",
	"unsloth":         "Unsloth Model Catalog",
	"ollama":          "Ollama Library",
	"github-releases": "GitHub Releases",
	"user-added":      "User-added source",
}

func (s *realService) Sources() ([]SourceInfo, error) {
	s.mu.Lock()
	defer s.mu.Unlock()
	out := make([]SourceInfo, 0, len(sourceCatalog))
	for id, name := range sourceCatalog {
		out = append(out, SourceInfo{ID: id, Name: name, Enabled: s.enabled[id], LastRefresh: s.lastRefresh[id]})
	}
	return out, nil
}

func (s *realService) SetSourceEnabled(id string, enabled bool) error {
	s.mu.Lock()
	defer s.mu.Unlock()
	s.enabled[id] = enabled
	s.persistSourcesLocked()
	return nil
}

func (s *realService) SetSourceDisabled(id string) error { return s.SetSourceEnabled(id, false) }

func (s *realService) SetSourceAuth(id string, creds SourceCredentials) error {
	s.mu.Lock()
	defer s.mu.Unlock()
	s.tok[id] = creds.Token
	return nil
}

func (s *realService) RefreshSource(id string) error {
	s.mu.Lock()
	defer s.mu.Unlock()
	s.lastRefresh[id] = time.Now().UTC().Format(time.RFC3339)
	return nil
}

// ---- HTTP helpers ----

func (s *realService) getJSON(rawURL string, out any) (int, http.Header, error) {
	req, err := http.NewRequest(http.MethodGet, rawURL, nil)
	if err != nil {
		return 0, nil, err
	}
	req.Header.Set("Accept", "application/json")
	resp, err := s.cfg.HTTPClient.Do(req)
	if err != nil {
		return 0, nil, err
	}
	defer resp.Body.Close()
	body, err := io.ReadAll(resp.Body)
	if err != nil {
		return resp.StatusCode, resp.Header, err
	}
	if out != nil && resp.StatusCode >= 200 && resp.StatusCode < 300 {
		if err := json.Unmarshal(body, out); err != nil {
			return resp.StatusCode, resp.Header, fmt.Errorf("bad JSON from %s: %w", rawURL, err)
		}
	}
	return resp.StatusCode, resp.Header, nil
}

// nextHFPage extracts the cursor from a Link header (rel="next"), the Hub's documented pagination.
func nextHFPage(h http.Header) string {
	link := h.Get("Link")
	if link == "" {
		return ""
	}
	m := regexp.MustCompile(`<([^>]*cursor=[^>]*)>;\s*rel="next"`).FindStringSubmatch(link)
	if m == nil {
		return ""
	}
	raw := m[1]
	if i := strings.LastIndex(raw, "cursor="); i >= 0 {
		if dec, err := url.QueryUnescape(raw[i+len("cursor="):]); err == nil {
			return dec
		}
	}
	return ""
}

// hfSearch runs one search page of the Hub API (page N walks N−1 cursors first).
func (s *realService) hfSearch(query, author, sort string, pageSize, page int) ([]map[string]any, error) {
	cursor := ""
	hops := page
	if hops < 1 {
		hops = 1
	}
	if hops > 50 {
		hops = 50
	}
	for i := 0; i < hops; i++ {
		q := url.Values{}
		q.Set("limit", fmt.Sprintf("%d", clampInt(pageSize, 1, 100)))
		q.Set("full", "false")
		if query != "" {
			q.Set("search", query)
		}
		if author != "" {
			q.Set("author", author)
		}
		if sort == "downloads" || sort == "likes" || sort == "lastModified" {
			q.Set("sort", sort)
			q.Set("direction", "-1")
		}
		if cursor != "" {
			q.Set("cursor", cursor)
		}
		var out []map[string]any
		status, hdr, err := s.getJSON(s.cfg.HFAPI+"/models?"+q.Encode(), &out)
		if err != nil {
			return nil, err
		}
		if status != 200 {
			return nil, fmt.Errorf("hugging face search: HTTP %d", status)
		}
		if i == hops-1 {
			return out, nil
		}
		cursor = nextHFPage(hdr)
		if cursor == "" {
			return []map[string]any{}, nil
		}
	}
	return []map[string]any{}, nil
}

func clampInt(v, lo, hi int) int {
	if v < lo {
		return lo
	}
	if v > hi {
		return hi
	}
	return v
}

func mstr(m map[string]any, k string) string {
	if v, ok := m[k].(string); ok {
		return v
	}
	return ""
}

func mnum(m map[string]any, k string) int64 {
	switch v := m[k].(type) {
	case float64:
		return int64(v)
	case int64:
		return v
	case int:
		return int64(v)
	}
	return 0
}

func mbool(m map[string]any, k string) bool {
	if v, ok := m[k].(bool); ok {
		return v
	}
	// gated can also arrive as "manual"/"auto"
	return mstr(m, k) != ""
}

// hfTags extracts license:<id> from a Hub record's tags.
func hfLicense(m map[string]any) string {
	tags, _ := m["tags"].([]any)
	for _, t := range tags {
		if s, ok := t.(string); ok && strings.HasPrefix(s, "license:") {
			return strings.TrimPrefix(s, "license:")
		}
	}
	return ""
}

// ---- ModelHubService: search and details ----

func (s *realService) Search(query string, sources []string, filters map[string]any, sort string, page int) ([]ModelSummary, []SourceError, error) {
	if page < 1 {
		page = 1
	}
	want := map[string]bool{}
	if len(sources) == 0 {
		for id := range sourceCatalog {
			want[id] = true
		}
	} else {
		for _, id := range sources {
			want[id] = true
		}
	}
	pageSize := 20
	if v, ok := filters["pageSize"].(float64); ok && v > 0 {
		pageSize = int(v)
	}
	var out []ModelSummary
	var errs []SourceError
	s.mu.Lock()
	enabled := map[string]bool{}
	for k, v := range s.enabled {
		enabled[k] = v
	}
	tok := map[string]string{}
	for k, v := range s.tok {
		tok[k] = v
	}
	s.mu.Unlock()

	addErr := func(id, msg string) {
		errs = append(errs, SourceError{SourceID: id, Message: msg})
	}

	if want["huggingface"] && enabled["huggingface"] {
		items, err := s.hfSearch(query, "", sort, pageSize, page)
		if err != nil {
			addErr("huggingface", err.Error())
		} else {
			for _, m := range items {
				id := mstr(m, "id")
				if id == "" {
					continue
				}
				out = append(out, ModelSummary{ID: id, Name: id, Runtime: "llamacpp", Artifact: "GGUF or safetensors from the Hub API", Host: "local", Installed: false})
			}
		}
	}
	if want["unsloth"] && enabled["unsloth"] {
		items, err := s.hfSearch(query, "unsloth", sort, pageSize, page)
		if err != nil {
			addErr("unsloth", err.Error())
		} else {
			for _, m := range items {
				id := mstr(m, "id")
				if id == "" {
					continue
				}
				out = append(out, ModelSummary{ID: id, Name: id, Runtime: "llamacpp", Artifact: "Unsloth GGUF conversions (Hub API, author: unsloth)", Host: "local", Installed: false})
			}
		}
	}
	if want["modelscope"] && enabled["modelscope"] {
		q := url.Values{}
		q.Set("page_size", fmt.Sprintf("%d", clampInt(pageSize, 1, 50)))
		q.Set("page_number", fmt.Sprintf("%d", page))
		if query != "" {
			q.Set("search", query)
		}
		var msResp struct {
			Data struct {
				Models []map[string]any `json:"models"`
			} `json:"data"`
		}
		status, _, err := s.getJSON(s.cfg.ModelScopeAPI+"/models?"+q.Encode(), &msResp)
		if err != nil {
			addErr("modelscope", err.Error())
		} else if status != 200 {
			addErr("modelscope", fmt.Sprintf("modelscope search: HTTP %d", status))
		} else {
			for _, m := range msResp.Data.Models {
				id := mstr(m, "id")
				if id == "" {
					continue
				}
				out = append(out, ModelSummary{ID: id, Name: mstr(m, "display_name"), Runtime: "vllm", Artifact: "safetensors from the ModelScope OpenAPI", Host: "workstation", Installed: false})
			}
		}
	}
	_ = tok // tokens are sent by callers that need auth-gated sources; none of the public search paths above require one
	if want["ollama"] && enabled["ollama"] {
		if ok, _ := regexp.MatchString(`^[a-z0-9][a-z0-9._-]*(/[a-z0-9][a-z0-9._-]*)?$`, strings.ToLower(strings.TrimSpace(query))); query != "" && ok {
			id := strings.ToLower(strings.TrimSpace(query))
			out = append(out, ModelSummary{ID: id, Name: id, Runtime: "ollama", Artifact: "Ollama package (identifier; a connected host enumerates its files)", Host: "local", Installed: false})
		} else {
			addErr("ollama", "Ollama has no documented public search API: give an exact model identifier (e.g. llama3.2)")
		}
	}
	if want["github-releases"] && enabled["github-releases"] {
		if ok, _ := regexp.MatchString(`^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$`, query); ok {
			if rel, err := s.latestRelease(query); err != nil {
				addErr("github-releases", err.Error())
			} else {
				out = append(out, ModelSummary{ID: query, Name: query, Runtime: "publisher", Artifact: "release assets of " + mstr(rel, "tag_name"), Host: "local", Installed: false})
			}
		} else {
			addErr("github-releases", "GitHub Releases discovery needs an exact owner/repository")
		}
	}
	if want["user-added"] && enabled["user-added"] {
		addErr("user-added", "user sources are added by URL import, not search")
	}
	return out, errs, nil
}

func (s *realService) latestRelease(repoID string) (map[string]any, error) {
	var rels []map[string]any
	status, _, err := s.getJSON(s.cfg.GitHubAPI+"/repos/"+repoID+"/releases?per_page=1", &rels)
	if err != nil {
		return nil, err
	}
	if status == 404 {
		return nil, fmt.Errorf("no repository %s", repoID)
	}
	if status != 200 {
		return nil, fmt.Errorf("github releases: HTTP %d", status)
	}
	if len(rels) == 0 {
		return nil, fmt.Errorf("repository %s has no releases", repoID)
	}
	return rels[0], nil
}

func (s *realService) hfDetails(repoID string) (map[string]any, error) {
	var m map[string]any
	status, _, err := s.getJSON(s.cfg.HFAPI+"/models/"+repoID, &m)
	if err != nil {
		return nil, err
	}
	if status == 404 {
		return nil, nil
	}
	if status != 200 {
		return nil, fmt.Errorf("hugging face details: HTTP %d", status)
	}
	return m, nil
}

func (s *realService) ModelDetails(sourceID, repoID string) (*ModelDetails, error) {
	switch sourceID {
	case "huggingface", "unsloth":
		m, err := s.hfDetails(repoID)
		if err != nil {
			return nil, err
		}
		if m == nil {
			return nil, errNotFound(repoID)
		}
		return &ModelDetails{
			ID: repoID, Name: repoID, Runtime: "llamacpp", Host: "local",
			Revision: mstr(m, "sha"), License: hfLicense(m),
			Files: []string{mstr(m, "id")},
		}, nil
	case "modelscope":
		var resp struct {
			Data map[string]any `json:"data"`
		}
		status, _, err := s.getJSON(s.cfg.ModelScopeAPI+"/models/"+repoID, &resp)
		if err != nil {
			return nil, err
		}
		if status == 404 {
			return nil, errNotFound(repoID)
		}
		if status != 200 {
			return nil, fmt.Errorf("modelscope details: HTTP %d", status)
		}
		return &ModelDetails{ID: repoID, Name: mstr(resp.Data, "display_name"), Runtime: "vllm", Host: "workstation", Revision: mstr(resp.Data, "sha"), License: mstr(resp.Data, "license")}, nil
	case "github-releases":
		rel, err := s.latestRelease(repoID)
		if err != nil {
			return nil, err
		}
		return &ModelDetails{ID: repoID, Name: repoID, Runtime: "publisher", Host: "local", Revision: mstr(rel, "tag_name"), License: "unknown (publisher releases)"}, nil
	case "ollama":
		return &ModelDetails{ID: repoID, Name: repoID, Runtime: "ollama", Host: "local", License: "unknown (Ollama package; a connected host enumerates files)"}, nil
	}
	return nil, errNotFound(sourceID + "/" + repoID)
}

func (s *realService) hfTree(repoID, rev string) ([]map[string]any, error) {
	if rev == "" {
		rev = "main"
	}
	var out []map[string]any
	status, _, err := s.getJSON(s.cfg.HFAPI+"/models/"+repoID+"/tree/"+rev+"?recursive=true", &out)
	if err != nil {
		return nil, err
	}
	if status == 404 {
		return nil, errNotFound(repoID + "@" + rev)
	}
	if status != 200 {
		return nil, fmt.Errorf("hugging face tree: HTTP %d", status)
	}
	return out, nil
}

func (s *realService) ModelFiles(sourceID, repoID, revision string) ([]FileInfo, error) {
	switch sourceID {
	case "huggingface", "unsloth":
		if revision == "" {
			if m, err := s.hfDetails(repoID); err != nil {
				return nil, err
			} else if m != nil {
				revision = mstr(m, "sha")
			}
		}
		tree, err := s.hfTree(repoID, revision)
		if err != nil {
			return nil, err
		}
		out := make([]FileInfo, 0, len(tree))
		for _, e := range tree {
			if mstr(e, "type") != "file" {
				continue
			}
			fi := FileInfo{RepoID: repoID, FilePath: mstr(e, "path"), FileFormat: formatOf(mstr(e, "path")), SizeBytes: mnum(e, "size")}
			if lfs, ok := e["lfs"].(map[string]any); ok {
				fi.Checksum = mstr(lfs, "oid")
				if sz := mnum(lfs, "size"); sz > 0 {
					fi.SizeBytes = sz
				}
			}
			out = append(out, fi)
		}
		return out, nil
	case "github-releases":
		rel, err := s.latestRelease(repoID)
		if err != nil {
			return nil, err
		}
		assets, _ := rel["assets"].([]any)
		out := make([]FileInfo, 0, len(assets))
		for _, a := range assets {
			am, _ := a.(map[string]any)
			fi := FileInfo{RepoID: repoID, FilePath: mstr(am, "name"), FileFormat: formatOf(mstr(am, "name")), SizeBytes: mnum(am, "size")}
			if d := mstr(am, "digest"); strings.HasPrefix(d, "sha256:") {
				fi.Checksum = strings.TrimPrefix(d, "sha256:")
			}
			out = append(out, fi)
		}
		return out, nil
	case "modelscope":
		return nil, fmt.Errorf("ModelScope file listing is not available through the documented OpenAPI; open the model page for files")
	case "ollama":
		return nil, fmt.Errorf("Ollama package files are enumerated by a connected Ollama host (/api/show), not by a public API")
	}
	return nil, errNotFound(sourceID)
}

func formatOf(path string) string {
	switch {
	case strings.HasSuffix(path, ".gguf"):
		return "GGUF"
	case strings.HasSuffix(path, ".safetensors"):
		return "safetensors"
	case strings.HasSuffix(path, ".litertlm"):
		return "litertlm"
	case strings.HasSuffix(path, ".onnx"):
		return "ONNX"
	case strings.HasSuffix(path, ".tar") || strings.HasSuffix(path, ".tar.gz") || strings.HasSuffix(path, ".tgz") || strings.HasSuffix(path, ".zip"):
		return "archive"
	}
	return "other"
}

func (s *realService) ResolveArtifact(sourceID, repoID, filePath, revision string) (*ArtifactManifest, error) {
	switch sourceID {
	case "huggingface", "unsloth":
		if revision == "" {
			if m, err := s.hfDetails(repoID); err != nil {
				return nil, err
			} else if m != nil {
				revision = mstr(m, "sha")
			}
		}
		files, err := s.ModelFiles(sourceID, repoID, revision)
		if err != nil {
			return nil, err
		}
		for _, f := range files {
			if f.FilePath == filePath {
				return &ArtifactManifest{RepoID: repoID, FilePath: filePath, Revision: revision, Files: []FileInfo{f}, TotalBytes: f.SizeBytes}, nil
			}
		}
		return nil, errNotFound(filePath)
	case "github-releases":
		files, err := s.ModelFiles(sourceID, repoID, revision)
		if err != nil {
			return nil, err
		}
		for _, f := range files {
			if f.FilePath == filePath {
				return &ArtifactManifest{RepoID: repoID, FilePath: filePath, Revision: revision, Files: []FileInfo{f}, TotalBytes: f.SizeBytes}, nil
			}
		}
		return nil, errNotFound(filePath)
	}
	return nil, fmt.Errorf("source %s does not resolve artifact URLs; see its connector limitation", sourceID)
}

// ---- downloads: resumable, verified, atomic, persisted (spec Feature G §9) ----

func (s *realService) taskDir(id string) string { return filepath.Join(s.dlDir(), id) }

func (s *realService) readTask(id string) (*DownloadTaskInfo, error) {
	b, err := os.ReadFile(filepath.Join(s.taskDir(id), "task.json"))
	if err != nil {
		return nil, errNotFound(id)
	}
	var t DownloadTaskInfo
	if json.Unmarshal(b, &t) != nil {
		return nil, errNotFound(id)
	}
	return &t, nil
}

// writeTask persists a task record atomically (temp file + rename): the API reads
// task.json while download goroutines update it, and a torn read would make a
// task vanish from a listing mid-update.
func (s *realService) writeTask(t *DownloadTaskInfo) error {
	if err := os.MkdirAll(s.taskDir(t.ID), 0o700); err != nil {
		return err
	}
	b, err := json.Marshal(t)
	if err != nil {
		return err
	}
	final := filepath.Join(s.taskDir(t.ID), "task.json")
	tmp := final + ".tmp"
	if err := os.WriteFile(tmp, b, 0o600); err != nil {
		return err
	}
	return os.Rename(tmp, final)
}

func (s *realService) resolveURL(sourceID, repoID, filePath, revision string) (string, string, int64, error) {
	switch sourceID {
	case "huggingface", "unsloth":
		if revision == "" {
			if m, err := s.hfDetails(repoID); err != nil {
				return "", "", 0, err
			} else if m != nil {
				revision = mstr(m, "sha")
			}
		}
		files, err := s.ModelFiles(sourceID, repoID, revision)
		if err != nil {
			return "", "", 0, err
		}
		for _, f := range files {
			if f.FilePath == filePath {
				u := fmt.Sprintf("%s/%s/resolve/%s/%s", s.cfg.HFDownload, repoID, revOr(revision), url.PathEscape(filePath))
				return u, f.Checksum, f.SizeBytes, nil
			}
		}
		return "", "", 0, errNotFound(filePath)
	case "github-releases":
		files, err := s.ModelFiles(sourceID, repoID, revision)
		if err != nil {
			return "", "", 0, err
		}
		for _, f := range files {
			if f.FilePath == filePath {
				u := fmt.Sprintf("%s/repos/%s/releases/download/%s/%s", s.cfg.GitHubAPI, repoID, revOr(revision), url.PathEscape(filePath))
				return u, f.Checksum, f.SizeBytes, nil
			}
		}
		return "", "", 0, errNotFound(filePath)
	}
	return "", "", 0, fmt.Errorf("source %s does not resolve artifact URLs", sourceID)
}

func revOr(rev string) string {
	if rev == "" {
		return "main"
	}
	return rev
}

func newTaskID() string {
	b := make([]byte, 8)
	_, _ = rand.Read(b)
	return hex.EncodeToString(b)
}

func (s *realService) StartDownload(sourceID, repoID, filePath, revision string) (*DownloadInfo, error) {
	u, checksum, size, err := s.resolveURL(sourceID, repoID, filePath, revision)
	if err != nil {
		return nil, err
	}
	id := newTaskID()
	t := &DownloadTaskInfo{
		ID: id, ModelID: repoID, FilePath: filePath, Status: "running",
		TotalBytes: size, URL: u, Revision: revision,
		DestinationPath: filepath.Join(s.taskDir(id), filePath),
	}
	if err := s.writeTask(t); err != nil {
		return nil, err
	}
	stop := make(chan struct{})
	s.mu.Lock()
	s.stop[id] = stop
	s.mu.Unlock()
	go s.runDownload(t, checksum, stop)
	return &DownloadInfo{ModelID: repoID, URL: u, SizeBytes: size, Checksum: checksum}, nil
}

func (s *realService) runDownload(t *DownloadTaskInfo, expected string, stop chan struct{}) {
	defer func() {
		s.mu.Lock()
		delete(s.stop, t.ID)
		s.mu.Unlock()
	}()
	partPath := t.DestinationPath + ".part"
	_ = os.MkdirAll(filepath.Dir(partPath), 0o700)
	// resume from an existing .part when the server answers 206
	offset := int64(0)
	if fi, err := os.Stat(partPath); err == nil && fi.Size() > 0 {
		offset = fi.Size()
	}
	req, err := http.NewRequest(http.MethodGet, t.URL, nil)
	if err != nil {
		s.failTask(t, err)
		return
	}
	if offset > 0 {
		req.Header.Set("Range", fmt.Sprintf("bytes=%d-", offset))
	}
	resp, err := s.cfg.HTTPClient.Do(req)
	if err != nil {
		s.failTask(t, err)
		return
	}
	defer resp.Body.Close()
	appendMode := resp.StatusCode == http.StatusPartialContent && offset > 0
	if !appendMode {
		offset = 0
		if err := os.Remove(partPath); err != nil && !os.IsNotExist(err) {
			s.failTask(t, err)
			return
		}
		if resp.StatusCode < 200 || resp.StatusCode >= 300 {
			s.failTask(t, fmt.Errorf("download: HTTP %d", resp.StatusCode))
			return
		}
	}
	flags := os.O_CREATE | os.O_WRONLY
	if appendMode {
		flags |= os.O_APPEND
	} else {
		flags |= os.O_TRUNC
	}
	f, err := os.OpenFile(partPath, flags, 0o600)
	if err != nil {
		s.failTask(t, err)
		return
	}
	buf := make([]byte, 64*1024)
	done := offset
	stopNow := false
	for {
		select {
		case <-stop:
			stopNow = true
		default:
		}
		if stopNow {
			break
		}
		n, rerr := resp.Body.Read(buf)
		if n > 0 {
			if _, werr := f.Write(buf[:n]); werr != nil {
				f.Close()
				s.failTask(t, werr)
				return
			}
			done += int64(n)
			t.DownloadedBytes = done
			_ = s.writeTask(t) // progress persists (spec §9.9)
		}
		if rerr != nil {
			if rerr != io.EOF {
				f.Close()
				s.failTask(t, rerr)
				return
			}
			break
		}
	}
	if err := f.Close(); err != nil {
		s.failTask(t, err)
		return
	}
	if stopNow {
		t.Status = "paused"
		_ = s.writeTask(t)
		return
	}
	// verify the digest the source published (spec §9.11)
	got, err := sha256File(partPath)
	if err != nil {
		s.failTask(t, err)
		return
	}
	if expected != "" && got != expected {
		t.Status = "failed"
		_ = s.writeTask(t)
		return
	}
	// atomic promote (spec §9.13)
	if err := os.MkdirAll(filepath.Dir(t.DestinationPath), 0o700); err != nil {
		s.failTask(t, err)
		return
	}
	if err := os.Rename(partPath, t.DestinationPath); err != nil {
		s.failTask(t, err)
		return
	}
	t.Status = "completed"
	t.DownloadedBytes = done
	_ = s.writeTask(t)
}

func (s *realService) failTask(t *DownloadTaskInfo, err error) {
	t.Status = "failed: " + err.Error()
	_ = s.writeTask(t)
}

func sha256File(path string) (string, error) {
	f, err := os.Open(path)
	if err != nil {
		return "", err
	}
	defer f.Close()
	h := sha256.New()
	if _, err := io.Copy(h, f); err != nil {
		return "", err
	}
	return hex.EncodeToString(h.Sum(nil)), nil
}

func (s *realService) DownloadTasks() ([]DownloadTaskInfo, error) {
	entries, err := os.ReadDir(s.dlDir())
	if err != nil {
		if os.IsNotExist(err) {
			return nil, nil
		}
		return nil, err
	}
	var out []DownloadTaskInfo
	for _, e := range entries {
		t, err := s.readTask(e.Name())
		if err == nil {
			out = append(out, *t)
		}
	}
	return out, nil
}

func (s *realService) DownloadTask(id string) (*DownloadTaskInfo, error) { return s.readTask(id) }

func (s *realService) PauseDownload(id string) error {
	s.mu.Lock()
	ch, ok := s.stop[id]
	s.mu.Unlock()
	if !ok {
		return fmt.Errorf("download %s is not running", id)
	}
	close(ch)
	return nil
}

func (s *realService) ResumeDownload(id string) error {
	t, err := s.readTask(id)
	if err != nil {
		return err
	}
	if t.Status != "paused" && t.Status != "failed" && t.Status != "running" {
		return fmt.Errorf("download %s is %s, not resumable", id, t.Status)
	}
	checksum := ""
	// re-resolve the expected checksum from the source manifest
	if m, err := s.ResolveArtifact(sourceOfModel(t), t.ModelID, t.FilePath, t.Revision); err == nil && len(m.Files) == 1 {
		checksum = m.Files[0].Checksum
	}
	t.Status = "running"
	_ = s.writeTask(t)
	stop := make(chan struct{})
	s.mu.Lock()
	s.stop[id] = stop
	s.mu.Unlock()
	go s.runDownload(t, checksum, stop)
	return nil
}

func sourceOfModel(t *DownloadTaskInfo) string {
	if strings.Contains(t.URL, "/resolve/") {
		return "huggingface"
	}
	if strings.Contains(t.URL, "/releases/download/") {
		return "github-releases"
	}
	return "user-added"
}

func (s *realService) CancelDownload(id string) error {
	s.mu.Lock()
	ch, running := s.stop[id]
	s.mu.Unlock()
	if running {
		close(ch)
	}
	t, err := s.readTask(id)
	if err != nil {
		return err
	}
	t.Status = "canceled"
	_ = s.writeTask(t)
	_ = os.RemoveAll(s.taskDir(id))
	return nil
}

func (s *realService) VerifyDownload(id string) error {
	t, err := s.readTask(id)
	if err != nil {
		return err
	}
	got, err := sha256File(t.DestinationPath)
	if err != nil {
		return err
	}
	if m, err := s.ResolveArtifact(sourceOfModel(t), t.ModelID, t.FilePath, t.Revision); err == nil && len(m.Files) == 1 && m.Files[0].Checksum != "" {
		if got != m.Files[0].Checksum {
			return fmt.Errorf("checksum mismatch for %s", t.FilePath)
		}
	}
	return nil
}

func (s *realService) RemoveInstallation(id string) error {
	return os.RemoveAll(filepath.Join(s.dir(), "installations", id))
}

// ---- hosts and runtimes ----

func (s *realService) Hosts() ([]Host, error) {
	return []Host{
		{ID: "local", Kind: "local", Label: "This device (bridge host, " + runtime.GOOS + "/" + runtime.GOARCH + ")"},
	}, nil
}

// PairHost is honestly unimplemented: no unauthenticated remote inference port is ever opened
// (spec §10.3, §14). Pairing requires its own authenticated transport design.
func (s *realService) PairHost(host Host) error {
	return fmt.Errorf("remote host pairing is not implemented in this build: no unauthenticated inference port is exposed")
}

func (s *realService) RefreshHost(id string) error {
	if id != "local" {
		return errNotFound(id)
	}
	return nil
}

func (s *realService) Runtimes() ([]Runtime, error) {
	return []Runtime{
		{ID: "llamacpp", Kind: "local", Label: "llama.cpp (GGUF runtime)"},
		{ID: "ollama", Kind: "local", Label: "Ollama connector (package runtime)"},
		{ID: "vllm", Kind: "server", Label: "vLLM (Linux GPU host)"},
		{ID: "sglang", Kind: "server", Label: "SGLang (optional Linux GPU host)"},
		{ID: "mlx-lm", Kind: "local", Label: "MLX-LM (Apple Silicon host)"},
		{ID: "litertlm", Kind: "local", Label: "LiteRT-LM (existing AntiGem runtime)"},
	}, nil
}

// InstallRuntime/UpdateRuntime fail honestly instead of pretending (spec §15.1:
// report the limitation, never fabricate a successful result).
func (s *realService) InstallRuntime(id string) error {
	return fmt.Errorf("runtime installation for %s is not implemented on this host yet", id)
}

func (s *realService) UpdateRuntime(id string) error {
	return fmt.Errorf("runtime updates for %s are not implemented on this host yet", id)
}

func (s *realService) HostRuntimes(hostID string) ([]Runtime, error) {
	if hostID != "local" {
		return nil, errNotFound(hostID)
	}
	return s.Runtimes()
}

// ---- models and capability tests: honest states, never fabricated passes ----

func (s *realService) LoadModel(modelID string) error {
	return fmt.Errorf("no runtime is attached in this build: model %s cannot be loaded", modelID)
}

func (s *realService) UnloadModel(modelID string) error {
	return fmt.Errorf("no runtime is attached in this build: model %s is not loaded", modelID)
}

func (s *realService) ModelHealth(modelID string) (*ModelHealth, error) {
	return nil, fmt.Errorf("no runtime is attached in this build: model %s health is unknown", modelID)
}

func (s *realService) RunCapabilityTest(modelID, testType string) (*CapabilityTestResult, error) {
	// honest: never a fabricated pass (spec §0.9, §G-H.5)
	return &CapabilityTestResult{ModelID: modelID, TestType: testType, Passed: false, Detail: "not executed: no runtime is attached in this build"}, nil
}

func (s *realService) ModelCapabilities(modelID string) (*ModelCapabilities, error) {
	return &ModelCapabilities{ModelID: modelID, ToolCalling: "unknown", StructuredOutput: "unknown", Vision: "unknown", Audio: "unknown", Thinking: "unknown"}, nil
}
