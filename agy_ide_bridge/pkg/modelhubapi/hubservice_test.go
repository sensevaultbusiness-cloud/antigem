package modelhubapi

import (
	"bytes"
	"crypto/sha256"
	"encoding/hex"
	"fmt"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"strings"
	"testing"
	"time"
)

// Recorded official-API payloads (the same captures the Kotlin connector tests replay).

const hfSearchPayload = `[{"_id":"6b10d7da","id":"Qwen/Qwen4-35B-A3B","author":"Qwen","gated":false,"likes":11607,"sha":"c93e56b8","downloads":516189,"tags":["license:apache-2.0"],"pipeline_tag":"image-text-to-text"},
 {"_id":"6b11d7db","id":"unsloth/Qwen4-35B-A3B-GGUF","author":"unsloth","gated":false,"likes":4764,"sha":"aa93e56b","downloads":43338531,"tags":["gguf","license:apache-2.0"],"pipeline_tag":"text-generation"},
 {"_id":"6b12d7dc","id":"AtomicChat/Qwen4-35B-A3B-Uncensored-GGUF","author":"AtomicChat","gated":false,"likes":4916,"sha":"bb93e56b","downloads":18367321,"tags":["gguf"],"pipeline_tag":"text-generation"}]`

const hfSearchPage2 = `[{"_id":"6b13d7dd","id":"Qwen/Qwen4-72B","author":"Qwen","gated":false,"likes":900,"sha":"dd93e56b","downloads":1000,"tags":["license:apache-2.0"],"pipeline_tag":"text-generation"}]`

const hfDetailsPayload = `{"_id":"66f465575","id":"unsloth/Llama-3.2-1B-Instruct-GGUF","private":false,"pipeline_tag":"text-generation","tags":["transformers","gguf","license:llama3.2"],"sha":"rev123","gated":false,"modelId":"unsloth/Llama-3.2-1B-Instruct-GGUF","author":"unsloth"}`

// hfTreeWithChecksum serves the tree with [oid] as tiny.gguf's published LFS sha256.
func hfTreeWithChecksum(oid string) string {
	return fmt.Sprintf(`[{"type":"file","oid":"968ce64e","size":3488,"path":".gitattributes"},
 {"type":"file","oid":"e1aba9d5","size":4096,"lfs":{"oid":"%s","size":4096,"pointerSize":135},"path":"tiny.gguf"}]`, oid)
}

const msSearchPayload = `{"success":true,"data":{"models":[{"id":"LLM-Research/Meta-Llama-3.1-8B-Instruct","display_name":"Meta-Llama-3.1-8B-Instruct","downloads":594643,"likes":175,"license":"llama3.1","tasks":["text-generation"],"params":8030261248,"file_size":32132582371}],"page_number":1,"page_size":50,"total_count":18313}}`

const ghReleasesPayload = `[{"tag_name":"b13706","published_at":"2026-12-24T22:34:34Z","assets":[{"name":"llama-b13706-bin-ubuntu-x64.tar.gz","size":594379645,"digest":"sha256:70f7cc84fed5b2ae2e459dac0d16cb2bc5cf2670a106bcda23d685f9ec06f0a3","state":"uploaded"}]}]`

// newRealForTest builds a real service over fake official APIs rooted at httptest servers.
// A nil handler means "the source is unreachable": its endpoint points at a refused local port
// so tests never touch the real network.
func newRealForTest(t *testing.T, hf http.HandlerFunc, ms http.HandlerFunc, gh http.HandlerFunc) (ModelHubService, *RealServiceConfig) {
	t.Helper()
	unreachable := "http://127.0.0.1:1"
	cfg := &RealServiceConfig{HFAPI: unreachable, HFDownload: unreachable, ModelScopeAPI: unreachable, GitHubAPI: unreachable}
	if hf != nil {
		srv := httptest.NewServer(hf)
		t.Cleanup(srv.Close)
		cfg.HFAPI = srv.URL + "/api"
		cfg.HFDownload = srv.URL
	}
	if ms != nil {
		srv := httptest.NewServer(ms)
		t.Cleanup(srv.Close)
		cfg.ModelScopeAPI = srv.URL + "/openapi/v1"
	}
	if gh != nil {
		srv := httptest.NewServer(gh)
		t.Cleanup(srv.Close)
		cfg.GitHubAPI = srv.URL
	}
	cfg.HomeDir = t.TempDir()
	return NewRealService("", cfg), cfg
}

