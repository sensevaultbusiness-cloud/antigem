package buildtest

import (
	"os"
	"os/exec"
	"path/filepath"
	"sort"
	"strings"
	"sync"
)

// Tool is a build/test orchestrator MCP tool.
type Tool interface {
	Name() string
	Description() string
	Run(args map[string]string) (string, error)
}

var registry = map[string]Tool{}

// Register adds a tool to the registry.
func Register(t Tool) {
	if t == nil {
		return
	}
	if _, ok := registry[t.Name()]; ok {
		return
	}
	registry[t.Name()] = t
}

// GetTool returns a tool by name.
func GetTool(name string) (Tool, bool) {
	t, ok := registry[name]
	return t, ok
}

// ListTools returns all registered tool names sorted.
func ListTools() []string {
	names := make([]string, 0, len(registry))
	for n := range registry {
		names = append(names, n)
	}
	sort.Strings(names)
	return names
}

// The workspace root: set by the bridge at startup (cfg.WorkspaceDir) so
// requireWorkspace rejects absolute paths outside the workspace
// (spec Feature D: tools run only inside the selected project workspace).
var (
	workspaceMu   sync.RWMutex
	workspaceRoot string
)

// SetWorkspaceRoot confines buildtest tools to dir (and its subdirectories).
func SetWorkspaceRoot(root string) {
	workspaceMu.Lock()
	workspaceRoot = root
	workspaceMu.Unlock()
}

func currentWorkspaceRoot() string {
	workspaceMu.RLock()
	defer workspaceMu.RUnlock()
	return workspaceRoot
}

// requireWorkspace validates that dir is an existing directory, rejects path
// traversal (".." components) and — once a workspace root is set (the
// production wiring) — rejects absolute paths outside the workspace.
func requireWorkspace(dir string) (string, error) {
	if dir == "" {
		return "", errMissingArg("project")
	}
	clean := filepath.Clean(dir)
	if clean == ".." || strings.HasPrefix(clean, ".."+string(filepath.Separator)) {
		return "", errInvalidWorkspace(dir)
	}
	if root := currentWorkspaceRoot(); root != "" {
		abs, err := filepath.Abs(dir)
		if err != nil {
			return "", errInvalidWorkspace(dir)
		}
		rel, err := filepath.Rel(root, abs)
		if err != nil || rel == ".." || strings.HasPrefix(rel, ".."+string(filepath.Separator)) {
			return "", errInvalidWorkspace(dir)
		}
	}
	info, err := os.Stat(dir)
	if err != nil || !info.IsDir() {
		return "", errInvalidWorkspace(dir)
	}
	return dir, nil
}

type invalidWorkspaceError struct{ dir string }

func (e invalidWorkspaceError) Error() string { return "invalid workspace dir: " + e.dir }

func errInvalidWorkspace(dir string) error { return invalidWorkspaceError{dir: dir} }

// requireArg returns an arg or an error.
func requireArg(args map[string]string, key string) (string, error) {
	if v, ok := args[key]; ok && v != "" {
		return v, nil
	}
	return "", errMissingArg(key)
}

type missingArgError struct{ key string }

func (e missingArgError) Error() string { return "missing arg: " + e.key }

func errMissingArg(key string) error { return missingArgError{key: key} }

// runCommand executes a command and returns trimmed combined output.
func runCommand(name string, args ...string) (string, error) {
	cmd := exec.Command(name, args...)
	out, err := cmd.CombinedOutput()
	if err != nil {
		return string(out), err
	}
	return strings.TrimSpace(string(out)), nil
}
