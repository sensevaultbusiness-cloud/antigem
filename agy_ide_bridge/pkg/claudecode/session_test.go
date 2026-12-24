package claudecode

import "testing"

func TestSessionEnvAndToken(t *testing.T) {
	s := NewClaudeCodeSession("s1")
	if s.ID != "s1" {
		t.Fatal("bad id")
	}
	if s.AuthToken() == "" {
		t.Fatal("empty token")
	}
	if v, ok := s.Env("A"); ok {
		t.Fatalf("unexpected env %v", v)
	}
	s.SetEnv("A", "1")
	if v, _ := s.Env("A"); v != "1" {
		t.Fatal("env not set")
	}
}

func TestIsLoopbackBind(t *testing.T) {
	if !IsLoopbackBind("http://127.0.0.1:8080/v1") {
		t.Fatal("127.0.0.1 not loopback")
	}
	if !IsLoopbackBind("http://localhost:9000") {
		t.Fatal("localhost not loopback")
	}
	if IsLoopbackBind("http://example.com:8080") {
		t.Fatal("remote host wrongly flagged")
	}
}