func TestRealServiceSourcesPersist(t *testing.T) {
	svc, cfg := newRealForTest(t, nil, nil, nil)
	srcs, err := svc.Sources()
	if err != nil {
		t.Fatal(err)
	}
	if len(srcs) != 6 {
		t.Fatalf("sources = %d, want 6", len(srcs))
	}
	if err := svc.SetSourceDisabled("ollama"); err != nil {
		t.Fatal(err)
	}
	// a restart (a new service over the same home) reloads the persisted state
	svc2 := NewRealService(cfg.HomeDir, nil)
	srcs2, _ := svc2.Sources()
	for _, s := range srcs2 {
		if s.ID == "ollama" && s.Enabled {
			t.Error("disabled source must stay disabled across a restart")
		}
	}
}

func TestRealServiceSearchHFAndModelScope(t *testing.T) {
	svc, _ := newRealForTest(t,
		func(w http.ResponseWriter, r *http.Request) {
			if r.URL.Query().Get("cursor") != "" {
				w.Header().Set("Link", "")
				_, _ = w.Write([]byte(hfSearchPage2))
				return
			}
			w.Header().Set("Link", `<`+strings.SplitN(r.URL.String(), "?", 2)[0]+`?search=qwen&limit=3&cursor=PAGE2>; rel="next"`)
			_, _ = w.Write([]byte(hfSearchPayload))
		},
		func(w http.ResponseWriter, r *http.Request) {
			if got := r.URL.Query().Get("page_size"); got == "" || got == "0" || len(got) > 2 {
				t.Errorf("page_size must respect the documented maximum of 50, got %q", got)
			}
			if r.URL.Query().Get("page_number") != "1" {
				t.Errorf("page_number = %q, want 1", r.URL.Query().Get("page_number"))
			}
			_, _ = w.Write([]byte(msSearchPayload))
		},
		nil,
	)
	res, errs, err := svc.Search("qwen", []string{"huggingface", "modelscope"}, map[string]any{"pageSize": float64(3)}, "", 1)
	if err != nil {
		t.Fatal(err)
	}
	if len(errs) != 0 {
		t.Fatalf("unexpected source errors: %+v", errs)
	}
	var hfCount, msCount int
	for _, r := range res {
		if r.ID == "LLM-Research/Meta-Llama-3.1-8B-Instruct" {
			msCount++
			continue
		}
		hfCount++
	}
	if hfCount != 3 || msCount != 1 {
		t.Fatalf("hf=%d ms=%d, want hf=3 ms=1 (all=%+v)", hfCount, msCount, res)
	}
	// page 2 walks the Link cursor: a different page of results
	res2, _, _ := svc.Search("qwen", []string{"huggingface"}, map[string]any{"pageSize": float64(1)}, "", 2)
	if len(res2) != 1 || res2[0].ID != "Qwen/Qwen4-72B" {
		t.Fatalf("page 2 = %+v, want Qwen/Qwen4-72B", res2)
	}
}

func TestRealServiceSearchReportsSourceErrors(t *testing.T) {
	svc, _ := newRealForTest(t,
		func(w http.ResponseWriter, r *http.Request) { w.WriteHeader(500) },
		nil, // modelscope unreachable: its server is not started
		nil,
	)
	res, errs, err := svc.Search("qwen", []string{"huggingface", "modelscope"}, nil, "", 1)
	if err != nil {
		t.Fatal(err)
	}
	if len(res) != 0 {
		t.Fatalf("results = %+v, want none", res)
	}
	if len(errs) != 2 {
		t.Fatalf("source errors = %+v, want 2 (one per failing source)", errs)
	}
	joined := fmt.Sprint(errs)
	if !strings.Contains(joined, "500") {
		t.Errorf("the HTTP 500 must surface as a source error: %s", joined)
	}
}

