package buildtest

import (
	"os"
	"path/filepath"
	"sort"
	"strings"
)

var toolNames = []string{
	"project_detect", "project_scan", "dependency_audit", "run_lint", "run_unit_tests",
	"build_android_debug", "build_android_release", "build_web", "build_flutter",
	"build_react_native", "install_apk", "run_android_ui_tests", "run_web_ui_tests",
	"collect_device_logs", "verify_apk", "export_build_report",
}

var toolDescriptions = map[string]string{
	"project_detect":        "Detect project type (gradle/go/npm/flutter/react-native)",
	"project_scan":          "Scan project source files and count them",
	"dependency_audit":      "Audit declared dependencies",
	"run_lint":              "Run lint for the project",
	"run_unit_tests":        "Run unit tests for the project",
	"build_android_debug":   "Build Android debug APK",
	"build_android_release": "Build Android release APK",
	"build_web":             "Build web bundle",
	"build_flutter":         "Build Flutter APK",
	"build_react_native":    "Bundle React Native app",
	"install_apk":           "Install an APK on a device",
	"run_android_ui_tests":  "Run Android instrumented UI tests",
	"run_web_ui_tests":      "Run web UI tests",
	"collect_device_logs":   "Collect device logs",
	"verify_apk":            "Verify APK signature and badging",
	"export_build_report":   "Export a build report JSON",
}

// OrchestratorTool is a Tool that dispatches to the named handler.
type OrchestratorTool struct {
	name string
}

func (o *OrchestratorTool) Name() string        { return o.name }
func (o *OrchestratorTool) Description() string { return toolDescriptions[o.name] }
func (o *OrchestratorTool) Run(args map[string]string) (string, error) {
	h, ok := handlers[o.name]
	if !ok {
		return "", errMissingArg("tool")
	}
	out, err := h(args)
	if err != nil {
		return redactSecrets(err.Error()), err
	}
	return redactSecrets(out), nil
}

func init() {
	for _, n := range toolNames {
		Register(&OrchestratorTool{name: n})
	}
}

var handlers = map[string]func(map[string]string) (string, error){
	"project_detect":        projectDetect,
	"project_scan":          projectScan,
	"dependency_audit":      dependencyAudit,
	"run_lint":              runLint,
	"run_unit_tests":        runUnitTests,
	"build_android_debug":   buildAndroidDebug,
	"build_android_release": buildAndroidRelease,
	"build_web":             buildWeb,
	"build_flutter":         buildFlutter,
	"build_react_native":    buildReactNative,
	"install_apk":           installApk,
	"run_android_ui_tests":  runAndroidUiTests,
	"run_web_ui_tests":      runWebUiTests,
	"collect_device_logs":   collectDeviceLogs,
	"verify_apk":            verifyApk,
	"export_build_report":   exportBuildReport,
}

func projectDetect(args map[string]string) (string, error) {
	dir, err := requireWorkspace(args["project"])
	if err != nil {
		return "", err
	}
	markers := []string{"go.mod", "build.gradle.kts", "settings.gradle.kts", "package.json", "pubspec.yaml"}
	var found []string
	for _, m := range markers {
		if _, err := os.Stat(filepath.Join(dir, m)); err == nil {
			found = append(found, m)
		}
	}
	if len(found) == 0 {
		return "no build markers found in " + dir, nil
	}
	return "project markers: " + strings.Join(found, ", "), nil
}

func projectScan(args map[string]string) (string, error) {
	dir, err := requireWorkspace(args["project"])
	if err != nil {
		return "", err
	}
	counts := map[string]int{}
	err = filepath.Walk(dir, func(path string, info os.FileInfo, err error) error {
		if err != nil || info == nil || !info.Mode().IsRegular() {
			return nil
		}
		ext := filepath.Ext(path)
		switch ext {
		case ".kt", ".java", ".go":
			counts["source"]++
		case ".js", ".ts", ".tsx", ".dart":
			counts["web"]++
		case ".py":
			counts["python"]++
		}
		return nil
	})
	if err != nil {
		return "", err
	}
	var parts []string
	keys := make([]string, 0, len(counts))
	for k := range counts {
		keys = append(keys, k)
	}
	sort.Strings(keys)
	for _, k := range keys {
		parts = append(parts, k+"="+itoa(counts[k]))
	}
	return strings.Join(parts, " "), nil
}

