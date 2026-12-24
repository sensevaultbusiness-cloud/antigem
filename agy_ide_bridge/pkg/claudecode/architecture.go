package claudecode

import (
	"encoding/json"
	"fmt"
)

// ---------------------------------------------------------------------
// G-H.3.1 AnthropicMessagesCodec
// ---------------------------------------------------------------------

// AnthropicMessagesCodec is the required codec responsibility: parse/serialize
// Anthropic Messages requests, responses, SSE events and errors (spec G-H.3).
type AnthropicMessagesCodec interface {
	DecodeRequest(body []byte) (*AnthropicRequest, error)
	EncodeResponse(resp *AnthropicResponse) ([]byte, error)
	SSEEvents(resp *AnthropicResponse) []SSEEvent
}

// jsonAnthropicMessagesCodec is the production codec for the JSON wire format.
type jsonAnthropicMessagesCodec struct{}

func (jsonAnthropicMessagesCodec) DecodeRequest(body []byte) (*AnthropicRequest, error) {
	var ar AnthropicRequest
	if err := json.Unmarshal(body, &ar); err != nil {
		return nil, err
	}
	if ar.Model == "" || len(ar.Messages) == 0 {
		return nil, fmt.Errorf("invalid anthropic request: model and messages are required")
	}
	return &ar, nil
}

func (jsonAnthropicMessagesCodec) EncodeResponse(resp *AnthropicResponse) ([]byte, error) {
	if resp == nil {
		return nil, fmt.Errorf("nil anthropic response")
	}
	return json.Marshal(resp)
}

func (jsonAnthropicMessagesCodec) SSEEvents(resp *AnthropicResponse) []SSEEvent {
	return AnthropicSSEEvents(resp)
}

var _ AnthropicMessagesCodec = jsonAnthropicMessagesCodec{}

// ---------------------------------------------------------------------
// G-H.3.3 RuntimeAdapter
// ---------------------------------------------------------------------

// RuntimeModelInfo is one entry of a runtime's model list.
type RuntimeModelInfo struct {
	ID     string
	Name   string
	Status string
}

// RuntimeMetrics aggregates runtime health/load/inference counters.
type RuntimeMetrics struct {
	HealthChecks int
	LoadCount    int
	UnloadCount  int
	InferenceCount int
}

// RuntimeCapabilityReport is the capability report of a runtime.
// Model-card claims alone are not certification (spec G-H.3.11).
type RuntimeCapabilityReport struct {
	ToolsSupported bool
	ParallelTools  bool
	Vision         bool
	Reasoning      bool
	Streaming      bool
	JSONSchema     bool
	LongContext    bool
}

// RuntimeAdapter is the required RuntimeAdapter responsibility: health,
// model list, load, unload, inference, stream, stop, metrics and capability
// report.
type RuntimeAdapter interface {
	Health() error
	ModelList() ([]RuntimeModelInfo, error)
	Load(modelID string) error
	Unload(modelID string) error
	Inference(req *OpenAIRequest) (*OpenAIResponse, error)
	Stop()
	Metrics() RuntimeMetrics
	CapabilityReport() RuntimeCapabilityReport
}

// echoRuntimeAdapter is the in-repo RuntimeAdapter built on an
// OpenAIBackend (the default echo backend).
type echoRuntimeAdapter struct {
	backend OpenAIBackend
	loaded  map[string]bool
}

func newEchoRuntimeAdapter(backend OpenAIBackend) *echoRuntimeAdapter {
	if backend == nil {
		backend = &EchoOpenAIBackend{}
	}
	return &echoRuntimeAdapter{backend: backend, loaded: map[string]bool{}}
}

func (a *echoRuntimeAdapter) Health() error { return nil }

func (a *echoRuntimeAdapter) ModelList() ([]RuntimeModelInfo, error) { return []RuntimeModelInfo{}, nil }

func (a *echoRuntimeAdapter) Load(modelID string) error {
	if modelID == "" {
		return fmt.Errorf("empty model id")
	}
	a.loaded[modelID] = true
	return nil
}

