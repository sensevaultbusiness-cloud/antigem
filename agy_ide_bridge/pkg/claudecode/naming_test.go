package claudecode

import "testing"

func TestProxyModelID(t *testing.T) {
	cases := []struct {
		in   string
		want string
	}{
		{"sonnet-4", "@proxy/sonnet-4"},
		{"  gpt-4o  ", "@proxy/gpt-4o"},
		{"", ""},
	}
	for _, c := range cases {
		if got := ProxyModelID(c.in); got != c.want {
			t.Errorf("ProxyModelID(%q) = %q, want %q", c.in, got, c.want)
		}
	}
}
