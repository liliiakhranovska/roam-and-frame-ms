package com.roamandframe.customer.mcp;

import com.roamandframe.customer.api.ProfileResponse;
import com.roamandframe.customer.service.CustomerService;
import com.roamandframe.mcpsupport.McpCustomer;
import io.modelcontextprotocol.common.McpTransportContext;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.stereotype.Component;

@Component
class CustomerMcpTools {

    private final CustomerService customerService;

    CustomerMcpTools(CustomerService customerService) {
        this.customerService = customerService;
    }

    @McpTool(name = "get_profile",
            description = "Get the current customer's profile: name, email, phone and delivery address.")
    public ProfileResponse getProfile(McpTransportContext context) {
        return ProfileResponse.from(customerService.getProfile(McpCustomer.id(context)));
    }
}
