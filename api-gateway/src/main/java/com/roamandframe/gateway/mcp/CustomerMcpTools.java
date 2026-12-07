package com.roamandframe.gateway.mcp;

import io.modelcontextprotocol.common.McpTransportContext;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.util.Map;

@Component
class CustomerMcpTools {

    private final ServiceClient client;
    private final String customerUrl;

    CustomerMcpTools(ServiceClient client, @Value("${customer.url}") String customerUrl) {
        this.client = client;
        this.customerUrl = customerUrl;
    }

    @McpTool(name = "get_profile",
            description = "Get the current customer's profile: name, email, phone and delivery address.")
    public JsonNode getProfile(McpTransportContext context) {
        return client.get(McpCaller.token(context), customerUrl, "/api/v1/customer/profile", Map.of());
    }
}
