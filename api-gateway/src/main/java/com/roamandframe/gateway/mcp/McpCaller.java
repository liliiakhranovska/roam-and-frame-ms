package com.roamandframe.gateway.mcp;

import io.modelcontextprotocol.common.McpTransportContext;

import java.util.Collection;

final class McpCaller {

    static final String TOKEN_KEY = "token";
    static final String SUBJECT_KEY = "subject";
    static final String ROLES_KEY = "roles";

    private McpCaller() {
    }

    static String token(McpTransportContext context) {
        Object token = context.get(TOKEN_KEY);
        if (token == null) {
            throw new IllegalStateException("No authenticated customer for this request.");
        }
        return token.toString();
    }

    /** Returns the admin's id (for the audit log), or fails. The message is shown to the model. */
    static String requireAdmin(McpTransportContext context) {
        if (!(context.get(ROLES_KEY) instanceof Collection<?> roles && roles.contains("ADMIN"))) {
            throw new IllegalArgumentException("This tool is only available to administrators.");
        }
        return String.valueOf(context.get(SUBJECT_KEY));
    }
}
