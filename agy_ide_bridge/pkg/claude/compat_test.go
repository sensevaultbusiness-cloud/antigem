package claude

import (
	"bytes"
	"encoding/json"
	"fmt"
	"io"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"strings"
	"sync/atomic"
	"testing"
	"time"
)

// newOpenAITestBackend serves an OpenAI-dialect Chat Completions endpoint and
// records what the compatibility proxy actually sent it.
func newOpenAITestBackend(t *testing.T, apiKey string) (*httptest.Server, *atomic.Value) {
	t.Helper()
	var gotReq atomic.Value
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.URL.Path != "/chat/completions" {
			http.NotFound(w, r)
			return
		}
		if apiKey != "" && r.Header.Get("Authorization") != "Bearer "+apiKey {
			w.WriteHeader(http.StatusUnauthorized)
			_, _ = w.Write([]byte(`{"error":"bad key"}`))
			return
		}
		var req map[string]any
		_ = json.NewDecoder(r.Body).Decode(&req)
		gotReq.Store(req)
		_, _ = w.Write([]byte(`{"id":"cc1","object":"chat.completion","model":"m","choices":[` +
			`{"index":0,"finish_reason":"stop","message":{"role":"assistant","content":"hello from openai"}}],` +
			`"usage":{"prompt_tokens":3,"completion_tokens":4,"total_tokens":7}}`))
	}))
	t.Cleanup(srv.Close)
	return srv, &gotReq
}

func newTestManager(t *testing.T) *Manager {
	t.Helper()
	return &Manager{HomeDir: t.TempDir()}
}

func postCompat(t *testing.T, url, body, token string) *http.Response {
	t.Helper()
	req, err := http.NewRequest(http.MethodPost, url, bytes.NewReader([]byte(body)))
	if err != nil {
		t.Fatal(err)
	}
	req.Header.Set("Content-Type", "application/json")
	if token != "" {
		req.Header.Set("Authorization", "Bearer "+token)
	}
	resp, err := (&http.Client{Timeout: 10 * time.Second}).Do(req)
	if err != nil {
		t.Fatal(err)
	}
	return resp
}

const anthropicHelloRequest = `{"model":"claude-3","max_tokens":64,` +
	`"system":[{"type":"text","text":"be brief"}],` +
	`"messages":[{"role":"user","content":[{"type":"text","text":"hi"}]}]}`

// TestCompatProxyTranslatesAndAuthenticates covers the whole G-H.1 route: an
// Anthropic Messages request reaches the per-session loopback proxy, is translated
// to OpenAI Chat Completions for the provider (with its key, never the CLI's), and
// the answer comes back as an Anthropic response. Without the session's ephemeral
// token the proxy refuses to answer.
func TestCompatProxyTranslatesAndAuthenticates(t *testing.T) {
	backend, gotReq := newOpenAITestBackend(t, "provider-key")
	m := newTestManager(t)
	baseURL, token, err := m.StartCompatProxy("chat-1", Provider{
		ID: "llamaserver", BaseURL: backend.URL, APIKey: "provider-key", OpenAIDialect: true,
	})
	if err != nil {
		t.Fatal(err)
	}
	if token == "" || len(token) < 32 {
		t.Fatalf("ephemeral token too weak: %q", token)
	}
	if !strings.HasPrefix(baseURL, "http://127.0.0.1:") {
		t.Fatalf("the proxy must bind loopback, got %s", baseURL)
	}

	// the settings file the CLI gets must carry the proxy URL and the ephemeral
	// token — never the provider's key (spec Feature F)
	p := Provider{ID: "llamaserver", BaseURL: backend.URL, APIKey: "provider-key", OpenAIDialect: true,
		Models: []ProviderModel{{ID: "m"}}}
	settings, err := m.compatProviderSettingsFile(p, "m", "chat-1", baseURL, token)
	if err != nil {
		t.Fatal(err)
	}
	raw, _ := os.ReadFile(settings)
	var f struct {
		Env map[string]string
	}
	if err := json.Unmarshal(raw, &f); err != nil {
		t.Fatal(err)
	}
	if f.Env["ANTHROPIC_BASE_URL"] != baseURL {
		t.Errorf("ANTHROPIC_BASE_URL = %q, want the proxy URL", f.Env["ANTHROPIC_BASE_URL"])
	}
	if f.Env["ANTHROPIC_AUTH_TOKEN"] != token {
		t.Errorf("ANTHROPIC_AUTH_TOKEN is not the session's ephemeral token")
	}
	if strings.Contains(string(raw), "provider-key") {
		t.Error("the provider's real API key leaked into the settings file")
	}

	resp := postCompat(t, baseURL+"/v1/messages", anthropicHelloRequest, token)
	defer resp.Body.Close()
	if resp.StatusCode != http.StatusOK {
		t.Fatalf("status %d", resp.StatusCode)
	}
	var ar struct {
		Type       string `json:"type"`
		Role       string `json:"role"`
		StopReason string `json:"stop_reason"`
		Content    []struct {
			Type string `json:"type"`
			Text string `json:"text"`
		} `json:"content"`
		Usage struct {
			InputTokens  int `json:"input_tokens"`
			OutputTokens int `json:"output_tokens"`
		} `json:"usage"`
	}
	if err := json.NewDecoder(resp.Body).Decode(&ar); err != nil {
		t.Fatal(err)
	}
	if ar.Type != "message" || ar.Role != "assistant" {
		t.Fatalf("bad envelope: %+v", ar)
	}
	if len(ar.Content) != 1 || ar.Content[0].Text != "hello from openai" {
		t.Fatalf("content = %+v", ar.Content)
	}
	if ar.StopReason != "end_turn" {
		t.Errorf("stop_reason = %q", ar.StopReason)
	}
	if ar.Usage.InputTokens != 3 || ar.Usage.OutputTokens != 4 {
		t.Errorf("usage = %+v", ar.Usage)
	}

	// what the provider received: the translated OpenAI request, non-streaming,
	// with the provider's own key (and only there)
	sent := gotReq.Load().(map[string]any)
	if sent["model"] != "claude-3" {
		t.Errorf("model = %v", sent["model"])
	}
	if sent["stream"] != false {
		t.Errorf("the backend request must be non-streaming, got %v", sent["stream"])
	}
	msgs, _ := sent["messages"].([]any)
	if len(msgs) < 2 {
		t.Fatalf("messages = %v", sent["messages"])
	}

	// without (or with a wrong) token the proxy must refuse
	for _, tok := range []string{"", "wrong-token"} {
		resp := postCompat(t, baseURL+"/v1/messages", anthropicHelloRequest, tok)
		resp.Body.Close()
		if resp.StatusCode != http.StatusUnauthorized {
			t.Errorf("token %q: status %d, want 401", tok, resp.StatusCode)
		}
	}
}

