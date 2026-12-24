package claudecode

import (
	"encoding/json"
	"testing"
)

func TestAnthropicRequestToOpenAIRequest(t *testing.T) {
	ar := &AnthropicRequest{
		Model:     "claude-3",
		MaxTokens: 100,
		System:    []AnthropicContentBlock{{Type: "text", Text: "be brief"}},
		Messages: []AnthropicMessage{
			{Role: "user", Content: []AnthropicContentBlock{{Type: "text", Text: "hi"}}},
		},
		Tools:      []AnthropicTool{{Name: "t1", Description: "d", InputSchema: map[string]interface{}{"type": "object"}}},
		ToolChoice: "tool",
		StopSequences: []string{"\n\n"},
	}
	oar := AnthropicRequestToOpenAIRequest(ar)
	if oar.Model != "claude-3" || oar.MaxTokens != 100 || oar.ToolChoice != "function" {
		t.Fatalf("bad mapping: %+v", oar)
	}
	if len(oar.Tools) != 1 || oar.Tools[0].Function.Name != "t1" {
		t.Fatalf("tools not mapped: %+v", oar.Tools)
	}
	if len(oar.Stop) != 1 || oar.Stop[0] != "\n\n" {
		t.Fatalf("stop not mapped: %v", oar.Stop)
	}
	if len(oar.Messages) != 2 {
		t.Fatalf("expected system + user messages, got %d", len(oar.Messages))
	}
	if oar.Messages[0].Role != "system" || oar.Messages[0].Content != "be brief" {
		t.Fatalf("system message wrong: %+v", oar.Messages[0])
	}
}

func TestOpenAIResponseToAnthropicResponse(t *testing.T) {
	orc := &OpenAIResponse{
		ID:    "chatcmpl-1",
		Model: "m",
		Choices: []OpenAIChoice{{
			Index:        0,
			FinishReason: "stop",
			Message: OpenAIChainMessage{
				Role:    "assistant",
				Content: "hello",
			},
		}},
		Usage: OpenAIUsage{PromptTokens: 5, CompletionTokens: 2, TotalTokens: 7},
	}
	resp := OpenAIResponseToAnthropicResponse(orc)
	if resp == nil || resp.ID != "msg_chatcmpl-1" {
		t.Fatalf("bad response: %+v", resp)
	}
	if len(resp.Content) != 1 || resp.Content[0].Type != "text" || resp.Content[0].Text != "hello" {
		t.Fatalf("bad content: %+v", resp.Content)
	}
	if resp.StopReason != "end_turn" {
		t.Fatalf("stop reason: %s", resp.StopReason)
	}
	if resp.Usage.InputTokens != 5 || resp.Usage.OutputTokens != 2 || resp.Usage.TotalTokens != 7 {
		t.Fatalf("usage: %+v", resp.Usage)
	}
	b, err := json.Marshal(resp)
	if err != nil {
		t.Fatal(err)
	}
	t.Log(string(b))
}

func TestAnthropicSSEEvents(t *testing.T) {
	resp := &AnthropicResponse{ID: "msg_1", Model: "m", Content: []AnthropicContentBlock{{Type: "text", Text: "hi"}}}
	events := AnthropicSSEEvents(resp)
	if len(events) < 5 {
		t.Fatalf("expected at least message_start, content_block_start/delta/stop and message_stop, got %d", len(events))
	}
	if events[0].Type != "message_start" {
		t.Fatalf("first event = %s", events[0].Type)
	}
	if events[len(events)-1].Type != "message_stop" {
		t.Fatalf("last event = %s", events[len(events)-1].Type)
	}
	foundBlockStart, foundBlockDelta, foundBlockStop := false, false, false
	for _, ev := range events {
		switch ev.Type {
		case "content_block_start":
			foundBlockStart = true
		case "content_block_delta":
			foundBlockDelta = true
		case "content_block_stop":
			foundBlockStop = true
		}
	}
	if !foundBlockStart || !foundBlockDelta || !foundBlockStop {
		t.Fatal("missing content block start/delta/stop events")
	}
}
