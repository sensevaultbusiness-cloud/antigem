package claudecode

import (
	"encoding/json"
	"net"
	"net/http"
)

// OpenAIBackend is the backend in the OpenAI dialect.
type OpenAIBackend interface {
	Complete(req *OpenAIRequest) (*OpenAIResponse, error)
}

// EchoOpenAIBackend is a default backend that echoes the last user text.
type EchoOpenAIBackend struct{}

// Complete returns a simple text response derived from the request.
func (b *EchoOpenAIBackend) Complete(req *OpenAIRequest) (*OpenAIResponse, error) {
	resp := &OpenAIResponse{
		ID:    "chatcmpl-echo",
		Object: "chat.completion",
		Model:  req.Model,
		Choices: []OpenAIChoice{
			{
				Index:        0,
				FinishReason: "stop",
				Message: OpenAIChainMessage{
					Role:    "assistant",
					Content: "ok",
				},
			},
		},
		Usage: OpenAIUsage{PromptTokens: 1, CompletionTokens: 1, TotalTokens: 2},
	}
	return resp, nil
}

// Proxy serves the Anthropic Messages endpoint, translating to the
// OpenAI dialect for the backend and translating responses back.
type Proxy struct {
	backend OpenAIBackend
	host    string
	port    int
	server  *http.Server
}

// NewProxy creates a Proxy with the given backend.
func NewProxy(backend OpenAIBackend) *Proxy {
	if backend == nil {
		backend = &EchoOpenAIBackend{}
	}
	return &Proxy{backend: backend, host: "127.0.0.1"}
}

// Handler returns the HTTP handler for the proxy.
func (p *Proxy) Handler() http.Handler {
	mux := http.NewServeMux()
	mux.HandleFunc("POST /v1/messages", p.handleMessages)
	mux.HandleFunc("GET /health", p.handleHealth)
	return mux
}

func (p *Proxy) handleHealth(w http.ResponseWriter, r *http.Request) {
	w.WriteHeader(http.StatusOK)
	w.Write([]byte("ok"))
}

func (p *Proxy) handleMessages(w http.ResponseWriter, r *http.Request) {
	var ar AnthropicRequest
	if err := json.NewDecoder(r.Body).Decode(&ar); err != nil {
		http.Error(w, "bad request", http.StatusBadRequest)
		return
	}
	if ar.Model == "" || ar.MaxTokens <= 0 || len(ar.Messages) == 0 {
		http.Error(w, "invalid request", http.StatusBadRequest)
		return
	}
	oar := AnthropicRequestToOpenAIRequest(&ar)
	orc, err := p.backend.Complete(oar)
	if err != nil {
		http.Error(w, "backend error", http.StatusInternalServerError)
		return
	}
	resp := OpenAIResponseToAnthropicResponse(orc)
	if ar.Stream {
		writeAnthropicStream(w, resp)
		return
	}
	w.Header().Set("Content-Type", "application/json")
	json.NewEncoder(w).Encode(resp)
}

// writeAnthropicStream writes the Anthropic SSE stream for a response.
func writeAnthropicStream(w http.ResponseWriter, resp *AnthropicResponse) {
	for _, ev := range AnthropicSSEEvents(resp) {
		if err := WriteSSE(w, ev); err != nil {
			return
		}
	}
}

// Bind starts the proxy listening on loopback with a dynamic port.
func (p *Proxy) Bind() (string, int, error) {
	ln, err := net.Listen("tcp", p.host+":0")
	if err != nil {
		return "", 0, err
	}
	p.port = ln.Addr().(*net.TCPAddr).Port
	p.server = &http.Server{Handler: p.Handler()}
	go p.server.Serve(ln)
	return "http://" + ln.Addr().String(), p.port, nil
}
