package claude

import "testing"

func TestProxySessionEnv(t *testing.T) {
	base := map[string]string{"ANTHROPIC_API_KEY": "official-key", "FOO": "bar"}
	env := ProxySessionEnv(base, "http://127.0.0.1:41234", "ephemeral-token")
	if env["ANTHROPIC_BASE_URL"] != "http://127.0.0.1:41234" {
		t.Errorf("ANTHROPIC_BASE_URL = %q", env["ANTHROPIC_BASE_URL"])
	}
	if env["ANTHROPIC_AUTH_TOKEN"] != "ephemeral-token" {
		t.Errorf("ANTHROPIC_AUTH_TOKEN = %q", env["ANTHROPIC_AUTH_TOKEN"])
	}
	if env["ANTHROPIC_API_KEY"] != "official-key" {
		t.Errorf("base env not preserved: %v", env)
	}
	if env["FOO"] != "bar" {
		t.Errorf("FOO lost: %v", env)
	}
}