func TestRealServiceOllamaIdentifierOnly(t *testing.T) {
	svc, _ := newRealForTest(t, nil, nil, nil)
	res, errs, _ := svc.Search("llama3.2", []string{"ollama"}, nil, "", 1)
	if len(res) != 1 || res[0].ID != "llama3.2" {
		t.Fatalf("identifier search = %+v, want llama3.2", res)
	}
	if len(errs) != 0 {
		t.Fatalf("unexpected errors: %+v", errs)
	}
	res, errs, _ = svc.Search("a llama thing", []string{"ollama"}, nil, "", 1)
	if len(res) != 0 || len(errs) != 1 || !strings.Contains(errs[0].Message, "no documented public search API") {
		t.Fatalf("free-text search must report the limitation: res=%+v errs=%+v", res, errs)
	}
}

func TestRealServiceGitHubAssetsWithDigest(t *testing.T) {
	svc, _ := newRealForTest(t, nil, nil, func(w http.ResponseWriter, r *http.Request) {
		_, _ = w.Write([]byte(ghReleasesPayload))
	})
	res, errs, _ := svc.Search("ggml-org/llama.cpp", []string{"github-releases"}, nil, "", 1)
	if len(res) != 1 || len(errs) != 0 {
		t.Fatalf("search = %+v errs=%+v", res, errs)
	}
	files, err := svc.ModelFiles("github-releases", "ggml-org/llama.cpp", "b13706")
	if err != nil {
		t.Fatal(err)
	}
	if len(files) != 1 {
		t.Fatalf("files = %+v, want 1", files)
	}
	if files[0].SizeBytes != 594379645 {
		t.Errorf("size = %d, want 594379645", files[0].SizeBytes)
	}
	if files[0].Checksum != "70f7cc84fed5b2ae2e459dac0d16cb2bc5cf2670a106bcda23d685f9ec06f0a3" {
		t.Errorf("checksum = %s, want the published sha256 digest", files[0].Checksum)
	}
	m, err := svc.ResolveArtifact("github-releases", "ggml-org/llama.cpp", "llama-b13706-bin-ubuntu-x64.tar.gz", "b13706")
	if err != nil {
		t.Fatal(err)
	}
	if m.TotalBytes != 594379645 {
		t.Errorf("manifest total = %d", m.TotalBytes)
	}
}

func TestRealServiceHonestFailures(t *testing.T) {
	svc, _ := newRealForTest(t, nil, nil, nil)
	if err := svc.PairHost(Host{ID: "remote"}); err == nil {
		t.Error("pairing must fail honestly: no unauthenticated port is ever exposed")
	}
	if err := svc.InstallRuntime("llamacpp"); err == nil {
		t.Error("runtime install must fail honestly, never fabricate success")
	}
	if err := svc.LoadModel("m"); err == nil {
		t.Error("load must fail honestly: no runtime is attached")
	}
	r, err := svc.RunCapabilityTest("m", "claude-code")
	if err != nil {
		t.Fatal(err)
	}
	if r.Passed {
		t.Error("a capability test without a runtime must never pass")
	}
}