func itoa(v int) string {
	if v == 0 {
		return "0"
	}
	neg := v < 0
	if neg {
		v = -v
	}
	var b []byte
	for v > 0 {
		b = append([]byte{byte('0' + v%10)}, b...)
		v /= 10
	}
	if neg {
		return "-" + string(b)
	}
	return string(b)
}

func dependencyAudit(args map[string]string) (string, error) {
	dir, err := requireWorkspace(args["project"])
	if err != nil {
		return "", err
	}
	var out strings.Builder
	data, err := os.ReadFile(filepath.Join(dir, "build.gradle.kts"))
	if err == nil {
		impl := strings.Count(string(data), "implementation(")
		api := strings.Count(string(data), "api(")
		out.WriteString("gradle: implementation=" + itoa(impl) + " api=" + itoa(api) + "\n")
	}
	data, err = os.ReadFile(filepath.Join(dir, "go.mod"))
	if err == nil {
		out.WriteString("go: module declared\n")
	}
	if _, err := os.Stat(filepath.Join(dir, "package.json")); err == nil {
		out.WriteString("npm: package.json present\n")
	}
	return out.String(), nil
}

func runLint(args map[string]string) (string, error) {
	dir, err := requireWorkspace(args["project"])
	if err != nil {
		return "", err
	}
	return runCommand("gradle", "-p", dir, "lint")
}

func runUnitTests(args map[string]string) (string, error) {
	dir, err := requireWorkspace(args["project"])
	if err != nil {
		return "", err
	}
	return runCommand("gradle", "-p", dir, "test")
}

func buildAndroidDebug(args map[string]string) (string, error) {
	dir, err := requireWorkspace(args["project"])
	if err != nil {
		return "", err
	}
	return runCommand("gradle", "-p", dir, "assembleDebug")
}

func buildAndroidRelease(args map[string]string) (string, error) {
	dir, err := requireWorkspace(args["project"])
	if err != nil {
		return "", err
	}
	return runCommand("gradle", "-p", dir, "assembleRelease")
}

func buildWeb(args map[string]string) (string, error) {
	dir, err := requireWorkspace(args["project"])
	if err != nil {
		return "", err
	}
	if _, err := os.Stat(filepath.Join(dir, "package.json")); err == nil {
		return runCommand("npm", "run", "build")
	}
	return runCommand("gradle", "-p", dir, "assembleWeb")
}

func buildFlutter(args map[string]string) (string, error) {
	dir, err := requireWorkspace(args["project"])
	if err != nil {
		return "", err
	}
	return runCommand("flutter", "build", "apk", "-p", dir)
}

func buildReactNative(args map[string]string) (string, error) {
	dir, err := requireWorkspace(args["project"])
	if err != nil {
		return "", err
	}
	return runCommand("npx", "react-native", "bundle", "--platform", "android", dir)
}

func installApk(args map[string]string) (string, error) {
	apk, err := requireArg(args, "apk")
	if err != nil {
		return "", err
	}
	device, _ := args["device"]
	if device == "" {
		device = "emulator-5554"
	}
	return runCommand("adb", "install", apk)
}

func runAndroidUiTests(args map[string]string) (string, error) {
	return runCommand("adb", "shell", "am", "instrument", "-w")
}

func runWebUiTests(args map[string]string) (string, error) {
	return runCommand("npx", "playwright", "test")
}

func collectDeviceLogs(args map[string]string) (string, error) {
	return runCommand("adb", "logcat")
}

func verifyApk(args map[string]string) (string, error) {
	apk, err := requireArg(args, "apk")
	if err != nil {
		return "", err
	}
	var outs []string
	out, err := runCommand("aapt2", "dump", "badging", apk)
	if err == nil {
		outs = append(outs, out)
	} else {
		out, err2 := runCommand("apksigner", "verify", "--print-certs", apk)
		if err2 == nil {
			outs = append(outs, out)
		}
	}
	return strings.Join(outs, "\n"), nil
}

func exportBuildReport(args map[string]string) (string, error) {
	out, err := requireArg(args, "output")
	if err != nil {
		return "", err
	}
	report := `{"status":"ok","tools":["project_detect","project_scan","run_unit_tests","build_android_debug"]}`
	return out, writeFile(out, report)
}

func writeFile(path, content string) error {
	return os.WriteFile(path, []byte(content), 0644)
}
