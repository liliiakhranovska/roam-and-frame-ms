package com.roamandframe.mcpsupport;

import io.modelcontextprotocol.common.McpTransportContext;

import java.util.Collection;
import java.util.UUID;

public final class McpCustomer {

    static final String KEY = "customerId";
    static final String ROLES_KEY = "roles";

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

    public static boolean isAdmin(McpTransportContext context) {
        return context.get(ROLES_KEY) instanceof Collection<?> roles && roles.contains("ADMIN");
    }

    /** Returns the admin's own id, or fails. The message is shown to the model. */
    public static UUID requireAdmin(McpTransportContext context) {
        if (!isAdmin(context)) {
            throw new IllegalArgumentException("This tool is only available to administrators.");
        }
        return id(context);
    }
}