// TestRealServiceDownloadResumeVerifyPromote covers the §9 download transaction end to end:
// resolve → download (Range resume from a paused .part) → SHA-256 verify → atomic promote.
func TestRealServiceDownloadResumeVerifyPromote(t *testing.T) {
	body := bytes.Repeat([]byte("model-weights"), 512) // 8192 bytes
	sum := sha256.Sum256(body)
	checksum := hex.EncodeToString(sum[:])

	// one server for both the Hub API and the file: the Hub download route serves with Range support
	var hub *httptest.Server
	hub = httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		switch {
		case strings.HasPrefix(r.URL.Path, "/api/models/") && strings.Contains(r.URL.Path, "/tree/"):
			_, _ = w.Write([]byte(hfTreeWithChecksum(checksum)))
		case strings.HasPrefix(r.URL.Path, "/api/models/"):
			_, _ = w.Write([]byte(hfDetailsPayload))
		default:
			w.Header().Set("Accept-Ranges", "bytes")
			http.ServeContent(w, r, "tiny.gguf", time.Time{}, bytes.NewReader(body))
		}
	}))
	defer hub.Close()

	cfg := &RealServiceConfig{
		HomeDir:    t.TempDir(),
		HFAPI:      hub.URL + "/api",
		HFDownload: hub.URL,
	}
	svc := NewRealService("", cfg).(*realService)

	// a paused task already has the first half of the body in its .part file (an interrupted download)
	id := newTaskID()
	tt := &DownloadTaskInfo{
		ID: id, ModelID: "unsloth/Llama-3.2-1B-Instruct-GGUF", FilePath: "tiny.gguf",
		Status: "paused", TotalBytes: int64(len(body)), URL: hub.URL + "/unsloth/Llama-3.2-1B-Instruct-GGUF/resolve/rev123/tiny.gguf",
		DestinationPath: filepath.Join(cfg.HomeDir, "modelhub", "downloads", id, "tiny.gguf"),
		Revision:        "rev123",
	}
	if err := svc.writeTask(tt); err != nil {
		t.Fatal(err)
	}
	if err := os.WriteFile(tt.DestinationPath+".part", body[:len(body)/2], 0o600); err != nil {
		t.Fatal(err)
	}
	if err := svc.ResumeDownload(id); err != nil {
		t.Fatal(err)
	}
	waitStatus := func(want string) *DownloadTaskInfo {
		t.Helper()
		deadline := time.Now().Add(5 * time.Second)
		for time.Now().Before(deadline) {
			task, err := svc.DownloadTask(id)
			if err != nil {
				t.Fatal(err)
			}
			if task.Status == want {
				return task
			}
			time.Sleep(20 * time.Millisecond)
		}
		task, _ := svc.DownloadTask(id)
		t.Fatalf("task status = %q, want %q", task.Status, want)
		return nil
	}
	task := waitStatus("completed")
	if task.DownloadedBytes != int64(len(body)) {
		t.Errorf("downloaded = %d, want %d", task.DownloadedBytes, int64(len(body)))
	}
	got, err := os.ReadFile(tt.DestinationPath)
	if err != nil {
		t.Fatal(err)
	}
	if !bytes.Equal(got, body) {
		t.Errorf("the resumed file is not the whole body (%d bytes)", len(got))
	}
	if _, err := os.Stat(tt.DestinationPath + ".part"); !os.IsNotExist(err) {
		t.Error("the .part file must be gone after the atomic promote")
	}
	if err := svc.VerifyDownload(id); err != nil {
		t.Errorf("verify after promote: %v", err)
	}

	// a fresh download from StartDownload resolves, downloads, verifies and promotes the same way
	_, err = svc.StartDownload("huggingface", "unsloth/Llama-3.2-1B-Instruct-GGUF", "tiny.gguf", "rev123")
	if err != nil {
		t.Fatal(err)
	}
	// the task record is written synchronously, but the listing shares the
	// directory with the already-running download goroutine: poll briefly
	var fresh string
	deadline := time.Now().Add(5 * time.Second)
	for fresh == "" && time.Now().Before(deadline) {
		tasks, _ := svc.DownloadTasks()
		for _, tk := range tasks {
			if tk.ID != id {
				fresh = tk.ID
			}
		}
		if fresh == "" {
			time.Sleep(20 * time.Millisecond)
		}
	}
	if fresh == "" {
		t.Fatal("StartDownload did not create a task")
	}
	waitStatus2 := func(want string) {
		t.Helper()
		deadline := time.Now().Add(5 * time.Second)
		for time.Now().Before(deadline) {
			task, _ := svc.DownloadTask(fresh)
			if task.Status == want {
				return
			}
			time.Sleep(20 * time.Millisecond)
		}
		task, _ := svc.DownloadTask(fresh)
		t.Fatalf("fresh task status = %q, want %q", task.Status, want)
	}
	waitStatus2("completed")
}