// TestCompatProxyStreamsLiveSSE checks the streaming half of the Messages contract:
// a stream:true request returns the full Anthropic SSE event sequence.
func TestCompatProxyStreamsLiveSSE(t *testing.T) {
	backend, _ := newOpenAITestBackend(t, "provider-key")
	m := newTestManager(t)
	baseURL, token, err := m.StartCompatProxy("chat-2", Provider{
		ID: "llamaserver", BaseURL: backend.URL, APIKey: "provider-key", OpenAIDialect: true,
	})
	if err != nil {
		t.Fatal(err)
	}
	body := `{"model":"claude-3","max_tokens":64,"stream":true,` +
		`"messages":[{"role":"user","content":[{"type":"text","text":"hi"}]}]}`
	resp := postCompat(t, baseURL+"/v1/messages", body, token)
	defer resp.Body.Close()
	if resp.StatusCode != http.StatusOK {
		t.Fatalf("status %d", resp.StatusCode)
	}
	raw, _ := io.ReadAll(resp.Body)
	events := []string{}
	for _, line := range strings.Split(string(raw), "\n") {
		if strings.HasPrefix(line, "event: ") {
			events = append(events, strings.TrimSpace(strings.TrimPrefix(line, "event: ")))
		}
	}
	want := []string{"message_start", "content_block_start", "content_block_delta", "content_block_stop", "message_delta", "message_stop"}
	if strings.Join(events, ",") != strings.Join(want, ",") {
		t.Fatalf("SSE events = %v\nwant %v\nraw:\n%s", events, want, raw)
	}
	if !strings.Contains(string(raw), "hello from openai") {
		t.Error("the streamed text is missing")
	}
}

