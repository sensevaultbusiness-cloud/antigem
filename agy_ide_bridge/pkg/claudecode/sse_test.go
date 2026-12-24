package claudecode

import (
	"bytes"
	"testing"
)

func TestWriteSSE(t *testing.T) {
	var buf bytes.Buffer
	ev := SSEEvent{Type: "message_stop", Data: map[string]interface{}{"type": "message_stop"}}
	if err := WriteSSE(&buf, ev); err != nil {
		t.Fatal(err)
	}
	if !bytes.Contains(buf.Bytes(), []byte("event: message_stop")) {
		t.Fatalf("bad sse output: %q", buf.String())
	}
	if !bytes.Contains(buf.Bytes(), []byte("data:")) {
		t.Fatalf("bad sse data: %q", buf.String())
	}
}
