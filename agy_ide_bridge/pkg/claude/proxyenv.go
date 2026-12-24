package claude

// ProxySessionEnv builds the per-session environment for a Claude Code
// chat launched with a proxy-backed provider (spec Feature A.2):
// ANTHROPIC_BASE_URL points at the local compatibility proxy and an
// ephemeral per-session auth token is injected as ANTHROPIC_AUTH_TOKEN.
// Other base env entries are preserved; the user's official Claude
// login env is not mutated.
func ProxySessionEnv(baseEnv map[string]string, proxyURL string, token string) map[string]string {
	out := make(map[string]string, len(baseEnv)+2)
	for k, v := range baseEnv {
		out[k] = v
	}
	out["ANTHROPIC_BASE_URL"] = proxyURL
	out["ANTHROPIC_AUTH_TOKEN"] = token
	return out
}
