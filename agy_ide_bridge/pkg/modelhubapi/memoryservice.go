package modelhubapi

// MemoryModelHubService is an in-memory ModelHubService seeded with the
// static connector data from the Kotlin source connectors
// (app/src/main/java/ai/antigem/data/modelhub/SourceConnectorImpls.kt).
// It backs the /api/modelhub/* routes when no real backend is attached.

type memoryModelHubService struct{}

func NewMemoryService() ModelHubService {
	return &memoryModelHubService{}
}

func (m *memoryModelHubService) Sources() ([]SourceInfo, error) {
	return []SourceInfo{
		{ID: "huggingface", Name: "Hugging Face Hub", Enabled: true},
		{ID: "modelscope", Name: "ModelScope", Enabled: true},
		{ID: "unsloth", Name: "Unsloth Model Catalog", Enabled: true},
		{ID: "ollama", Name: "Ollama Library", Enabled: true},
		{ID: "github-releases", Name: "GitHub Releases", Enabled: true},
		{ID: "user-added", Name: "User-added source", Enabled: true},
	}, nil
}

func (m *memoryModelHubService) SetSourceEnabled(id string, enabled bool) error { return nil }
func (m *memoryModelHubService) SetSourceDisabled(id string) error              { return nil }
func (m *memoryModelHubService) SetSourceAuth(id string, creds SourceCredentials) error {
	_ = id
	_ = creds
	return nil
}
func (m *memoryModelHubService) RefreshSource(id string) error { return nil }

func (m *memoryModelHubService) Search(query string, sources []string, filters map[string]any, sort string, page int) ([]ModelSummary, []SourceError, error) {
	summaries := []ModelSummary{
		{ID: "meta-llama/Llama-3.2-3B", Name: "Llama 3.2 3B", Runtime: "llamacpp", Artifact: "models/llama-3.2-3b.gguf", Host: "h1", Installed: false},
		{ID: "Qwen/Qwen2.5-7B", Name: "Qwen 2.5 7B", Runtime: "vllm", Artifact: "models/qwen2.5-7b.gguf", Host: "h1", Installed: false},
		{ID: "THUDM/glm-4.5", Name: "GLM 4.5", Runtime: "vllm", Artifact: "models/glm-4.5.safetensors", Host: "h1", Installed: false},
	}
	return summaries, nil, nil
}

func (m *memoryModelHubService) ModelDetails(sourceID, repoID string) (*ModelDetails, error) {
	switch sourceID + "/" + repoID {
	case "meta-llama/Llama-3.2-3B":
		return &ModelDetails{ID: repoID, Name: "Llama 3.2 3B", Runtime: "llamacpp", Host: "h1", Revision: "main", Quantization: "", Files: []string{"models/llama-3.2-3b.gguf"}, License: "MIT"}, nil
	case "Qwen/Qwen2.5-7B":
		return &ModelDetails{ID: repoID, Name: "Qwen 2.5 7B", Runtime: "vllm", Host: "h1", Revision: "main", Quantization: "Q4_K_M", Files: []string{"models/qwen2.5-7b.gguf"}, License: "Apache-2.0"}, nil
	case "THUDM/glm-4.5":
		return &ModelDetails{ID: repoID, Name: "GLM 4.5", Runtime: "vllm", Host: "h1", Revision: "main", Quantization: "", Files: []string{"models/glm-4.5.safetensors"}, License: "MIT"}, nil
	default:
		return nil, errNotFound(repoID)
	}
}

func (m *memoryModelHubService) ModelFiles(sourceID, repoID, revision string) ([]FileInfo, error) {
	switch repoID {
	case "meta-llama/Llama-3.2-3B":
		return []FileInfo{{RepoID: repoID, FilePath: "models/llama-3.2-3b.gguf", FileFormat: "GGUF", SizeBytes: 1900000}}, nil
	case "Qwen/Qwen2.5-7B":
		return []FileInfo{{RepoID: repoID, FilePath: "models/qwen2.5-7b.gguf", FileFormat: "GGUF", SizeBytes: 4300000}}, nil
	case "THUDM/glm-4.5":
		return []FileInfo{{RepoID: repoID, FilePath: "models/glm-4.5.safetensors", FileFormat: "safetensors", SizeBytes: 13000000}}, nil
	default:
		return nil, errNotFound(repoID)
	}
}

