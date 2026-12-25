package buildtest

import (
	"encoding/json"
	"fmt"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"strings"
	"testing"
)

func postMCP(t *testing.T, url string, payload map[string]any) (int, map[string]any) {
	t.Helper()
	data, _ := json.Marshal(payload)
	req, err := http.NewRequest(http.MethodPost, url, strings.NewReader(string(data)))
	if err != nil {
		t.Fatal(err)
	}
	req.Header.Set("Content-Type", "application/json")
	resp, err := http.DefaultClient.Do(req)
	if err != nil {
		t.Fatal(err)
	}
	defer resp.Body.Close()
	var out map[string]any
	_ = json.NewDecoder(resp.Body).Decode(&out)
	return resp.StatusCode, out
}

func TestRegisterMCPToolsList(t *testing.T) {
	mux := http.NewServeMux()
	RegisterMCP(mux, "/api/mcp/build-test")
	srv := httptest.NewServer(mux)
	defer srv.Close()
	code, out := postMCP(t, srv.URL+"/api/mcp/build-test", map[string]any{
		"jsonrpc": "2.0", "id": 1, "method": "tools/list",
	})
	if code != 200 {
		t.Fatalf("code %d: %v", code, out)
	}
	res, ok := out["result"].(map[string]any)
	if !ok {
		t.Fatalf("bad result: %v", out)
	}
	tools, ok := res["tools"].([]any)
	if !ok || len(tools) != 16 {
		t.Fatalf("tools = %v", res["tools"])
	}
	// the MCP inputSchema must expose the workspace argument for project tools
	for _, tv := range tools {
		m := tv.(map[string]any)
		if m["name"] == "project_detect" {
			schema := m["inputSchema"].(map[string]any)
			if _, ok := schema["required"]; !ok {
				t.Errorf("project_detect inputSchema must require project: %v", schema)
			}
		}
	}
}

func TestRegisterMCPInitializeAndUnknownMethod(t *testing.T) {
	mux := http.NewServeMux()
	RegisterMCP(mux, "/api/mcp/build-test")
	srv := httptest.NewServer(mux)
	defer srv.Close()
	code, out := postMCP(t, srv.URL+"/api/mcp/build-test", map[string]any{
		"jsonrpc": "2.0", "id": 1, "method": "initialize",
	})
	if out["result"] == nil {
		t.Fatalf("initialize result missing: %v", out)
	}
	code, out = postMCP(t, srv.URL+"/api/mcp/build-test", map[string]any{
		"jsonrpc": "2.0", "id": 2, "method": "bogus",
	})
	if code != 200 {
		t.Fatalf("code %d", code)
	}
	errObj, ok := out["error"].(map[string]any)
	if !ok || errObj["code"] != float64(-32601) {
		t.Fatalf("unknown method must error -32601: %v", out)
	}
}

func TestRegisterMCPCallProjectDetect(t *testing.T) {
	dir := t.TempDir()
	if err := os.WriteFile(filepath.Join(dir, "go.mod"), []byte("module x"), 0o644); err != nil {
		t.Fatal(err)
	}
	mux := http.NewServeMux()
	RegisterMCP(mux, "/api/mcp/build-test")
	srv := httptest.NewServer(mux)
	defer srv.Close()
	code, out := postMCP(t, srv.URL+"/api/mcp/build-test", map[string]any{
		"jsonrpc": "2.0", "id": 1, "method": "tools/call",
		"params": map[string]any{"name": "project_detect", "arguments": map[string]any{"project": dir}},
	})
	if code != 200 {
		t.Fatalf("code %d", code)
	}
	res, _ := out["result"].(map[string]any)
	content, _ := res["content"].([]any)
	if len(content) != 1 {
		t.Fatalf("content = %v", res)
	}
	text := content[0].(map[string]any)["text"].(string)
	if !strings.Contains(text, "go.mod") {
		t.Errorf("project_detect must list go.mod, got %s", text)
	}
	// unknown tool is an MCP protocol error
	code, out = postMCP(t, srv.URL+"/api/mcp/build-test", map[string]any{
		"jsonrpc": "2.0", "id": 2, "method": "tools/call",
		"params": map[string]any{"name": "nope", "arguments": map[string]any{}},
	})
	errObj, _ := out["error"].(map[string]any)
	if errObj == nil || errObj["code"] != float64(-32602) {
		t.Errorf("unknown tool must error -32602: %v", out)
	}
	_ = fmt.Sprint()
}

func TestRequireWorkspaceRejectsOutsideRoot(t *testing.T) {
	old := currentWorkspaceRoot()
	SetWorkspaceRoot(t.TempDir())
	defer SetWorkspaceRoot(old)
	inside := t.TempDir() // different root from the configured workspace
	if _, err := requireWorkspace(inside); err == nil {
		t.Error("an absolute path outside the workspace must be rejected")
	}
	// traversal is still rejected
	if _, err := requireWorkspace("../.."); err == nil {
		t.Error("path traversal must be rejected")
	}
	// a directory inside the workspace is accepted
	inside2 := filepath.Join(currentWorkspaceRoot(), "sub")
	if err := os.MkdirAll(inside2, 0o755); err != nil {
		t.Fatal(err)
	}
	if _, err := requireWorkspace(inside2); err != nil {
		t.Errorf("a directory inside the workspace must be accepted: %v", err)
	}
}

func TestRedactSecrets(t *testing.T) {
	in := "api_key = abc123 token=xyz\nAuthorization: Bearer tok\ncookie: session=1"
	out := redactSecrets(in)
	if strings.Contains(out, "abc123") || strings.Contains(out, "xyz") || strings.Contains(out, "Bearer tok") || strings.Contains(out, "session=1") {
		t.Errorf("secrets must be redacted: %s", out)
	}
	if !strings.Contains(out, "[redacted]") {
		t.Errorf("redaction marker missing: %s", out)
	}
}
