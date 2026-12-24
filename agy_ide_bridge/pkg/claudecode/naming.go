package claudecode

import "strings"

// ProxyModelID namespaces a model ID for proxy-backed providers so that
// proxy-forwarded model IDs cannot collide with official Claude model IDs.
func ProxyModelID(modelID string) string {
	trimmed := strings.TrimSpace(modelID)
	if trimmed == "" {
		return ""
	}
	return "@proxy/" + trimmed
}
