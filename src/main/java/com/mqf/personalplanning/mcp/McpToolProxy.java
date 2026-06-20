package com.mqf.personalplanning.mcp;

import com.fasterxml.jackson.databind.JsonNode;

public interface McpToolProxy {

    JsonNode invoke(String toolName, JsonNode input);
}
