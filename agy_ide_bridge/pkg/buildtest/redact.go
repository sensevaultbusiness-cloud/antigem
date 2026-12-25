package buildtest

import (
	"regexp"
)

var (
	redactURLParam = regexp.MustCompile(`([?&])(api_key|access_token|refresh_token|client_secret|token|code)=([^&#]*)`)
	redactPatterns = []*regexp.Regexp{
		regexp.MustCompile(`(?i)(api[_-]?key\s*[:=]\s*"?)[^"\s,]+`),
		regexp.MustCompile(`(?i)(token\s*[:=]\s*"?)[^"\s,]+`),
		regexp.MustCompile(`(?i)(secret\s*[:=]\s*"?)[^"\s,]+`),
		regexp.MustCompile(`(?i)(authorization\s*[:=]\s*)\s*bearer\s+[A-Za-z0-9._~+/=-]+`),
		regexp.MustCompile(`(?i)(authorization\s*[:=]\s*"?)[^"\s,]+`),
		regexp.MustCompile(`(?i)(bearer\s+)[A-Za-z0-9._~+/=-]+`),
		regexp.MustCompile(`(?i)(cookie\s*[:=]\s*"?)[^"\s,]+`),
		regexp.MustCompile(`(?i)(code\s*[:=]\s*"?)[^"\s,]+`),
	}
)

// redactSecrets redacts token-like values in a free text or URL.
func redactSecrets(s string) string {
	if s == "" {
		return s
	}
	out := redactURLParam.ReplaceAllString(s, "$1$2=***")
	for _, p := range redactPatterns {
		out = p.ReplaceAllString(out, "$1[redacted]")
	}
	return out
}
