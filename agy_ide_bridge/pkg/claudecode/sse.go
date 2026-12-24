package claudecode

import (
	"encoding/json"
	"fmt"
	"io"
)

// SSEEvent is a single Anthropic SSE stream event.
type SSEEvent struct {
	Type string      `json:"type"`
	Data interface{} `json:"data"`
}

// WriteSSE writes one event in Anthropic SSE wire format.
func WriteSSE(w io.Writer, ev SSEEvent) error {
	data, err := json.Marshal(ev.Data)
	if err != nil {
		return err
	}
	if _, err := fmt.Fprintf(w, "event: %s\ndata: %s\n\n", ev.Type, string(data)); err != nil {
		return err
	}
	return nil
}

// AnthropicSSEEvents converts a non-streaming Anthropic response into SSE events.
func AnthropicSSEEvents(resp *AnthropicResponse) []SSEEvent {
	if resp == nil {
		return nil
	}
	events := []SSEEvent{}
	events = append(events, SSEEvent{Type: "message_start", Data: map[string]interface{}{
		"type": "message_start",
		"message": map[string]interface{}{
			"id": resp.ID,
			"type": "message",
			"role": "assistant",
			"model": resp.Model,
		},
	}})
	for _, b := range resp.Content {
		switch b.Type {
		case "text":
			events = append(events, SSEEvent{Type: "content_block_start", Data: map[string]interface{}{
				"type": "content_block_start",
				"index": 0,
				"content_block": map[string]interface{}{"type": "text"},
			}})
			events = append(events, SSEEvent{Type: "content_block_delta", Data: map[string]interface{}{
				"type": "content_block_delta",
				"index": 0,
				"delta": map[string]interface{}{"type": "text_delta", "text": b.Text},
			}})
			events = append(events, SSEEvent{Type: "content_block_stop", Data: map[string]interface{}{
				"type": "content_block_stop",
				"index": 0,
			}})
		case "tool_use":
			events = append(events, SSEEvent{Type: "content_block_start", Data: map[string]interface{}{
				"type": "content_block_start",
				"index": 0,
				"content_block": map[string]interface{}{"type": "tool_use", "id": b.ID, "name": b.Name},
			}})
			args, _ := json.Marshal(b.Input)
			events = append(events, SSEEvent{Type: "content_block_delta", Data: map[string]interface{}{
				"type": "content_block_delta",
				"index": 0,
				"delta": map[string]interface{}{"type": "input_json_delta", "partial_json": string(args)},
			}})
			events = append(events, SSEEvent{Type: "content_block_stop", Data: map[string]interface{}{
				"type": "content_block_stop",
				"index": 0,
			}})
		}
	}
	if resp.StopReason != "" {
		events = append(events, SSEEvent{Type: "message_delta", Data: map[string]interface{}{
			"type": "message_delta",
			"delta": map[string]interface{}{"stop_reason": resp.StopReason},
			"usage": map[string]interface{}{"output_tokens": 1},
		}})
	}
	events = append(events, SSEEvent{Type: "message_stop", Data: map[string]interface{}{"type": "message_stop"}})
	return events
}