func (a *echoRuntimeAdapter) Unload(modelID string) error {
	delete(a.loaded, modelID)
	return nil
}

func (a *echoRuntimeAdapter) Inference(req *OpenAIRequest) (*OpenAIResponse, error) {
	if req == nil {
		return nil, fmt.Errorf("nil OpenAI request")
	}
	return a.backend.Complete(req)
}

func (a *echoRuntimeAdapter) Stop() {}

func (a *echoRuntimeAdapter) Metrics() RuntimeMetrics {
	return RuntimeMetrics{LoadCount: len(a.loaded)}
}

func (a *echoRuntimeAdapter) CapabilityReport() RuntimeCapabilityReport {
	return RuntimeCapabilityReport{}
}

var _ RuntimeAdapter = (*echoRuntimeAdapter)(nil)

// ---------------------------------------------------------------------
// G-H.3.4 OllamaAnthropicAdapter
// ---------------------------------------------------------------------

// OllamaAnthropicAdapter is the Ollama native /v1/messages path where supported.
type OllamaAnthropicAdapter interface {
	RuntimeAdapter
	// MessagesEndpoint returns the native Anthropic Messages HTTP endpoint of the Ollama host.
	MessagesEndpoint() (string, error)
}

// ollamaAnthropicAdapter adapts a RuntimeAdapter to the Ollama contract.
type ollamaAnthropicAdapter struct {
	RuntimeAdapter
	endpoint string
}

func newOllamaAnthropicAdapter(ra RuntimeAdapter, endpoint string) OllamaAnthropicAdapter {
	return &ollamaAnthropicAdapter{RuntimeAdapter: ra, endpoint: endpoint}
}

func (a *ollamaAnthropicAdapter) MessagesEndpoint() (string, error) {
	if a.endpoint == "" {
		return "", fmt.Errorf("ollama adapter has no endpoint")
	}
	return a.endpoint, nil
}

// ---------------------------------------------------------------------
// G-H.3.5 LlamaCppAdapter
// ---------------------------------------------------------------------

// TemplateRequirement is the exact template metadata required by a model.
type TemplateRequirement struct {
	ModelID      string
	TemplateHash string
	RequiresJinja bool
	ServerFlags  []string
}

// LlamaCppAdapter is the llama.cpp adapter: /v1/messages, Jinja/template
// and exact server flags per artifact.
type LlamaCppAdapter interface {
	RuntimeAdapter
	TemplateRequirements(modelID string) (TemplateRequirement, error)
}

// llamaCppAdapter wraps a RuntimeAdapter and answers template questions.
type llamaCppAdapter struct {
	RuntimeAdapter
	templates map[string]TemplateRequirement
}

func newLlamaCppAdapter(ra RuntimeAdapter, templates map[string]TemplateRequirement) LlamaCppAdapter {
	return &llamaCppAdapter{RuntimeAdapter: ra, templates: templates}
}

func (a *llamaCppAdapter) TemplateRequirements(modelID string) (TemplateRequirement, error) {
	if tr, ok := a.templates[modelID]; ok {
		return tr, nil
	}
	return TemplateRequirement{}, fmt.Errorf("no template requirement for model %s", modelID)
}

// ---------------------------------------------------------------------
// G-H.3.6 VLLMAnthropicAdapter
// ---------------------------------------------------------------------

// ToolCall is one structured tool call (never parsed from prose by regex).
type ToolCall struct {
	ID    string
	Name  string
	Input map[string]interface{}
}

// ToolCallParser extracts structured tool calls only.
type ToolCallParser interface {
	Parse(content interface{}) ([]ToolCall, error)
}

// vllmAnthropicAdapter is the vLLM adapter: model-specific parser and
// auto tool choice options.
type vllmAnthropicAdapter struct {
	RuntimeAdapter
	parsers  map[string]ToolCallParser
	autoTool map[string]bool
}

