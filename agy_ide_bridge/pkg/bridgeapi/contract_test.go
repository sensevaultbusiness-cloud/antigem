package bridgeapi

import (
	"errors"
	"testing"
)

// fakeBridge implements BridgeAPI with concrete data so the contract is
// exercised, not just compile-checked.
type fakeBridge struct {
	summaries []ModelSummary
	details   map[string]*ModelDetails
	download  map[string]*DownloadInfo
	hosts     []Host
	runtimes  []Runtime
	compat    map[string]*CompatCheck
	searchErr error
}

func (f fakeBridge) Search(query string) ([]ModelSummary, error) {
	if f.searchErr != nil {
		return nil, f.searchErr
	}
	return f.summaries, nil
}

func (f fakeBridge) GetDetails(id string) (*ModelDetails, error) {
	if d, ok := f.details[id]; ok {
		return d, nil
	}
	return nil, errors.New("not found: " + id)
}

func (f fakeBridge) Download(id string) (*DownloadInfo, error) {
	if d, ok := f.download[id]; ok {
		return d, nil
	}
	return nil, errors.New("not found: " + id)
}

func (f fakeBridge) Install(id string) error { return nil }

func (f fakeBridge) ListHosts() ([]Host, error) { return f.hosts, nil }

func (f fakeBridge) ListRuntimes() ([]Runtime, error) { return f.runtimes, nil }

func (f fakeBridge) CheckAgentCompatibility(modelID string, agent string) (*CompatCheck, error) {
	if c, ok := f.compat[modelID]; ok {
		return c, nil
	}
	return nil, errors.New("unknown model: " + modelID)
}

var _ BridgeAPI = fakeBridge{}

func TestFakeBridgeContract(t *testing.T) {
	f := fakeBridge{
		summaries: []ModelSummary{{ID: "m1", Name: "llama", Runtime: "llamacpp", Artifact: "a.gguf", Host: "h1", Installed: true}},
		details:   map[string]*ModelDetails{"m1": {ID: "m1", Name: "llama", Runtime: "llamacpp", Host: "h1", Revision: "r1", Quantization: "Q4_K_M", Files: []string{"f.gguf"}}},
		download:  map[string]*DownloadInfo{"m1": {ModelID: "m1", URL: "https://x/m1.bin", SizeBytes: 10, Checksum: "abc"}},
		hosts:    []Host{{ID: "h1", Kind: "workstation", Label: "WS"}},
		runtimes: []Runtime{{ID: "llamacpp", Kind: "local", Label: "llama.cpp"}},
		compat:   map[string]*CompatCheck{"m1": {ModelID: "m1", Agent: "claude-code", Compatible: true}},
	}
	api := BridgeAPI(f)

	summaries, err := api.Search("llama")
	if err != nil || len(summaries) != 1 || summaries[0].ID != "m1" || !summaries[0].Installed {
		t.Fatalf("Search: %+v err=%v", summaries, err)
	}
	d, err := api.GetDetails("m1")
	if err != nil || d == nil || d.Revision != "r1" || len(d.Files) != 1 {
		t.Fatalf("GetDetails: %+v err=%v", d, err)
	}
	if _, err := api.GetDetails("nope"); err == nil {
		t.Fatal("GetDetails(nope) expected error")
	}
	dl, err := api.Download("m1")
	if err != nil || dl == nil || dl.SizeBytes != 10 || dl.Checksum != "abc" {
		t.Fatalf("Download: %+v err=%v", dl, err)
	}
	if err := api.Install("m1"); err != nil {
		t.Fatalf("Install: %v", err)
	}
	hosts, err := api.ListHosts()
	if err != nil || len(hosts) != 1 || hosts[0].Kind != "workstation" {
		t.Fatalf("ListHosts: %+v err=%v", hosts, err)
	}
	runtimes, err := api.ListRuntimes()
	if err != nil || len(runtimes) != 1 || runtimes[0].ID != "llamacpp" {
		t.Fatalf("ListRuntimes: %+v err=%v", runtimes, err)
	}
	cc, err := api.CheckAgentCompatibility("m1", "claude-code")
	if err != nil || cc == nil || !cc.Compatible || cc.Agent != "claude-code" {
		t.Fatalf("CheckAgentCompatibility: %+v err=%v", cc, err)
	}
	if _, err := api.CheckAgentCompatibility("unknown", "claude-code"); err == nil {
		t.Fatal("CheckAgentCompatibility(unknown) expected error")
	}
	// error path: Search fails (separate instance; the interface copy is immutable)
	errApi := BridgeAPI(fakeBridge{searchErr: errors.New("boom")})
	if _, err := errApi.Search("x"); err == nil {
		t.Fatal("Search error path expected error")
	}
}
