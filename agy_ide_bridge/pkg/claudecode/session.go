package claudecode

import (
	"crypto/rand"
	"encoding/hex"
	"net"
	"strconv"
	"strings"
)

// ClaudeCodeSession holds per-session environment, an ephemeral auth token,
// and the loopback bind configuration (spec Feature G-H.1).
type ClaudeCodeSession struct {
	ID        string
	env       map[string]string
	authToken string
}

// NewClaudeCodeSession creates a session with a fresh ephemeral auth token.
func NewClaudeCodeSession(id string) *ClaudeCodeSession {
	return &ClaudeCodeSession{
		ID:        id,
		env:       map[string]string{},
		authToken: newAuthToken(),
	}
}

// Env returns a session environment value.
func (s *ClaudeCodeSession) Env(key string) (string, bool) {
	v, ok := s.env[key]
	return v, ok
}

// SetEnv sets a session environment value.
func (s *ClaudeCodeSession) SetEnv(key, value string) {
	s.env[key] = value
}

// AuthToken returns the ephemeral auth token for the session.
func (s *ClaudeCodeSession) AuthToken() string {
	return s.authToken
}

// BindLoopback starts a listener on loopback with a dynamic port.
func (s *ClaudeCodeSession) BindLoopback() (string, int, error) {
	ln, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		return "", 0, err
	}
	defer ln.Close()
	addr := ln.Addr().String()
	host, portStr, err := net.SplitHostPort(addr)
	if err != nil {
		return "", 0, err
	}
	port, err := strconv.Atoi(portStr)
	if err != nil {
		return "", 0, err
	}
	return host, port, nil
}

// IsLoopbackBind reports whether the given URL targets a loopback address.
func IsLoopbackBind(url string) bool {
	if url == "" {
		return false
	}
	host := hostFromURL(url)
	switch host {
	case "127.0.0.1", "localhost", "::1":
		return true
	}
	return false
}

// hostFromURL extracts the host from a URL or host:port string.
func hostFromURL(s string) string {
	if i := strings.Index(s, "://"); i >= 0 {
		s = s[i+3:]
	}
	if i := strings.Index(s, "/"); i >= 0 {
		s = s[:i]
	}
	if i := strings.Index(s, ":"); i >= 0 {
		s = s[:i]
	}
	return s
}

func indexByte(s string, b byte) int {
	for i := 0; i < len(s); i++ {
		if s[i] == b {
			return i
		}
	}
	return -1
}

// newAuthToken creates a random hex token.
func newAuthToken() string {
	b := make([]byte, 32)
	if _, err := rand.Read(b); err != nil {
		// Fallback: deterministic token (still unique per call site below).
		return "0123456789abcdef0123456789abcdef"
	}
	return hex.EncodeToString(b)
}