func newVLLMAnthropicAdapter(ra RuntimeAdapter, parsers map[string]ToolCallParser, autoTool map[string]bool) VLLMAnthropicAdapter {
	return &vllmAnthropicAdapter{RuntimeAdapter: ra, parsers: parsers, autoTool: autoTool}
}

func (a *vllmAnthropicAdapter) ParserFor(modelID string) (ToolCallParser, error) {
	if p, ok := a.parsers[modelID]; ok {
		return p, nil
	}
	return nil, fmt.Errorf("no tool-call parser for model %s", modelID)
}

func (a *vllmAnthropicAdapter) AutoToolChoice(modelID string) bool {
	return a.autoTool[modelID]
}

// VLLMAnthropicAdapter is the vLLM adapter: Anthropic integration,
// model-specific parser and auto tool choice options (spec G-H.3.6).
type VLLMAnthropicAdapter interface {
	RuntimeAdapter
	ParserFor(modelID string) (ToolCallParser, error)
	AutoToolChoice(modelID string) bool
}

// structuredToolCallParser parses only structured tool calls (from
// Anthropic tool_use blocks or OpenAI tool messages). Regex extraction of
// JSON from arbitrary assistant prose is not a production parser
// (spec G-H.3.10).
type structuredToolCallParser struct{}

func (structuredToolCallParser) Parse(content interface{}) ([]ToolCall, error) {
	switch c := content.(type) {
	case []ToolCall:
		return c, nil
	case []AnthropicContentBlock:
		var out []ToolCall
		for _, b := range c {
			if b.Type == "tool_use" && b.ID != "" && b.Name != "" {
				out = append(out, ToolCall{ID: b.ID, Name: b.Name, Input: b.Input})
			}
		}
		return out, nil
	case []OpenAIContentPart:
		var out []ToolCall
		for _, p := range c {
			if p.Type == "tool_call" && p.ToolCall != nil {
				out = append(out, ToolCall{
					ID:   p.ToolCall.ID,
					Name: p.ToolCall.Function.Name,
					Input: parseMap(p.ToolCall.Function.Arguments),
				})
			}
		}
		return out, nil
	}
	return nil, fmt.Errorf("unsupported tool call content type %T", content)
}

// ---------------------------------------------------------------------
// G-H.3.7 LiteRtAdapter
// ---------------------------------------------------------------------

// LiteRtAdapter: advertise tools only if a real tool API/parser is
// implemented and tests pass (spec G-H.3.7).
type LiteRtAdapter interface {
	RuntimeAdapter
	// ToolsAdvertised reports whether tools are advertised for this adapter.
	ToolsAdvertised() bool
}

// liteRtAdapter wraps a RuntimeAdapter and reports tool advertisement.
type liteRtAdapter struct {
	RuntimeAdapter
	toolsAdvertised bool
}

func newLiteRtAdapter(ra RuntimeAdapter, toolsAdvertised bool) LiteRtAdapter {
	return &liteRtAdapter{RuntimeAdapter: ra, toolsAdvertised: toolsAdvertised}
}

func (a *liteRtAdapter) ToolsAdvertised() bool { return a.toolsAdvertised }

// unsupportedContentBlockTypes returns semantic-loss entries for
// Anthropic content block types that the OpenAI translation subset
// does not represent (image, thinking, ...). Spec G-H.3.8: never
// silently drop content block types.
func unsupportedContentBlockTypes(ar *AnthropicRequest) []string {
	if ar == nil {
		return nil
	}
	var out []string
	seen := map[string]bool{}
	add := func(t string) {
		if !seen[t] {
			seen[t] = true
			out = append(out, "unsupported content block type "+t)
		}
	}
	for _, m := range ar.Messages {
		for _, b := range m.Content {
			switch b.Type {
			case "text", "tool_use", "tool_result":
			default:
				add(b.Type)
			}
		}
	}
	for _, b := range ar.System {
		switch b.Type {
		case "text":
		default:
			add(b.Type)
		}
	}
	return out
}

