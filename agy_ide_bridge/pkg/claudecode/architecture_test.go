package claudecode

import (
	"encoding/json"
	"strings"
	"testing"
)

func TestAnthropicMessagesCodecDecodeRequestValid(t *testing.T) {
	c := jsonAnthropicMessagesCodec{}
	body := []byte(`{"model":"claude-3","max_tokens":10,"messages":[{"role":"user","content":[{"type":"text","text":"hi"}]}]}`)
	ar, err := c.DecodeRequest(body)
	if err != nil {
		t.Fatal(err)
	}
	if ar.Model != "claude-3" || len(ar.Messages) != 1 {
		t.Fatalf("bad decode: %+v", ar)
	}
}

func TestAnthropicMessagesCodecDecodeRequestInvalid(t *testing.T) {
	c := jsonAnthropicMessagesCodec{}
	if _, err := c.DecodeRequest([]byte(`{"model":"","messages":[]}`)); err == nil {
		t.Fatal("expected error for empty model/messages")
	}
	if _, err := c.DecodeRequest([]byte(`not json`)); err == nil {
		t.Fatal("expected error for malformed JSON")
	}
}

func TestAnthropicMessagesCodecEncodeResponse(t *testing.T) {
	c := jsonAnthropicMessagesCodec{}
	resp := &AnthropicResponse{ID: "msg_1", Type: "message", Role: "assistant", Model: "m", Content: []AnthropicContentBlock{{Type: "text", Text: "hi"}}}
	b, err := c.EncodeResponse(resp)
	if err != nil {
		t.Fatal(err)
	}
	var back AnthropicResponse
	if err := json.Unmarshal(b, &back); err != nil {
		t.Fatal(err)
	}
	if back.ID != "msg_1" {
		t.Fatalf("bad roundtrip: %s", b)
	}
	if _, err := c.EncodeResponse(nil); err == nil {
		t.Fatal("expected error for nil response")
	}
}

func TestAnthropicMessagesCodecSSEEvents(t *testing.T) {
	c := jsonAnthropicMessagesCodec{}
	resp := &AnthropicResponse{ID: "msg_1", Model: "m", Content: []AnthropicContentBlock{{Type: "text", Text: "hi"}}}
	events := c.SSEEvents(resp)
	if len(events) < 5 {
		t.Fatalf("expected at least 5 events, got %d", len(events))
	}
	if events[0].Type != "message_start" {
		t.Fatalf("first event = %s", events[0].Type)
	}
	if events[len(events)-1].Type != "message_stop" {
		t.Fatalf("last event = %s", events[len(events)-1].Type)
	}
}

func TestEchoRuntimeAdapter(t *testing.T) {
	a := newEchoRuntimeAdapter(&EchoOpenAIBackend{})
	if err := a.Health(); err != nil {
		t.Fatal(err)
	}
	if _, err := a.ModelList(); err != nil {
		t.Fatal(err)
	}
	if err := a.Load("m1"); err != nil {
		t.Fatal(err)
	}
	if err := a.Load(""); err == nil {
		t.Fatal("expected error for empty model id")
	}
	if m := a.Metrics(); m.LoadCount != 1 {
		t.Fatalf("LoadCount = %d", m.LoadCount)
	}
	if err := a.Unload("m1"); err != nil {
		t.Fatal(err)
	}
	req := &OpenAIRequest{Model: "m", Messages: []OpenAIChainMessage{{Role: "user", Content: "hi"}}}
	resp, err := a.Inference(req)
	if err != nil {
		t.Fatal(err)
	}
	if resp == nil || len(resp.Choices) != 1 {
		t.Fatalf("bad response: %+v", resp)
	}
	a.Stop()
}

