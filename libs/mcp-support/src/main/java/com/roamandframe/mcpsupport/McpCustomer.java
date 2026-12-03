package com.roamandframe.mcpsupport;

import io.modelcontextprotocol.common.McpTransportContext;

import java.util.UUID;

public final class McpCustomer {

    static final String KEY = "customerId";

    private McpCustomer() {
    }

    /** The customer is whoever the verified token says; it is never a tool argument. */
    public static UUID id(McpTransportContext context) {
        Object id = context.get(KEY);
        if (id == null) {
            throw new IllegalStateException("No authenticated customer on this request.");
        }
        return UUID.fromString(id.toString());
    }
}