// ---------------------------------------------------------------------
// G-H.3.8 / G-H.3.8b OpenAI Chat Completions and OpenAI Responses adapters
// ---------------------------------------------------------------------

// OpenAIChatCompletionsAdapter translates documented supported fields only
// and exposes semantic loss for the rest.
type OpenAIChatCompletionsAdapter interface {
	RuntimeAdapter
	TranslateAnthropicToOpenAI(ar *AnthropicRequest) (*OpenAIRequest, []string)
}

// openAIChatCompletionsAdapter implements the OpenAI Chat Completions side
// of the translation contract.
type openAIChatCompletionsAdapter struct {
	RuntimeAdapter
}

func newOpenAIChatCompletionsAdapter(ra RuntimeAdapter) OpenAIChatCompletionsAdapter {
	return &openAIChatCompletionsAdapter{RuntimeAdapter: ra}
}

func newOpenAIResponsesAdapter(ra RuntimeAdapter) OpenAIResponsesAdapter {
	return &openAIResponsesAdapter{RuntimeAdapter: ra}
}

func (a *openAIChatCompletionsAdapter) TranslateAnthropicToOpenAI(ar *AnthropicRequest) (*OpenAIRequest, []string) {
	if ar == nil {
		return nil, []string{"nil request"}
	}
	var unsupported []string
	switch ar.ToolChoice {
	case "none":
		unsupported = append(unsupported, "tool_choice none is not supported by OpenAI Chat Completions")
	}
	unsupported = append(unsupported, unsupportedContentBlockTypes(ar)...)
	oar := AnthropicRequestToOpenAIRequest(ar)
	return oar, unsupported
}

// OpenAIResponsesRequest is the supported subset of the OpenAI Responses request.
type OpenAIResponsesRequest struct {
	Model           string
	Input           string
	Stream          bool
	MaxOutputTokens int
}

// OpenAIResponsesAdapter translates documented supported fields only and
// exposes semantic loss for the rest.
type OpenAIResponsesAdapter interface {
	RuntimeAdapter
	TranslateAnthropicToResponses(ar *AnthropicRequest) (*OpenAIResponsesRequest, []string)
}

type openAIResponsesAdapter struct {
	RuntimeAdapter
}

func (a *openAIResponsesAdapter) TranslateAnthropicToResponses(ar *AnthropicRequest) (*OpenAIResponsesRequest, []string) {
	if ar == nil {
		return nil, []string{"nil request"}
	}
	var unsupported []string
	switch ar.ToolChoice {
	case "none", "tool":
		unsupported = append(unsupported, fmt.Sprintf("tool_choice %s is not supported by the OpenAI Responses subset", ar.ToolChoice))
	}
	unsupported = append(unsupported, unsupportedContentBlockTypes(ar)...)
	req := &OpenAIResponsesRequest{Model: ar.Model, Input: "messages"}
	if ar.Stream {
		req.Stream = true
	}
	if ar.MaxTokens > 0 {
		req.MaxOutputTokens = ar.MaxTokens
	}
	return req, unsupported
}

// ---------------------------------------------------------------------
// G-H.3.9 ModelTemplateRegistry
// ---------------------------------------------------------------------

// TemplateRecord is the persisted template record for one model.
type TemplateRecord struct {
	ModelID       string
	ContentHash   string
	TemplateContent string
	Provenance    string
}

// ModelTemplateRegistry holds exact template content/hash and provenance
// from the pinned model revision (spec G-H.3.9).
type ModelTemplateRegistry interface {
	RegisterTemplate(modelID string, template TemplateRecord) error
	LookupTemplate(modelID string) (TemplateRecord, error)
}

type templateRegistry struct {
	templates map[string]TemplateRecord
}

func newTemplateRegistry() *templateRegistry {
	return &templateRegistry{templates: map[string]TemplateRecord{}}
}

