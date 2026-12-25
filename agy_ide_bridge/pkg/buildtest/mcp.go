package buildtest

import (
	"encoding/json"
	"fmt"
	"net/http"
)

// mcpRequest is a JSON-RPC 2.0 request.
type mcpRequest struct {
	JSONRPC string      `json:"jsonrpc"`
	ID      interface{} `json:"id"`
	Method  string      `json:"method"`
	Params  mcpParams   `json:"params"`
}

type mcpParams struct {
	Name      string         `json:"name"`
	Arguments map[string]any `json:"arguments"`
}

// requiredArgs lists the argument each tool requires, so tools/list can advertise
// an inputSchema (spec Feature D: command allow-list + argument contract).
var requiredArgs = map[string][]string{
	"project_detect":        {"project"},
	"project_scan":          {"project"},
	"dependency_audit":      {"project"},
	"run_lint":              {"project"},
	"run_unit_tests":        {"project"},
	"build_android_debug":   {"project"},
	"build_android_release": {"project"},
	"build_web":             {"project"},
	"build_flutter":         {"project"},
	"build_react_native":    {"project"},
	"install_apk":           {"apk"},
	"verify_apk":            {"apk"},
	"export_build_report":   {"output"},
}

// toolInputSchema describes the arguments of a tool for MCP clients.
func toolInputSchema(name string) map[string]any {
	props := map[string]any{
		"project": map[string]any{"type": "string", "description": "An existing project directory inside the selected workspace"},
		"apk":     map[string]any{"type": "string", "description": "An APK path"},
		"output":  map[string]any{"type": "string", "description": "An output file path"},
	}
	schema := map[string]any{"type": "object", "properties": props}
	if req := requiredArgs[name]; len(req) > 0 {
		schema["required"] = req
	}
	return schema
}

// RegisterMCP exposes the buildtest tool registry as a JSON-RPC 2.0 MCP
// endpoint (initialize / tools/list / tools/call) on the bridge mux.
func RegisterMCP(mux *http.ServeMux, route string) {
	mux.HandleFunc(route, func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodPost {
			w.Header().Set("Allow", http.MethodPost)
			w.WriteHeader(http.StatusMethodNotAllowed)
			return
		}
		var req mcpRequest
		if err := json.NewDecoder(r.Body).Decode(&req); err != nil {
			writeMCPJSON(w, nil, -32700, "parse error")
			return
		}
		if req.Method == "" || (req.ID == nil && req.Method != "initialize") {
			// notifications get no response
			return
		}
		switch req.Method {
		case "initialize":
			writeMCPJSON(w, req.ID, 0, map[string]any{
				"protocolVersion": "2024-11-05",
				"capabilities":    map[string]any{"tools": map[string]any{}},
				"serverInfo":      map[string]any{"name": "antigem-build-test", "version": "1.0.0"},
			})
		case "tools/list":
			names := ListTools()
			tools := make([]map[string]any, 0, len(names))
			for _, n := range names {
				tools = append(tools, map[string]any{
					"name":        n,
					"description": toolDescription(n),
					"inputSchema": toolInputSchema(n),
				})
			}
			writeMCPJSON(w, req.ID, 0, map[string]any{"tools": tools})
		case "tools/call":
			name := req.Params.Name
			tool, ok := GetTool(name)
			if !ok || tool == nil {
				writeMCPError(w, req.ID, -32602, "unknown tool: "+name)
				return
			}
			args := map[string]string{}
			for k, v := range req.Params.Arguments {
				switch tv := v.(type) {
				case string:
					args[k] = tv
				case float64:
					args[k] = fmt.Sprintf("%v", tv)
				case bool:
					args[k] = fmt.Sprintf("%v", tv)
				case nil:
				default:
					args[k] = fmt.Sprintf("%v", v)
				}
			}
			out, err := tool.Run(args)
			if err != nil {
				writeMCPJSON(w, req.ID, 0, map[string]any{
					"content": []map[string]any{{"type": "text", "text": redactSecrets(err.Error())}},
					"isError": true,
				})
				return
			}
			writeMCPJSON(w, req.ID, 0, map[string]any{
				"content": []map[string]any{{"type": "text", "text": redactSecrets(out)}},
			})
		default:
			writeMCPError(w, req.ID, -32601, "method not found: "+req.Method)
		}
	})
}

func writeMCPJSON(w http.ResponseWriter, id interface{}, errorCode int, result any) {
	if id == nil {
		writeMCPRaw(w, http.StatusOK, result)
		return
	}
	resp := map[string]any{"jsonrpc": "2.0", "id": id}
	if errorCode != 0 {
		resp["error"] = map[string]any{"code": errorCode, "message": result.(string)}
	} else {
		resp["result"] = result
	}
	writeMCPRaw(w, http.StatusOK, resp)
}

func writeMCPRaw(w http.ResponseWriter, status int, v any) {
	w.Header().Set("Content-Type", "application/json")
	w.WriteHeader(status)
	_ = json.NewEncoder(w).Encode(v)
}

func writeMCPError(w http.ResponseWriter, id interface{}, code int, message string) {
	writeMCPJSON(w, id, code, message)
}

func toolDescription(name string) string {
	if d, ok := toolDescriptions[name]; ok {
		return d
	}
	return ""
}