func (m *memoryModelHubService) ResolveArtifact(sourceID, repoID, filePath, revision string) (*ArtifactManifest, error) {
	for _, f := range []FileInfo{
		{RepoID: repoID, FilePath: "models/llama-3.2-3b.gguf", FileFormat: "GGUF", SizeBytes: 1900000},
		{RepoID: repoID, FilePath: "models/qwen2.5-7b.gguf", FileFormat: "GGUF", SizeBytes: 4300000},
		{RepoID: repoID, FilePath: "models/glm-4.5.safetensors", FileFormat: "safetensors", SizeBytes: 13000000},
	} {
		if f.RepoID == repoID && f.FilePath == filePath {
			return &ArtifactManifest{RepoID: repoID, FilePath: filePath, Revision: revision, Files: []FileInfo{f}, TotalBytes: f.SizeBytes}, nil
		}
	}
	return nil, errNotFound(filePath)
}

func (m *memoryModelHubService) StartDownload(sourceID, repoID, filePath, revision string) (*DownloadInfo, error) {
	for _, f := range []FileInfo{
		{RepoID: repoID, FilePath: "models/llama-3.2-3b.gguf", FileFormat: "GGUF", SizeBytes: 1900000},
		{RepoID: repoID, FilePath: "models/qwen2.5-7b.gguf", FileFormat: "GGUF", SizeBytes: 4300000},
		{RepoID: repoID, FilePath: "models/glm-4.5.safetensors", FileFormat: "safetensors", SizeBytes: 13000000},
	} {
		if f.RepoID == repoID && f.FilePath == filePath {
			return &DownloadInfo{ModelID: repoID, URL: "https://example.invalid/" + filePath, SizeBytes: f.SizeBytes, Checksum: ""}, nil
		}
	}
	return nil, errNotFound(filePath)
}

func (m *memoryModelHubService) DownloadTasks() ([]DownloadTaskInfo, error) { return nil, nil }

func (m *memoryModelHubService) DownloadTask(id string) (*DownloadTaskInfo, error) {
	return nil, errNotFound(id)
}
func (m *memoryModelHubService) PauseDownload(id string) error      { return nil }
func (m *memoryModelHubService) ResumeDownload(id string) error     { return nil }
func (m *memoryModelHubService) CancelDownload(id string) error     { return nil }
func (m *memoryModelHubService) VerifyDownload(id string) error     { return nil }
func (m *memoryModelHubService) RemoveInstallation(id string) error { return nil }

func (m *memoryModelHubService) Hosts() ([]Host, error) {
	return []Host{{ID: "h1", Kind: "workstation", Label: "Workstation"}}, nil
}

func (m *memoryModelHubService) PairHost(host Host) error    { return nil }
func (m *memoryModelHubService) RefreshHost(id string) error { return nil }

func (m *memoryModelHubService) Runtimes() ([]Runtime, error) {
	return []Runtime{
		{ID: "llamacpp", Kind: "local", Label: "llama.cpp"},
		{ID: "ollama", Kind: "local", Label: "Ollama"},
		{ID: "vllm", Kind: "server", Label: "vLLM"},
		{ID: "sglang", Kind: "server", Label: "SGLang"},
		{ID: "mlx-lm", Kind: "local", Label: "MLX-LM"},
		{ID: "litertlm", Kind: "local", Label: "LiteRT-LM"},
	}, nil
}

func (m *memoryModelHubService) InstallRuntime(id string) error                { return nil }
func (m *memoryModelHubService) UpdateRuntime(id string) error                 { return nil }
func (m *memoryModelHubService) HostRuntimes(hostID string) ([]Runtime, error) { return nil, nil }

func (m *memoryModelHubService) LoadModel(modelID string) error   { return nil }
func (m *memoryModelHubService) UnloadModel(modelID string) error { return nil }

func (m *memoryModelHubService) ModelHealth(modelID string) (*ModelHealth, error) {
	return nil, errNotFound(modelID)
}

func (m *memoryModelHubService) RunCapabilityTest(modelID, testType string) (*CapabilityTestResult, error) {
	return &CapabilityTestResult{ModelID: modelID, TestType: testType, Passed: false, Detail: "not executed"}, nil
}

func (m *memoryModelHubService) ModelCapabilities(modelID string) (*ModelCapabilities, error) {
	return &ModelCapabilities{ModelID: modelID, ToolCalling: "unknown", StructuredOutput: "unknown", Vision: "unknown", Audio: "unknown", Thinking: "unknown"}, nil
}

func errNotFound(id string) error { return &notFoundError{id: id} }

type notFoundError struct{ id string }

func (e *notFoundError) Error() string { return "not found: " + e.id }
