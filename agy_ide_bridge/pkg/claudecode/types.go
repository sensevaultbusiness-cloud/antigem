package claudecode

// Anthropic Messages API contract types (spec Feature G-H.2).

// AnthropicContentBlock is a content block in an Anthropic Messages request or response.
type AnthropicContentBlock struct {
	Type  string                 `json:"type"` // "text", "tool_use", "tool_result", "image"
	Text  string                 `json:"text,omitempty"`
	ID    string                 `json:"id,omitempty"`
	Name  string                 `json:"name,omitempty"`
	Input map[string]interface{} `json:"input,omitempty"`
	ToolUseID string          `json:"tool_use_id,omitempty"`
	Content interface{}      `json:"content,omitempty"`
}

// AnthropicMessage is a message in an Anthropic Messages request.
type AnthropicMessage struct {
	Role    string                 `json:"role"` // "user" or "assistant"
	Content []AnthropicContentBlock `json:"content"`
}

// AnthropicTool is a tool definition in an Anthropic Messages request.
type AnthropicTool struct {
	Name        string                 `json:"name"`
	Description string                 `json:"description"`
	InputSchema map[string]interface{} `json:"input_schema"`
}

// AnthropicRequest is the Anthropic /v1/messages request.
type AnthropicRequest struct {
	Model         string                 `json:"model"`
	MaxTokens     int                    `json:"max_tokens"`
	Stream        bool                   `json:"stream"`
	System        []AnthropicContentBlock `json:"system,omitempty"`
	Messages      []AnthropicMessage     `json:"messages"`
	Tools         []AnthropicTool        `json:"tools,omitempty"`
	ToolChoice    string                 `json:"tool_choice,omitempty"` // "auto", "any", "none", "tool"
	Temperature   float64                `json:"temperature,omitempty"`
	TopP          float64                `json:"top_p,omitempty"`
	StopSequences []string                `json:"stop_sequences,omitempty"`
	Metadata      map[string]interface{} `json:"metadata,omitempty"`
}

// AnthropicResponse is the Anthropic Messages response (non-streaming).
type AnthropicResponse struct {
	ID         string                 `json:"id"`
	Type       string                 `json:"type"` // "message"
	Role       string                 `json:"role"` // "assistant"
	Model      string                 `json:"model"`
	Content    []AnthropicContentBlock `json:"content"`
	StopReason string                 `json:"stop_reason,omitempty"`
	StopSequence *string              `json:"stop_sequence,omitempty"`
	Usage      Usage                  `json:"usage"`
}

// Usage is token usage in both API dialects.
type Usage struct {
	InputTokens    int `json:"input_tokens,omitempty"`
	OutputTokens   int `json:"output_tokens,omitempty"`
	PromptTokens   int `json:"prompt_tokens,omitempty"`
	CompletionTokens int `json:"completion_tokens,omitempty"`
	TotalTokens    int `json:"total_tokens,omitempty"`
}

// OpenAIChainMessage is a message in an OpenAI Chat Completions request or response.
type OpenAIChainMessage struct {
	Role    string      `json:"role"` // "system", "user", "assistant", "tool"
	Content interface{} `json:"content"` // string or []OpenAIContentPart
	ToolCallID string `json:"tool_call_id,omitempty"`
}

// OpenAIContentPart is a content part in an OpenAI message.
type OpenAIContentPart struct {
	Type string `json:"type"` // "text", "tool_call"
	Text string `json:"text,omitempty"`
	ToolCall *OpenAIToolCall `json:"tool_call,omitempty"`
}

// OpenAIToolCall is a tool call in an OpenAI response message.
type OpenAIToolCall struct {
	ID   string `json:"id"`
	Type string `json:"type"` // "function"
	Function struct {
		Name      string `json:"name"`
		Arguments string `json:"arguments"`
	} `json:"function"`
}

// OpenAIToolDefinition is a tool in an OpenAI request.
type OpenAIToolDefinition struct {
	Type string `json:"type"` // "function"
	Function struct {
		Name        string                 `json:"name"`
		Description string                 `json:"description"`
		Parameters  map[string]interface{} `json:"parameters"`
	} `json:"function"`
}

// OpenAIRequest is the OpenAI Chat Completions request.
type OpenAIRequest struct {
	Model     string              `json:"model"`
	Messages  []OpenAIChainMessage `json:"messages"`
	Tools     []OpenAIToolDefinition `json:"tools,omitempty"`
	ToolChoice string             `json:"tool_choice,omitempty"` // "none", "auto", "required", "function"
	MaxTokens int                 `json:"max_tokens,omitempty"`
	Temperature float64           `json:"temperature,omitempty"`
	TopP      float64             `json:"top_p,omitempty"`
	Stop      []string            `json:"stop,omitempty"`
	Stream    bool               `json:"stream"`
}

// OpenAIResponse is the OpenAI Chat Completions response (non-streaming).
type OpenAIResponse struct {
	ID      string        `json:"id"`
	Object  string        `json:"object"` // "chat.completion"
	Model   string        `json:"model"`
	Choices []OpenAIChoice `json:"choices"`
	Usage   OpenAIUsage   `json:"usage,omitempty"`
}

// OpenAIChoice is one choice in an OpenAI response.
type OpenAIChoice struct {
	Index        int            `json:"index"`
	Message      OpenAIChainMessage `json:"message"`
	FinishReason string        `json:"finish_reason"`
}

// OpenAIUsage is token usage in OpenAI responses.
type OpenAIUsage struct {
	PromptTokens     int `json:"prompt_tokens"`
	CompletionTokens int `json:"completion_tokens"`
	TotalTokens      int `json:"total_tokens"`
}
