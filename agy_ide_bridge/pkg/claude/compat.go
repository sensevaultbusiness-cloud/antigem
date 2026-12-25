package claude

// Claude Code compatibility proxy wiring (spec Feature G-H.1/G-H.2).
//
// A chat whose provider speaks the OpenAI dialect (a llama.cpp llama-server, vLLM's
// OpenAI-compatible endpoint, …) gets a per-session loopback translation proxy built
// from pkg/claudecode: Claude Code talks the Anthropic Messages API to the proxy,
// the proxy translates to OpenAI Chat Completions for the provider (proxy.go /
// translate.go) and streams the answer back as Anthropic SSE events (sse.go). The
// spawned process gets ANTHROPIC_BASE_URL / ANTHROPIC_AUTH_TOKEN pointing at its own
// loopback proxy guarded by an ephemeral per-session token (session.go), so the
// provider's real API key never reaches the CLI process or its settings file
// (spec Feature F: no plaintext credentials in long-lived CLI settings JSON).
//
// The proxies are also reachable through the bridge mux via [Manager.CompatHandler]
// (token-addressed routes under /api/claudecode/), so the whole compatibility layer
// is inspectable from the app without exposing the tokens.

import (
	"bytes"
	"crypto/subtle"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net"
	"net/http"
	"os"
	"path/filepath"
	"sort"
	"strings"
	"time"

	"gemini-server/pkg/claudecode"
)

// openAICompatBackend is the real backend of a compatibility proxy: it posts the
// translated Chat Completions request to the provider's OpenAI-dialect endpoint.
// The request always runs non-streaming: the proxy turns the full answer into the
// Anthropic SSE event sequence itself.
type openAICompatBackend struct {
	baseURL string
	apiKey  string
	client  *http.Client
}

func (b *openAICompatBackend) Complete(req *claudecode.OpenAIRequest) (*claudecode.OpenAIResponse, error) {
	if b == nil || strings.TrimSpace(b.baseURL) == "" {
		return nil, errors.New("compatibility proxy backend has no base URL")
	}
	out := *req
	out.Stream = false
	body, err := json.Marshal(out)
	if err != nil {
		return nil, err
	}
	endpoint := strings.TrimRight(b.baseURL, "/") + "/chat/completions"
	httpReq, err := http.NewRequest(http.MethodPost, endpoint, bytes.NewReader(body))
	if err != nil {
		return nil, err
	}
	httpReq.Header.Set("Content-Type", "application/json")
	if b.apiKey != "" {
		httpReq.Header.Set("Authorization", "Bearer "+b.apiKey)
	}
	client := b.client
	if client == nil {
		// no overall timeout: one completion may legitimately run for minutes
		client = &http.Client{Timeout: 0, Transport: &http.Transport{
			Proxy:                 http.ProxyFromEnvironment,
			DialContext:           (&net.Dialer{Timeout: 30 * time.Second}).DialContext,
			ResponseHeaderTimeout: 10 * time.Minute,
		}}
	}
	resp, err := client.Do(httpReq)
	if err != nil {
		return nil, err
	}
	defer resp.Body.Close()
	data, err := io.ReadAll(io.LimitReader(resp.Body, 64<<20))
	if err != nil {
		return nil, err
	}
	if resp.StatusCode < 200 || resp.StatusCode > 299 {
		return nil, fmt.Errorf("provider answered %d: %s", resp.StatusCode, truncateFor(string(data), 500))
	}
	var orc claudecode.OpenAIResponse
	if err := json.Unmarshal(data, &orc); err != nil {
		return nil, fmt.Errorf("bad Chat Completions answer: %w", err)
	}
	return &orc, nil
}

func truncateFor(s string, n int) string {
	if len(s) <= n {
		return s
	}
	return s[:n] + "…"
}

// compatProxy is one session's translation proxy: a loopback listener bound to a
// random port, guarded by the session's ephemeral token.
type compatProxy struct {
	session   *claudecode.ClaudeCodeSession
	baseURL   string // loopback URL the session's process gets as ANTHROPIC_BASE_URL
	handler   http.Handler
	server    *http.Server
	settings  string // per-session settings file, removed when the proxy stops
	createdAt time.Time
}

