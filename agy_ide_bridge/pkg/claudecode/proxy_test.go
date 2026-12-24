package claudecode

import (
	"bytes"
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"testing"
)

func TestProxyMessagesEndpoint(t *testing.T) {
	p := NewProxy(&EchoOpenAIBackend{})
	srv := httptest.NewServer(p.Handler())
	defer srv.Close()
	body := `{"model":"claude-3","max_tokens":10,"messages":[{"role":"user","content":[{"type":"text","text":"hi"}]}]}`
	resp, err := http.Post(srv.URL+"/v1/messages", "application/json", bytes.NewBufferString(body))
	if err != nil {
		t.Fatal(err)
	}
	defer resp.Body.Close()
	if resp.StatusCode != http.StatusOK {
		t.Fatalf("status %d", resp.StatusCode)
	}
	var ar AnthropicResponse
	if err := json.NewDecoder(resp.Body).Decode(&ar); err != nil {
		t.Fatal(err)
	}
	if ar.Type != "message" || len(ar.Content) == 0 {
		t.Fatalf("bad response: %+v", ar)
	}
}

func TestProxyRejectsInvalid(t *testing.T) {
	p := NewProxy(&EchoOpenAIBackend{})
	srv := httptest.NewServer(p.Handler())
	defer srv.Close()
	body := `{"model":"","max_tokens":0,"messages":[]}`
	resp, err := http.Post(srv.URL+"/v1/messages", "application/json", bytes.NewBufferString(body))
	if err != nil {
		t.Fatal(err)
	}
	defer resp.Body.Close()
	if resp.StatusCode != http.StatusBadRequest {
		t.Fatalf("expected 400, got %d", resp.StatusCode)
	}
}
