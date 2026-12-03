package com.roamandframe.cart.mcp;

import com.roamandframe.cart.api.CartResponse;
import com.roamandframe.cart.service.CartService;
import io.modelcontextprotocol.common.McpTransportContext;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
class CartMcpTools {

    private final CartService cartService;

    CartMcpTools(CartService cartService) {
        this.cartService = cartService;
    }

    @McpTool(name = "get_cart",
            description = "Show the current customer's shopping cart: items, quantities, prices and total. Read only.")
    public CartResponse getCart(McpTransportContext context) {
        return CartResponse.from(cartService.getCart(customerId(context)));
    }

    /** The customer is whoever the verified token says; it is never a tool argument. */
    private static UUID customerId(McpTransportContext context) {
        Object id = context.get("customerId");
        if (id == null) {
            throw new IllegalStateException("No authenticated customer on this request.");
        }
        return UUID.fromString(id.toString());
    }
}