func TestOllamaAnthropicAdapterMessagesEndpoint(t *testing.T) {
	ra := newEchoRuntimeAdapter(&EchoOpenAIBackend{})
	a := newOllamaAnthropicAdapter(ra, "http://127.0.0.1:1234/v1/messages")
	endpoint, err := a.MessagesEndpoint()
	if err != nil || endpoint != "http://127.0.0.1:1234/v1/messages" {
		t.Fatalf("bad endpoint %v %v", endpoint, err)
	}
	bad := newOllamaAnthropicAdapter(ra, "")
	if _, err := bad.MessagesEndpoint(); err == nil {
		t.Fatal("expected error for empty endpoint")
	}
}

func TestLlamaCppAdapterTemplateRequirements(t *testing.T) {
	ra := newEchoRuntimeAdapter(&EchoOpenAIBackend{})
	templates := map[string]TemplateRequirement{"m1": {ModelID: "m1", TemplateHash: "h1", RequiresJinja: true, ServerFlags: []string{"--jinja"}}}
	a := newLlamaCppAdapter(ra, templates)
	tr, err := a.TemplateRequirements("m1")
	if err != nil || tr.ModelID != "m1" || !tr.RequiresJinja {
		t.Fatalf("bad template requirement: %+v %v", tr, err)
	}
	if _, err := a.TemplateRequirements("nope"); err == nil {
		t.Fatal("expected error for unknown model")
	}
}

func TestVLLMAnthropicAdapterParserForAndAutoToolChoice(t *testing.T) {
	ra := newEchoRuntimeAdapter(&EchoOpenAIBackend{})
	parsers := map[string]ToolCallParser{"m1": structuredToolCallParser{}}
	auto := map[string]bool{"m1": true}
	a := newVLLMAnthropicAdapter(ra, parsers, auto)
	if _, err := a.ParserFor("m1"); err != nil {
		t.Fatal(err)
	}
	if _, err := a.ParserFor("nope"); err == nil {
		t.Fatal("expected error for unknown model")
	}
	if !a.AutoToolChoice("m1") {
		t.Fatal("autoToolChoice should be true for m1")
	}
	if a.AutoToolChoice("m2") {
		t.Fatal("autoToolChoice should be false for m2")
	}
}

func TestLiteRtAdapterToolsAdvertised(t *testing.T) {
	ra := newEchoRuntimeAdapter(&EchoOpenAIBackend{})
	if !newLiteRtAdapter(ra, true).ToolsAdvertised() {
		t.Fatal("expected true")
	}
	if newLiteRtAdapter(ra, false).ToolsAdvertised() {
		t.Fatal("expected false")
	}
}

func TestOpenAIChatCompletionsAdapterTranslate(t *testing.T) {
	ra := newEchoRuntimeAdapter(&EchoOpenAIBackend{})
	a := newOpenAIChatCompletionsAdapter(ra)
	ar := &AnthropicRequest{Model: "m", MaxTokens: 5, ToolChoice: "none", Messages: []AnthropicMessage{{Role: "user", Content: []AnthropicContentBlock{{Type: "text", Text: "hi"}}}}}
	oar, unsupported := a.TranslateAnthropicToOpenAI(ar)
	if oar == nil || len(unsupported) != 1 {
		t.Fatalf("bad translation: %+v %v", oar, unsupported)
	}
	ar2 := &AnthropicRequest{Model: "m", Messages: []AnthropicMessage{{Role: "user", Content: []AnthropicContentBlock{{Type: "text", Text: "hi"}}}}}
	oar2, unsupported2 := a.TranslateAnthropicToOpenAI(ar2)
	if oar2 == nil || len(unsupported2) != 0 {
		t.Fatalf("bad translation: %+v %v", oar2, unsupported2)
	}
	if _, unsupported3 := a.TranslateAnthropicToOpenAI(nil); unsupported3 == nil || len(unsupported3) == 0 {
		t.Fatal("expected unsupported entries for nil request")
	}
}