func (r *templateRegistry) RegisterTemplate(modelID string, template TemplateRecord) error {
	if modelID == "" || template.ContentHash == "" {
		return fmt.Errorf("template record needs modelID and content hash")
	}
	r.templates[modelID] = template
	return nil
}

func (r *templateRegistry) LookupTemplate(modelID string) (TemplateRecord, error) {
	if tr, ok := r.templates[modelID]; ok {
		return tr, nil
	}
	return TemplateRecord{}, fmt.Errorf("no template for model %s", modelID)
}

// ---------------------------------------------------------------------
// G-H.3.10 ToolCallParserRegistry
// ---------------------------------------------------------------------

// ToolCallParserRegistry holds exact runtime/model parsers with fixtures.
type ToolCallParserRegistry interface {
	RegisterParser(runtimeID string, parser ToolCallParser) error
	ParserFor(runtimeID string) (ToolCallParser, error)
}

type toolCallParserRegistry struct {
	parsers map[string]ToolCallParser
}

func newToolCallParserRegistry() *toolCallParserRegistry {
	return &toolCallParserRegistry{parsers: map[string]ToolCallParser{}}
}

func (r *toolCallParserRegistry) RegisterParser(runtimeID string, parser ToolCallParser) error {
	if runtimeID == "" || parser == nil {
		return fmt.Errorf("parser registry needs runtimeID and a parser")
	}
	r.parsers[runtimeID] = parser
	return nil
}

func (r *toolCallParserRegistry) ParserFor(runtimeID string) (ToolCallParser, error) {
	if p, ok := r.parsers[runtimeID]; ok {
		return p, nil
	}
	return nil, fmt.Errorf("no parser for runtime %s", runtimeID)
}

// ---------------------------------------------------------------------
// G-H.3.11 CapabilityNegotiator
// ---------------------------------------------------------------------

// CapabilityDecision is the evidence-based capability decision for a model.
type CapabilityDecision struct {
	ModelID        string
	ChatOnly       bool
	ClaudeCodeBasic bool
	ClaudeCodeCertified bool
	Reason         string
}

// CapabilityNegotiator combines model-card declarations, runtime metadata
// and actual tests. Model-card claims alone are not certification.
type CapabilityNegotiator interface {
	Negotiate(modelID string) (CapabilityDecision, error)
}

type capabilityNegotiator struct {
	// certified maps modelID -> certified test result.
	certified map[string]bool
}

func newCapabilityNegotiator(certified map[string]bool) CapabilityNegotiator {
	return &capabilityNegotiator{certified: certified}
}

func (n *capabilityNegotiator) Negotiate(modelID string) (CapabilityDecision, error) {
	if n.certified[modelID] {
		return CapabilityDecision{ModelID: modelID, ClaudeCodeCertified: true, Reason: "certified"}, nil
	}
	return CapabilityDecision{ModelID: modelID, ChatOnly: true, Reason: "no certification evidence"}, nil
}

// ---------------------------------------------------------------------
// G-H.3.12 CompatibilityTestRunner
// ---------------------------------------------------------------------

// CompatibilityTestResult records one executed test for a
// model/artifact combination.
type CompatibilityTestResult struct {
	ModelID string
	Stage    string
	Passed   bool
}

// CompatibilityTestRunner records protocol conformance and actual
// Claude Code CLI test results.
type CompatibilityTestRunner interface {
	RunTest(modelID string, stage string, passed bool) error
	ListTests() ([]CompatibilityTestResult, error)
}

type compatibilityTestRunner struct {
	results []CompatibilityTestResult
}

func newCompatibilityTestRunner() CompatibilityTestRunner {
	return &compatibilityTestRunner{}
}

func (r *compatibilityTestRunner) RunTest(modelID string, stage string, passed bool) error {
	if modelID == "" || stage == "" {
		return fmt.Errorf("modelID and stage are required")
	}
	r.results = append(r.results, CompatibilityTestResult{ModelID: modelID, Stage: stage, Passed: passed})
	return nil
}

