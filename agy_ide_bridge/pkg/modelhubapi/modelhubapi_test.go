package modelhubapi

import (
	"io"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"
)

func TestSafeID(t *testing.T) {
	cases := []struct {
		in   string
		want bool
	}{
		{"ok", true},
		{"", false},
		{".", false},
		{"..", false},
		{"a/b", false},
		{"bad id ", false},
		{" id", false},
		{"a\nb", false},
	}
	for _, c := range cases {
		if got := safeID(c.in); got != c.want {
			t.Errorf("safeID(%q) = %v, want %v", c.in, got, c.want)
		}
	}
}

func TestSafeSourceURL(t *testing.T) {
	if !safeSourceURL("https://huggingface.co/x") {
		t.Error("https URL should be allowed")
	}
	if !safeSourceURL("http://localhost:8080/x") {
		t.Error("http URL should be allowed")
	}
	if safeSourceURL("ftp://x/y") {
		t.Error("ftp URL should be rejected")
	}
	if safeSourceURL("") {
		t.Error("empty URL should be rejected")
	}
	if safeSourceURL("https:///x") {
		t.Error("URL without host should be rejected")
	}
}

func newTestMux(t *testing.T) *httptest.Server {
	t.Helper()
	mux := http.NewServeMux()
	Register(mux, NewMemoryService())
	srv := httptest.NewServer(mux)
	t.Cleanup(srv.Close)
	return srv
}

func TestGetSourcesRoute(t *testing.T) {
	srv := newTestMux(t)
	resp, err := http.Get(srv.URL + "/api/modelhub/sources")
	if err != nil {
		t.Fatal(err)
	}
	defer resp.Body.Close()
	if resp.StatusCode != http.StatusOK {
		t.Fatalf("status = %d", resp.StatusCode)
	}
}

func TestSearchRoute(t *testing.T) {
	srv := newTestMux(t)
	req, err := http.NewRequest("POST", srv.URL+"/api/modelhub/search", strings.NewReader(`{"query":"llama"}`))
	if err != nil {
		t.Fatal(err)
	}
	resp, err := http.DefaultClient.Do(req)
	if err != nil {
		t.Fatal(err)
	}
	defer resp.Body.Close()
	if resp.StatusCode != http.StatusOK {
		t.Fatalf("status = %d", resp.StatusCode)
	}
}

func TestModelDetailsRoute(t *testing.T) {
	srv := newTestMux(t)
	resp, err := http.Get(srv.URL + "/api/modelhub/models/meta-llama/Llama-3.2-3B")
	if err != nil {
		t.Fatal(err)
	}
	defer resp.Body.Close()
	if resp.StatusCode != http.StatusOK {
		t.Fatalf("status = %d", resp.StatusCode)
	}
}

func TestAuthDoesNotEchoToken(t *testing.T) {
	srv := newTestMux(t)
	req, err := http.NewRequest("POST", srv.URL+"/api/modelhub/sources/modelscope/auth", strings.NewReader(`{"token":"SUPERSECRET"}`))
	if err != nil {
		t.Fatal(err)
	}
	resp, err := http.DefaultClient.Do(req)
	if err != nil {
		t.Fatal(err)
	}
	defer resp.Body.Close()
	respBody, err2 := io.ReadAll(resp.Body)
	if err2 != nil {
		t.Fatal(err2)
	}
	if strings.Contains(string(respBody), "SUPERSECRET") {
		t.Error("auth response must not echo the token")
	}
}