// StartCompatProxy starts (or returns the existing) compatibility proxy for a
// Claude Code chat session on provider p, and returns its loopback base URL and
// ephemeral auth token. The provider's own API key stays behind the proxy.
func (m *Manager) StartCompatProxy(sessionID string, p Provider) (baseURL, token string, err error) {
	if strings.TrimSpace(p.BaseURL) == "" {
		return "", "", errors.New("an OpenAI-dialect provider needs a base URL")
	}
	m.compatMu.Lock()
	defer m.compatMu.Unlock()
	if m.compat == nil {
		m.compat = make(map[string]*compatProxy)
	}
	if m.compatTokens == nil {
		m.compatTokens = make(map[string]*compatProxy)
	}
	if e, ok := m.compat[sessionID]; ok {
		return e.baseURL, e.session.AuthToken(), nil
	}
	sess := claudecode.NewClaudeCodeSession(sessionID)
	proxy := claudecode.NewProxy(&openAICompatBackend{baseURL: p.BaseURL, apiKey: p.APIKey})
	ln, err := net.Listen("tcp", "127.0.0.1:0") // loopback only (spec G-H.2: never an unauthenticated port)
	if err != nil {
		return "", "", err
	}
	baseURL = "http://" + ln.Addr().String()
	e := &compatProxy{
		session:   sess,
		baseURL:   baseURL,
		handler:   proxy.Handler(),
		createdAt: time.Now(),
	}
	e.server = &http.Server{Handler: authedCompat(sess.AuthToken(), e.handler)}
	serveErr := make(chan error, 1)
	go func() { serveErr <- e.server.Serve(ln) }()
	sess.SetEnv("ANTHROPIC_BASE_URL", baseURL)
	sess.SetEnv("ANTHROPIC_AUTH_TOKEN", sess.AuthToken())
	m.compat[sessionID] = e
	m.compatTokens[sess.AuthToken()] = e
	go func() {
		// the listener died on its own (Serve returned): forget the entry so a
		// respawn does not hand the CLI a dead URL
		<-serveErr
		m.compatMu.Lock()
		if cur, ok := m.compat[sessionID]; ok && cur == e {
			delete(m.compat, sessionID)
			delete(m.compatTokens, e.session.AuthToken())
		}
		m.compatMu.Unlock()
	}()
	return baseURL, sess.AuthToken(), nil
}

// StopCompatProxy stops the session's compatibility proxy and removes its
// per-session settings file (spec Feature F: verify cleanup).
func (m *Manager) StopCompatProxy(sessionID string) {
	m.compatMu.Lock()
	e, ok := m.compat[sessionID]
	if ok {
		delete(m.compat, sessionID)
		delete(m.compatTokens, e.session.AuthToken())
	}
	m.compatMu.Unlock()
	if !ok {
		return
	}
	_ = e.server.Close()
	if e.settings != "" {
		_ = os.Remove(e.settings)
	}
}

// CompatProxyInfo reports the compatibility proxy of a session (never the token).
type CompatProxyInfo struct {
	SessionID string `json:"sessionId"`
	BaseURL   string `json:"baseUrl"`
	Loopback  bool   `json:"loopback"`
}

// CompatProxies lists the live compatibility proxies (no tokens: they are secrets).
func (m *Manager) CompatProxies() []CompatProxyInfo {
	m.compatMu.Lock()
	defer m.compatMu.Unlock()
	out := make([]CompatProxyInfo, 0, len(m.compat))
	for id, e := range m.compat {
		out = append(out, CompatProxyInfo{SessionID: id, BaseURL: e.baseURL, Loopback: claudecode.IsLoopbackBind(e.baseURL)})
	}
	sort.Slice(out, func(i, j int) bool { return out[i].SessionID < out[j].SessionID })
	return out
}

// CompatHandler serves the compatibility layer through the bridge mux:
//
//	GET  /api/claudecode/health                 – liveness
//	GET  /api/claudecode/sessions               – live proxies (no tokens)
//	POST /api/claudecode/{token}/v1/messages    – Anthropic Messages via the token's proxy
//	GET  /api/claudecode/{token}/health         – the proxy's backend health
//
// The token in the path is the proxy's ephemeral session token; it is never listed.
func (m *Manager) CompatHandler() http.Handler {
	mux := http.NewServeMux()
	mux.HandleFunc("GET /api/claudecode/health", func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "application/json")
		_, _ = w.Write([]byte(`{"success":true,"compat":true}`))
	})
	mux.HandleFunc("GET /api/claudecode/sessions", func(w http.ResponseWriter, r *http.Request) {
		writeCompatJSON(w, http.StatusOK, map[string]any{"success": true, "proxies": m.CompatProxies()})
	})
	mux.HandleFunc("POST /api/claudecode/{token}/v1/messages", func(w http.ResponseWriter, r *http.Request) {
		e := m.compatByToken(r.PathValue("token"))
		if e == nil {
			writeCompatJSON(w, http.StatusNotFound, map[string]any{"success": false, "error": "unknown compatibility token"})
			return
		}
		serveCompatProxyRoute(w, r, e, "/v1/messages")
	})
	mux.HandleFunc("GET /api/claudecode/{token}/health", func(w http.ResponseWriter, r *http.Request) {
		e := m.compatByToken(r.PathValue("token"))
		if e == nil {
			writeCompatJSON(w, http.StatusNotFound, map[string]any{"success": false, "error": "unknown compatibility token"})
			return
		}
		serveCompatProxyRoute(w, r, e, "/health")
	})
	return mux
}