func TestOpenAIResponsesAdapterTranslate(t *testing.T) {
	ra := newEchoRuntimeAdapter(&EchoOpenAIBackend{})
	a := newOpenAIResponsesAdapter(ra)
	ar := &AnthropicRequest{Model: "m", MaxTokens: 5, ToolChoice: "none", Stream: true, Messages: []AnthropicMessage{{Role: "user", Content: []AnthropicContentBlock{{Type: "text", Text: "hi"}}}}}
	req, unsupported := a.TranslateAnthropicToResponses(ar)
	if req == nil || len(unsupported) != 1 {
		t.Fatalf("bad translation: %+v %v", req, unsupported)
	}
	if !req.Stream || req.MaxOutputTokens != 5 || req.Model != "m" {
		t.Fatalf("bad request mapping: %+v", req)
	}
	ar2 := &AnthropicRequest{Model: "m", Messages: []AnthropicMessage{{Role: "user", Content: []AnthropicContentBlock{{Type: "text", Text: "hi"}}}}}
	req2, unsupported2 := a.TranslateAnthropicToResponses(ar2)
	if req2 == nil || len(unsupported2) != 0 {
		t.Fatalf("bad translation: %+v %v", req2, unsupported2)
	}
	if _, unsupported3 := a.TranslateAnthropicToResponses(nil); unsupported3 == nil || len(unsupported3) == 0 {
		t.Fatal("expected unsupported entries for nil request")
	}
}

func TestTemplateRegistry(t *testing.T) {
	r := newTemplateRegistry()
	tr := TemplateRecord{ModelID: "m1", ContentHash: "h1", TemplateContent: "T", Provenance: "p"}
	if err := r.RegisterTemplate("m1", tr); err != nil {
		t.Fatal(err)
	}
	if _, err := r.RegisterTemplate("", tr); err == nil {
		t.Fatal("expected error for empty model id")
	}
	got, err := r.LookupTemplate("m1")
	if err != nil || got.ContentHash != "h1" {
		t.Fatalf("bad lookup: %+v %v", got, err)
	}
	if _, err := r.LookupTemplate("nope"); err == nil {
		t.Fatal("expected error for unknown model")
	}
}

func TestToolCallParserRegistryAndStructuredParse(t *testing.T) {
	r := newToolCallParserRegistry()
	p := structuredToolCallParser{}
	if err := r.RegisterParser("llamacpp", p); err != nil {
		t.Fatal(err)
	}
	got, err := r.ParserFor("llamacpp")
	if err != nil || got != p {
		t.Fatalf("bad parser: %v %v", got, err)
	}
	if _, err := r.ParserFor("nope"); err == nil {
		t.Fatal("expected error for unknown runtime")
	}
	blocks := []AnthropicContentBlock{{Type: "tool_use", ID: "tu1", Name: "run_tests", Input: map[string]interface{}{"cmd": "ls"}}}
	calls, err := got.Parse(blocks)
	if err != nil || len(calls) != 1 || calls[0].ID != "tu1" || calls[0].Name != "run_tests" {
		t.Fatalf("bad calls: %+v %v", calls, err)
	}
	if _, err := got.Parse("the model said {\"a\":1}"); err == nil {
		t.Fatal("prose must not be parsed by the structured parser")
	}
}

func TestCapabilityNegotiator(t *testing.T) {
	n := newCapabilityNegotiator(map[string]bool{"m1": true})
	d, err := n.Negotiate("m1")
	if err != nil || !d.ClaudeCodeCertified {
		t.Fatalf("bad decision: %+v %v", d, err)
	}
	d2, err := n.Negotiate("m2")
	if err != nil || !d2.ChatOnly {
		t.Fatalf("bad decision: %+v %v", d2, err)
	}
}

