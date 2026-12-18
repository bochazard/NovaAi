package com.example.data.templates

import com.example.data.model.DEFAULT_NOVA_BACKEND_URL
import com.example.data.model.McpToolSpec

object NovaEcosystemAssets {

    // MCP is strictly scoped to non-Roblox-Studio orchestration, codebase, backend API, and read-only telemetry.
    // Direct Roblox Studio DataModel mutations execute exclusively via NOVA_CONNECT.server.lua (Studio Plugin).
    val mcpTools: List<McpToolSpec> = listOf(
        McpToolSpec(
            name = "nova_prompt",
            category = "NOVA Engine",
            description = "Send a deep engineering, mathematical, scientific, or architectural prompt to NOVA Engine.",
            requiredParams = listOf("prompt", "mode"),
            samplePayloadJson = """{"prompt":"Design a modular server-authoritative inventory and DataStoreService session-lock architecture.","mode":"DEEP_REASONING"}""",
        ),
        McpToolSpec(
            name = "nova_codebase_analyze",
            category = "Codebase & Software",
            description = "Analyze multi-language repositories, diagnose bugs, design refactors, and audit security boundaries via MCP.",
            requiredParams = listOf("language", "targetPath", "goal"),
            samplePayloadJson = """{"language":"typescript","targetPath":"src/server.ts","goal":"Audit auth middleware, rate limits, and input validation."}""",
        ),
        McpToolSpec(
            name = "nova_api_orchestrate",
            category = "Backend & APIs",
            description = "Orchestrate REST/GraphQL/database workflows, schema migrations, and webhook integrations outside Roblox Studio.",
            requiredParams = listOf("service", "operation", "payload"),
            samplePayloadJson = """{"service":"backend-api","operation":"health_and_schema_check","payload":{"strict":true}}""",
        ),
        McpToolSpec(
            name = "nova_verify_system",
            category = "Verification",
            description = "Run automated test verification, static checks, and invariant validation across non-Studio systems.",
            requiredParams = listOf("suite", "target"),
            samplePayloadJson = """{"suite":"unit_and_security","target":"all"}""",
        ),
        McpToolSpec(
            name = "nova_studio_telemetry_read",
            category = "Studio Telemetry (Read-Only)",
            description = "Read Roblox Studio connection status and pending queue telemetry (mutations require the Roblox Studio Plugin).",
            requiredParams = listOf("includeQueue"),
            samplePayloadJson = """{"includeQueue":true}""",
        ),
        McpToolSpec(
            name = "nova_project_sync",
            category = "Context Memory",
            description = "Synchronize workspace memory, architectural decisions, and audit summaries across clients via MCP.",
            requiredParams = listOf("projectId", "contextSummary"),
            samplePayloadJson = """{"projectId":"nova-core","contextSummary":"Studio plugin handles Roblox DataModel; MCP handles external tools."}""",
        ),
    )

    fun robloxStudioPluginSource(backendUrl: String = DEFAULT_NOVA_BACKEND_URL): String =
        NovaStudioPluginTemplate.build(backendUrl)

    fun mcpServerSource(backendUrl: String = DEFAULT_NOVA_BACKEND_URL): String = """
#!/usr/bin/env node
/**
 * NOVA MCP — Official Model Context Protocol Server
 * Scope: External AI clients, codebase/API/verification tools, and read-only Studio telemetry.
 * Note: Roblox Studio DataModel mutations execute strictly through NOVA_CONNECT.server.lua.
 * Transport: stdio JSON-RPC 2.0
 */
import { Server } from "@modelcontextprotocol/sdk/server/index.js";
import { StdioServerTransport } from "@modelcontextprotocol/sdk/server/stdio.js";
import { CallToolRequestSchema, ListToolsRequestSchema } from "@modelcontextprotocol/sdk/types.js";

const NOVA_BASE_URL = process.env.NOVA_BACKEND_URL || "$backendUrl";
const NOVA_SESSION_TOKEN = process.env.NOVA_SESSION_TOKEN || "";

async function callNova(path, method = "GET", body = undefined) {
  const headers = { "Content-Type": "application/json", "Accept": "application/json" };
  if (NOVA_SESSION_TOKEN) {
    headers["Authorization"] = `Bearer ${'$'}{NOVA_SESSION_TOKEN}`;
  }
  const res = await fetch(`${'$'}{NOVA_BASE_URL}${'$'}{path}`, {
    method,
    headers,
    body: body ? JSON.stringify(body) : undefined,
  });
  const text = await res.text();
  if (!res.ok) throw new Error(`NOVA HTTP ${'$'}{res.status}: ${'$'}{text}`);
  try { return JSON.parse(text); } catch { return { raw: text }; }
}

const server = new Server(
  { name: "nova-mcp", version: "2.1.0" },
  { capabilities: { tools: {} } }
);

server.setRequestHandler(ListToolsRequestSchema, async () => ({
  tools: [
    {
      name: "nova_manifest",
      description: "Inspect NOVA Engine manifest, version, and supported capabilities",
      inputSchema: { type: "object", properties: {} }
    },
    {
      name: "nova_studio_telemetry_read",
      description: "Read-only check of NOVA CONNECT Roblox Studio plugin session and pending queue",
      inputSchema: { type: "object", properties: {} }
    },
    {
      name: "nova_mcp_dispatch",
      description: "Invoke an authorized NOVA Engine MCP tool for codebase, API, math, or verification tasks",
      inputSchema: {
        type: "object",
        required: ["tool", "arguments"],
        properties: {
          tool: { type: "string" },
          arguments: { type: "object" }
        }
      }
    }
  ]
}));

server.setRequestHandler(CallToolRequestSchema, async (request) => {
  const { name, arguments: args = {} } = request.params;
  let data;
  if (name === "nova_manifest") {
    data = await callNova("/api/plugin/manifest");
  } else if (name === "nova_studio_telemetry_read") {
    const [status, pull] = await Promise.all([
      callNova("/api/roblox/plugin/status"),
      callNova("/api/roblox/plugin/pull")
    ]);
    data = { status, pull };
  } else if (name === "nova_mcp_dispatch") {
    data = await callNova("/api/roblox/plugin/mcp/dispatch", "POST", args);
  } else {
    throw new Error(`Unknown NOVA MCP tool: ${'$'}{name}`);
  }
  return { content: [{ type: "text", text: JSON.stringify(data, null, 2) }] };
});

const transport = new StdioServerTransport();
await server.connect(transport);
    """.trimIndent()

    fun mcpClientConfigJson(backendUrl: String = DEFAULT_NOVA_BACKEND_URL): String = """
{
  "mcpServers": {
    "nova-engine": {
      "command": "node",
      "args": ["./nova-mcp-server.mjs"],
      "env": {
        "NOVA_BACKEND_URL": "$backendUrl"
      }
    }
  }
}
    """.trimIndent()
}