// TestCompatProxyPerSessionIsolation: two chats get two proxies with their own port
// and token; stopping one leaves the other working and removes its settings file.
func TestCompatProxyPerSessionIsolation(t *testing.T) {
	backend, _ := newOpenAITestBackend(t, "provider-key")
	m := newTestManager(t)
	p := Provider{ID: "llamaserver", BaseURL: backend.URL, APIKey: "provider-key", OpenAIDialect: true}
	url1, tok1, err := m.StartCompatProxy("chat-a", p)
	if err != nil {
		t.Fatal(err)
	}
	url2, tok2, err := m.StartCompatProxy("chat-b", p)
	if err != nil {
		t.Fatal(err)
	}
	if url1 == url2 || tok1 == tok2 {
		t.Fatalf("sessions share a proxy: %s/%s", url1, url2)
	}
	// the same session gets the same proxy back (respawns keep the loopback URL stable)
	again, againTok, _ := m.StartCompatProxy("chat-a", p)
	if again != url1 || againTok != tok1 {
		t.Fatalf("StartCompatProxy is not idempotent per session: %s vs %s", again, url1)
	}

	if _, err := m.compatProviderSettingsFile(p, "m", "chat-a", url1, tok1); err != nil {
		t.Fatal(err)
	}
	settingsPath := filepath.Join(m.HomeDir, ".claude", "agy_providers", "llamaserver.chat-a.settings.json")
	if _, err := os.Stat(settingsPath); err != nil {
		t.Fatal(err)
	}

	m.StopCompatProxy("chat-a")
	if _, err := os.Stat(settingsPath); !os.IsNotExist(err) {
		t.Error("the stopped session's settings file must be removed")
	}
	// the stopped session's listener must be gone (connection refused)
	req, _ := http.NewRequest(http.MethodPost, url1+"/v1/messages", bytes.NewReader([]byte(anthropicHelloRequest)))
	req.Header.Set("Authorization", "Bearer "+tok1)
	if resp, err := (&http.Client{Timeout: 5 * time.Second}).Do(req); err == nil {
		resp.Body.Close()
		t.Error("the stopped proxy must be unreachable")
	}
	resp := postCompat(t, url2+"/v1/messages", anthropicHelloRequest, tok2)
	resp.Body.Close()
	if resp.StatusCode != http.StatusOK {
		t.Errorf("the other session's proxy must keep working, got %d", resp.StatusCode)
	}

	// a provider without a base URL must fail honestly, not fabricate a URL
	if _, _, err := m.StartCompatProxy("chat-c", Provider{ID: "x", OpenAIDialect: true}); err == nil {
		t.Error("a proxy without a provider base URL must fail")
	}
}

// TestCompatHandlerServesBridgeRoutes exercises the bridge-mux side (compat.go
// CompatHandler): health, the session list (never a token), the token-addressed
// Messages route and the honest 404 for an unknown token.
func TestCompatHandlerServesBridgeRoutes(t *testing.T) {
	backend, _ := newOpenAITestBackend(t, "provider-key")
	m := newTestManager(t)
	url, token, err := m.StartCompatProxy("chat-1", Provider{
		ID: "llamaserver", BaseURL: backend.URL, APIKey: "provider-key", OpenAIDialect: true,
	})
	if err != nil {
		t.Fatal(err)
	}
	srv := httptest.NewServer(m.CompatHandler())
	defer srv.Close()

	resp, err := http.Get(srv.URL + "/api/claudecode/health")
	if err != nil {
		t.Fatal(err)
	}
	resp.Body.Close()
	if resp.StatusCode != http.StatusOK {
		t.Fatalf("health = %d", resp.StatusCode)
	}

	resp, err = http.Get(srv.URL + "/api/claudecode/sessions")
	if err != nil {
		t.Fatal(err)
	}
	var list struct {
		Proxies []CompatProxyInfo `json:"proxies"`
	}
	_ = json.NewDecoder(resp.Body).Decode(&list)
	resp.Body.Close()
	if len(list.Proxies) != 1 || list.Proxies[0].SessionID != "chat-1" || !list.Proxies[0].Loopback {
		t.Fatalf("proxies = %+v", list.Proxies)
	}

	// the token route must answer Messages through the bridge port as well
	resp = postCompat(t, fmt.Sprintf("%s/api/claudecode/%s/v1/messages", srv.URL, token), anthropicHelloRequest, token)
	resp.Body.Close()
	if resp.StatusCode != http.StatusOK {
		t.Fatalf("token route status = %d", resp.StatusCode)
	}
	if !strings.Contains(url, "127.0.0.1") {
		t.Fatalf("session proxy not loopback: %s", url)
	}

	// an unknown token is an honest 404, not a crash
	resp = postCompat(t, srv.URL+"/api/claudecode/deadbeef/v1/messages", anthropicHelloRequest, "deadbeef")
	resp.Body.Close()
	if resp.StatusCode != http.StatusNotFound {
		t.Fatalf("unknown token status = %d, want 404", resp.StatusCode)
	}

	m.StopCompatProxy("chat-1")
	resp, err = http.Get(srv.URL + "/api/claudecode/sessions")
	if err != nil {
		t.Fatal(err)
	}
	var after struct {
		Proxies []CompatProxyInfo `json:"proxies"`
	}
	_ = json.NewDecoder(resp.Body).Decode(&after)
	resp.Body.Close()
	if len(after.Proxies) != 0 {
		t.Fatalf("stopped proxies must leave the list, got %+v", after.Proxies)
	}
}
