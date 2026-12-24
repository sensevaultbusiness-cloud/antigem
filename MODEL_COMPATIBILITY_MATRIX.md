# Model Compatibility Matrix

Provenance: contract-derived (spec G-H.4 compatibility state machine, G-H.8 adapter targets).
No live runtime, adapter or Claude Code CLI was run in this environment.

| Model | Source | Runtime | Adapter | Protocol route | Tool calling | Streaming | Vision | Reasoning | Parallel tools | State |
|---|---|---|---|---|---|---|---|---|---|---|---|
| GLM 4.5 | ModelScope | llama.cpp (GGUF) | llama.cpp | native /v1/messages | adapter-assisted (structured parser) | yes | no | no | no | DOWNLOADABLE |
| Llama 3.2 3B | Hugging Face Hub | llama.cpp (GGUF) | llama.cpp | native /v1/messages | adapter-assisted (structured parser) | yes | no | no | no | DOWNLOADABLE |
| Qwen 2.5 7B | Hugging Face Hub | Ollama | Ollama | native /v1/messages | adapter-assisted | yes | no | no | no | DOWNLOADABLE |
| DeepSeek R1 Distill Qwen | Unsloth | vLLM | vLLM | translated to OpenAI dialect | adapter-assisted (model-specific parser) | yes | no | no | no | DOWNLOADABLE |
| Chat-only GGUF (no template) | User-added | llama.cpp | llama.cpp | none | unavailable | no | no | no | no | CHAT_ONLY |
| LiteRT-LM chat-only model | LiteRT-LM | LiteRT-LM | LiteRT-LM | none | unavailable | no | no | no | no | CHAT_ONLY |

State machine (spec G-H.4): DISCOVERED, DOWNLOADABLE, DOWNLOADED, INTEGRITY_VERIFIED, RUNTIME_LOADABLE, HARDWARE_FIT, ANTHROPIC_API_COMPATIBLE, CLAUDE_CODE_BASIC, CLAUDE_CODE_AGENT, CLAUDE_CODE_CERTIFIED, CHAT_ONLY, INCOMPATIBLE, GATED_OR_LICENSE_RESTRICTED.
Only CLAUDE_CODE_CERTIFIED may show the primary "Claude Code Ready" badge.
