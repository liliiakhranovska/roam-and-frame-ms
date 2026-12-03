package com.roamandframe.customer.mcp;

import com.roamandframe.customer.api.ProfileResponse;
import com.roamandframe.customer.service.CustomerService;
import io.modelcontextprotocol.common.McpTransportContext;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
class CustomerMcpTools {

    private final CustomerService customerService;

    CustomerMcpTools(CustomerService customerService) {
        this.customerService = customerService;
    }

    @McpTool(name = "get_profile",
            description = "Get the current customer's profile: name, email, phone and delivery address.")
    public ProfileResponse getProfile(McpTransportContext context) {
        return ProfileResponse.from(customerService.getProfile(customerId(context)));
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
