package com.roamandframe.gateway.mcp;

import io.modelcontextprotocol.common.McpTransportContext;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.util.Map;

@Component
class CartMcpTools {

    private final ServiceClient client;
    private final String cartUrl;

    CartMcpTools(ServiceClient client, @Value("${cart.url}") String cartUrl) {
        this.client = client;
        this.cartUrl = cartUrl;
    }

    @McpTool(name = "get_cart",
            description = "Show the current customer's shopping cart: items, quantities, prices and total. Read only.")
    public JsonNode getCart(McpTransportContext context) {
        return client.get(McpCaller.token(context), cartUrl, "/api/v1/cart", Map.of());
    }
}
