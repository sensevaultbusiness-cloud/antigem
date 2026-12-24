package claudecode

import (
	"encoding/json"
	"strings"
)

// AnthropicRequestToOpenAIRequest converts an Anthropic Messages request to an OpenAI Chat Completions request.
func AnthropicRequestToOpenAIRequest(ar *AnthropicRequest) *OpenAIRequest {
	if ar == nil {
		return nil
	}
	out := &OpenAIRequest{
		Model:      ar.Model,
		MaxTokens:  ar.MaxTokens,
		Stream:     ar.Stream,
		Temperature: ar.Temperature,
		TopP:       ar.TopP,
	}
	for _, m := range ar.Messages {
		om := OpenAIChainMessage{Role: m.Role}
		var parts []OpenAIContentPart
		for _, b := range m.Content {
			switch b.Type {
			case "text":
				parts = append(parts, OpenAIContentPart{Type: "text", Text: b.Text})
			case "tool_use":
				tc := OpenAIToolCall{ID: b.ID, Type: "function"}
				tc.Function.Name = b.Name
				tc.Function.Arguments = marshalMap(b.Input)
				parts = append(parts, OpenAIContentPart{Type: "tool_call", ToolCall: &tc})
			case "tool_result":
				// A tool result ends the current message; emit a tool message.
				if len(parts) > 0 {
					om.Content = parts
					out.Messages = append(out.Messages, om)
					om = OpenAIChainMessage{Role: "tool"}
				}
				om.ToolCallID = b.ToolUseID
				om.Content = redactToolResult(b.Content)
				parts = nil
			}
		}
		if om.Role != "tool" {
			if len(parts) > 0 {
				if len(parts) == 1 && parts[0].Type == "text" {
					om.Content = parts[0].Text
				} else {
					om.Content = parts
				}
			}
		}
		out.Messages = append(out.Messages, om)
	}
	if len(ar.System) > 0 {
		var sysText strings.Builder
		for _, b := range ar.System {
			if b.Type == "text" {
				sysText.WriteString(b.Text)
			}
		}
		if sysText.Len() > 0 {
			out.Messages = append(out.Messages, OpenAIChainMessage{Role: "system", Content: sysText.String()})
		}
	}
	for _, t := range ar.Tools {
		od := OpenAIToolDefinition{}
		od.Type = "function"
		od.Function.Name = t.Name
		od.Function.Description = t.Description
		od.Function.Parameters = t.InputSchema
		out.Tools = append(out.Tools, od)
	}
	switch ar.ToolChoice {
	case "", "auto":
		out.ToolChoice = "auto"
	case "any":
		out.ToolChoice = "auto"
	case "none":
		out.ToolChoice = "none"
	case "tool":
		out.ToolChoice = "function"
	}
	if len(ar.StopSequences) > 0 {
		out.Stop = ar.StopSequences
	}
	return out
}

// marshalMap converts a map to a JSON string (arguments for tool calls).
func marshalMap(m map[string]interface{}) string {
	if m == nil {
		return "{}"
	}
	b, err := json.Marshal(m)
	if err != nil {
		return "{}"
	}
	return string(b)
}

// redactToolResult normalizes a tool result content to a JSON-safe value.
func redactToolResult(content interface{}) interface{} {
	if s, ok := content.(string); ok {
		return s
	}
	return content
}

// convertAnthropicContentBlocks converts Anthropic content blocks to Anthropic response content blocks.
func convertAnthropicContentBlocks(parts []OpenAIContentPart) []AnthropicContentBlock {
	var out []AnthropicContentBlock
	for _, p := range parts {
		switch p.Type {
		case "text":
			out = append(out, AnthropicContentBlock{Type: "text", Text: p.Text})
		case "tool_call":
			if p.ToolCall != nil {
				input := map[string]interface{}{}
				// arguments are a JSON string; best-effort parse.
				if m := parseMap(p.ToolCall.Function.Arguments); m != nil {
					input = m
				} else {
					input["raw"] = p.ToolCall.Function.Arguments
				}
				out = append(out, AnthropicContentBlock{Type: "tool_use", ID: p.ToolCall.ID, Name: p.ToolCall.Function.Name, Input: input})
			}
		}
	}
	return out
}

// parseMap parses a JSON object string.
func parseMap(s string) map[string]interface{} {
	var m map[string]interface{}
	if err := json.Unmarshal([]byte(s), &m); err != nil || m == nil {
		return nil
	}
	return m
}

// OpenAIResponseToAnthropicResponse converts an OpenAI Chat Completions response to an Anthropic Messages response.
func OpenAIResponseToAnthropicResponse(orc *OpenAIResponse) *AnthropicResponse {
	if orc == nil || len(orc.Choices) == 0 {
		return nil
	}
	choice := orc.Choices[0]
	resp := &AnthropicResponse{
		ID:    "msg_" + orc.ID,
		Type:  "message",
		Role:  "assistant",
		Model: orc.Model,
		Usage: Usage{
			InputTokens:    orc.Usage.PromptTokens,
			OutputTokens:   orc.Usage.CompletionTokens,
			TotalTokens:    orc.Usage.TotalTokens,
		},
	}
	msg := choice.Message
	switch c := msg.Content.(type) {
	case string:
		resp.Content = []AnthropicContentBlock{{Type: "text", Text: c}}
	case []OpenAIContentPart:
		resp.Content = convertAnthropicContentBlocks(c)
	case OpenAIChainMessage:
		resp.Content = convertAnthropicContentBlocks(nil)
	}
	switch choice.FinishReason {
	case "stop":
		resp.StopReason = "end_turn"
	case "length":
		resp.StopReason = "max_tokens"
	case "tool_calls":
		resp.StopReason = "tool_use"
	case "content_filter":
		resp.StopReason = "end_turn"
	default:
		resp.StopReason = "end_turn"
	}
	return resp
}