func (m *Manager) compatByToken(token string) *compatProxy {
	m.compatMu.Lock()
	defer m.compatMu.Unlock()
	return m.compatTokens[token]
}

func writeCompatJSON(w http.ResponseWriter, status int, v any) {
	w.Header().Set("Content-Type", "application/json")
	w.WriteHeader(status)
	_ = json.NewEncoder(w).Encode(v)
}

// serveCompatProxyRoute delegates a bridge-mux token route to the proxy's handler
// with the sub path ("/v1/messages" or "/health") the proxy routes on.
func serveCompatProxyRoute(w http.ResponseWriter, r *http.Request, e *compatProxy, sub string) {
	authedCompat(e.session.AuthToken(), e.handler).ServeHTTP(w, compatRouteRequest(r, sub))
}

func compatRouteRequest(r *http.Request, sub string) *http.Request {
	r2 := r.Clone(r.Context())
	u := *r.URL
	u.Path = sub
	u.RawPath = ""
	r2.URL = &u
	return r2
}

// authedCompat guards a compatibility proxy with its ephemeral token: requests must
// carry it as "Authorization: Bearer <token>" (how Claude Code sends
// ANTHROPIC_AUTH_TOKEN) or "x-api-key: <token>". SSE answers are flushed per event
// so the CLI receives the stream live.
func authedCompat(token string, next http.Handler) http.Handler {
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if token != "" && subtle.ConstantTimeCompare([]byte(compatTokenOf(r)), []byte(token)) != 1 {
			w.Header().Set("WWW-Authenticate", `Bearer realm="antigem-compat"`)
			w.WriteHeader(http.StatusUnauthorized)
			return
		}
		next.ServeHTTP(flushingCompat{w}, r)
	})
}

func compatTokenOf(r *http.Request) string {
	if h := r.Header.Get("Authorization"); h != "" {
		parts := strings.SplitN(h, " ", 2)
		if len(parts) == 2 && strings.EqualFold(parts[0], "bearer") {
			return strings.TrimSpace(parts[1])
		}
		return strings.TrimSpace(h)
	}
	return strings.TrimSpace(r.Header.Get("x-api-key"))
}

// flushingCompat writes through to the client and flushes after every event, so the
// Anthropic SSE stream is live instead of arriving as one block at the end.
type flushingCompat struct{ w http.ResponseWriter }

func (f flushingCompat) Header() http.Header { return f.w.Header() }
func (f flushingCompat) Write(b []byte) (int, error) {
	n, err := f.w.Write(b)
	if fl, ok := f.w.(http.Flusher); ok {
		fl.Flush()
	}
	return n, err
}
func (f flushingCompat) WriteHeader(code int) { f.w.WriteHeader(code) }

// compatProviderSettingsFile writes the per-session --settings file of an
// OpenAI-dialect provider: model aliases and limits like any provider, but
// ANTHROPIC_BASE_URL / ANTHROPIC_AUTH_TOKEN point at the session's compatibility
// proxy and its ephemeral token. The provider's real key is never written.
func (m *Manager) compatProviderSettingsFile(p Provider, model, sessionID, baseURL, token string) (string, error) {
	env := m.providerEnv(p, model)
	env["ANTHROPIC_BASE_URL"] = baseURL
	env["ANTHROPIC_AUTH_TOKEN"] = token // short-lived local profile token (spec G-H.2)
	env["ANTHROPIC_API_KEY"] = ""       // stale credentials cannot override the local route
	path := filepath.Join(m.HomeDir, ".claude", "agy_providers", p.ID+"."+sessionID+".settings.json")
	if err := os.MkdirAll(filepath.Dir(path), 0o700); err != nil {
		return "", err
	}
	data, _ := json.Marshal(map[string]interface{}{"env": env})
	if err := os.WriteFile(path, data, 0o600); err != nil {
		return "", err
	}
	m.compatMu.Lock()
	if e, ok := m.compat[sessionID]; ok {
		if e.settings != "" {
			_ = os.Remove(e.settings) // an older spawn's file must not survive a rewrite
		}
		e.settings = path
	}
	m.compatMu.Unlock()
	return path, nil
}
