package com.postbox.mcp

data class McpConfig(
    val postboxBaseUrl: String = System.getenv("POSTBOX_BASE_URL") ?: "http://localhost:8080",
    val jwtSecret: String = System.getenv("JWT_SECRET") ?: "",
    val mcpPort: Int = System.getenv("MCP_PORT")?.toIntOrNull() ?: 8081,
    val mcpTransport: String = System.getenv("MCP_TRANSPORT") ?: "stdio",
    val postboxUserToken: String? = System.getenv("POSTBOX_USER_TOKEN"),
)
