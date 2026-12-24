package buildtest

import (
	"os"
	"path/filepath"
	"testing"
)

func toolByName(t *testing.T, name string) Tool {
	t.Helper()
	tool, ok := GetTool(name)
	if !ok || tool == nil {
		t.Fatalf("tool %s not found", name)
	}
	return tool
}

func TestListToolsContainsAllOrchestratorTools(t *testing.T) {
	names := ListTools()
	want := []string{"project_detect", "project_scan", "dependency_audit", "run_lint", "run_unit_tests", "build_android_debug", "build_android_release", "build_web", "build_flutter", "build_react_native", "install_apk", "run_android_ui_tests", "run_web_ui_tests", "collect_device_logs", "verify_apk", "export_build_report"}
	if len(names) != len(want) {
		t.Fatalf("got %d tools: %v", len(names), names)
	}
	for _, w := range want {
		found := false
		for _, n := range names {
			if n == w {
				found = true
			}
		}
		if !found {
			t.Errorf("missing tool %s", w)
		}
	}
}

func TestGetTool(t *testing.T) {
	tool, ok := GetTool("project_detect")
	if !ok || tool == nil {
		t.Fatal("project_detect not found")
	}
	if tool.Name() != "project_detect" || tool.Description() == "" {
		t.Fatalf("bad tool: %v %v", tool.Name(), tool.Description())
	}
	if _, ok := GetTool("nope"); ok {
		t.Fatal("unexpected tool")
	}
}

func TestProjectDetect(t *testing.T) {
	dir := t.TempDir()
	for _, m := range []string{"go.mod", "build.gradle.kts"} {
		if err := os.WriteFile(filepath.Join(dir, m), []byte("x"), 0644); err != nil {
			t.Fatal(err)
		}
	}
	out, err := toolByName(t, "project_detect").Run(map[string]string{"project": dir})
	if err != nil {
		t.Fatal(err)
	}
	if out != "project markers: go.mod, build.gradle.kts" {
		t.Fatalf("bad output: %s", out)
	}
}

func TestProjectScan(t *testing.T) {
	dir := t.TempDir()
	os.WriteFile(filepath.Join(dir, "a.kt"), []byte("x"), 0644)
	os.WriteFile(filepath.Join(dir, "b.go"), []byte("x"), 0644)
	os.WriteFile(filepath.Join(dir, "c.js"), []byte("x"), 0644)
	out, err := toolByName(t, "project_scan").Run(map[string]string{"project": dir})
	if err != nil {
		t.Fatal(err)
	}
	if out != "source=2 web=1" {
		t.Fatalf("bad output: %s", out)
	}
}

func TestExportBuildReport(t *testing.T) {
	out := filepath.Join(t.TempDir(), "report.json")
	res, err := toolByName(t, "export_build_report").Run(map[string]string{"output": out})
	if err != nil {
		t.Fatal(err)
	}
	if res != out {
		t.Fatalf("bad path %s", res)
	}
	data, err := os.ReadFile(out)
	if err != nil {
		t.Fatal(err)
	}
	if string(data) == "" {
		t.Fatal("empty report")
	}
}