func TestCompatibilityTestRunner(t *testing.T) {
	r := newCompatibilityTestRunner()
	if err := r.RunTest("m1", "stage1", true); err != nil {
		t.Fatal(err)
	}
	if err := r.RunTest("m1", "stage2", false); err != nil {
		t.Fatal(err)
	}
	tests, err := r.ListTests()
	if err != nil || len(tests) != 2 || tests[1].Passed != false {
		t.Fatalf("bad tests: %+v %v", tests, err)
	}
	if err := r.RunTest("", "stage", true); err == nil {
		t.Fatal("expected error for empty model id")
	}
}

func TestVLLMAnthropicAdapterImplementsInterface(t *testing.T) {
	ra := newEchoRuntimeAdapter(&EchoOpenAIBackend{})
	var v VLLMAnthropicAdapter = newVLLMAnthropicAdapter(ra, map[string]ToolCallParser{}, map[string]bool{})
	if _, err := v.ParserFor("m1"); err == nil {
		t.Fatal("expected error for unknown model parser")
	}
	if v.AutoToolChoice("m1") {
		t.Fatal("expected false for unknown model")
	}
}

func TestOpenAIChatCompletionsAdapterUnsupportedContentBlocks(t *testing.T) {
	ra := newEchoRuntimeAdapter(&EchoOpenAIBackend{})
	a := newOpenAIChatCompletionsAdapter(ra)
	ar := &AnthropicRequest{Model: "m", Messages: []AnthropicMessage{{Role: "user", Content: []AnthropicContentBlock{{Type: "image"}}}}}
	oar, unsupported := a.TranslateAnthropicToOpenAI(ar)
	if oar == nil {
		t.Fatal("expected translated request")
	}
	if len(unsupported) != 1 || !strings.Contains(unsupported[0], "image") {
		t.Fatalf("expected unsupported content block type image, got %v", unsupported)
	}
}

func TestOpenAIResponsesAdapterUnsupportedContentBlocks(t *testing.T) {
	ra := newEchoRuntimeAdapter(&EchoOpenAIBackend{})
	a := newOpenAIResponsesAdapter(ra)
	ar := &AnthropicRequest{Model: "m", Messages: []AnthropicMessage{{Role: "user", Content: []AnthropicContentBlock{{Type: "thinking"}}}}}
	_, unsupported := a.TranslateAnthropicToResponses(ar)
	if len(unsupported) != 1 || !strings.Contains(unsupported[0], "thinking") {
		t.Fatalf("expected unsupported content block type thinking, got %v", unsupported)
	}
}

func TestClaudeCompatibilityGateway(t *testing.T) {
	ra := newEchoRuntimeAdapter(&EchoOpenAIBackend{})
	neg := newCapabilityNegotiator(map[string]bool{"m1": true})
	g := newClaudeCompatibilityGateway(map[string]RuntimeAdapter{"m1": ra}, neg, map[string]bool{"tok": true})
	if !g.Authenticate("tok") {
		t.Fatal("expected valid profile token")
	}
	if g.Authenticate("bad") {
		t.Fatal("expected invalid profile token")
	}
	ad, err := g.Route("m1")
	if err != nil || ad == nil {
		t.Fatalf("route m1: %v", err)
	}
	if _, err := g.Route("nope"); err == nil {
		t.Fatal("expected route error for unknown model")
	}
	p, err := g.LookupModelProfile("m1")
	if err != nil || p.State != ClaudeCodeCertifiedProfile {
		t.Fatalf("bad profile: %+v %v", p, err)
	}
	p2, err := g.LookupModelProfile("m2")
	if err != nil || p2.State != ChatOnlyProfileState {
		t.Fatalf("bad profile: %+v %v", p2, err)
	}
	if err := g.EnforceCapability("m1", RequireAgent); err != nil {
		t.Fatal(err)
	}
	if err := g.EnforceCapability("m2", RequireAgent); err == nil {
		t.Fatal("expected enforcement error for uncertified model")
	}
	if err := g.EnforceCapability("m2", RequireBasic); err == nil {
		t.Fatal("expected enforcement error for chat-only model")
	}
}