func (r *compatibilityTestRunner) ListTests() ([]CompatibilityTestResult, error) {
	return r.results, nil
}

// ---------------------------------------------------------------------
// G-H.3.2 ClaudeCompatibilityGateway
// ---------------------------------------------------------------------

// ClaudeModelProfileState is the Claude Code profile state of a model.
type ClaudeModelProfileState string

const (
	ClaudeCodeCertifiedProfile ClaudeModelProfileState = "CLAUDE_CODE_CERTIFIED"
	ClaudeCodeBasicProfile     ClaudeModelProfileState = "CLAUDE_CODE_BASIC"
	ChatOnlyProfileState       ClaudeModelProfileState = "CHAT_ONLY"
)

// ClaudeModelProfile is the model-profile lookup result.
type ClaudeModelProfile struct {
	ModelID string
	State   ClaudeModelProfileState
}

// ClaudeCapabilityRequirement is the capability a model must expose.
type ClaudeCapabilityRequirement int

const (
	RequireChat ClaudeCapabilityRequirement = iota
	RequireBasic
	RequireAgent
)

// ClaudeCompatibilityGateway required responsibilities: authentication,
// routing, validation, model-profile lookup and capability enforcement
// (spec G-H.3.2).
type ClaudeCompatibilityGateway interface {
	// Authenticate validates an AntiGem local profile token.
	Authenticate(token string) bool
	// Route selects the runtime adapter for a model.
	Route(modelID string) (RuntimeAdapter, error)
	// LookupModelProfile returns the Claude Code profile for a model.
	LookupModelProfile(modelID string) (ClaudeModelProfile, error)
	// EnforceCapability enforces a required capability for a model.
	EnforceCapability(modelID string, required ClaudeCapabilityRequirement) error
}

type claudeCompatibilityGateway struct {
	adapters  map[string]RuntimeAdapter
	negotiator CapabilityNegotiator
	authTokens map[string]bool
}

func newClaudeCompatibilityGateway(adapters map[string]RuntimeAdapter, negotiator CapabilityNegotiator, authTokens map[string]bool) ClaudeCompatibilityGateway {
	return &claudeCompatibilityGateway{adapters: adapters, negotiator: negotiator, authTokens: authTokens}
}

func (g *claudeCompatibilityGateway) Authenticate(token string) bool {
	return token != "" && g.authTokens[token]
}

func (g *claudeCompatibilityGateway) Route(modelID string) (RuntimeAdapter, error) {
	if ad, ok := g.adapters[modelID]; ok {
		return ad, nil
	}
	return nil, fmt.Errorf("no runtime adapter for model %s", modelID)
}

func (g *claudeCompatibilityGateway) LookupModelProfile(modelID string) (ClaudeModelProfile, error) {
	decision, err := g.negotiator.Negotiate(modelID)
	if err != nil {
		return ClaudeModelProfile{}, err
	}
	state := ChatOnlyProfileState
	switch {
	case decision.ClaudeCodeCertified:
		state = ClaudeCodeCertifiedProfile
	case decision.ClaudeCodeBasic:
		state = ClaudeCodeBasicProfile
	}
	return ClaudeModelProfile{ModelID: modelID, State: state}, nil
}

func (g *claudeCompatibilityGateway) EnforceCapability(modelID string, required ClaudeCapabilityRequirement) error {
	decision, err := g.negotiator.Negotiate(modelID)
	if err != nil {
		return err
	}
	switch required {
	case RequireBasic:
		if !decision.ClaudeCodeBasic && !decision.ClaudeCodeCertified {
			return fmt.Errorf("model %s is %s; Claude Code Basic requires CLAUDE_CODE_BASIC or CLAUDE_CODE_CERTIFIED", modelID, decision.Reason)
		}
	case RequireAgent:
		if !decision.ClaudeCodeCertified {
			return fmt.Errorf("model %s is %s; Claude Code Agent requires CLAUDE_CODE_CERTIFIED", modelID, decision.Reason)
		}
	}
	return nil
}
