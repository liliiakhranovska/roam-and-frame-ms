package com.roamandframe.customer.mcp;

import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.json.jackson3.JacksonMcpJsonMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.mcp.server.common.autoconfigure.properties.McpServerStreamableHttpProperties;
import org.springframework.ai.mcp.server.webmvc.transport.WebMvcStatelessServerTransport;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import tools.jackson.databind.json.JsonMapper;

import java.util.Map;

@Configuration
class McpTransportConfig {

    private static final Logger log = LoggerFactory.getLogger(McpTransportConfig.class);

    /**
     * Replaces Spring AI's own stateless transport (it backs off when one exists). Same settings as the
     * auto-configuration, plus: copy the verified customer id into the transport context, so that tools
     * can read it. The id comes from the token's subject; it is never a tool argument.
     */
    @Bean
    WebMvcStatelessServerTransport customerMcpTransport(
            JsonMapper jsonMapper, McpServerStreamableHttpProperties properties) {
        return WebMvcStatelessServerTransport.builder()
                .jsonMapper(new JacksonMcpJsonMapper(jsonMapper))
                .messageEndpoint(properties.getMcpEndpoint())
                .contextExtractor(request -> {
                    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
                    if (authentication instanceof JwtAuthenticationToken jwt) {
                        String customerId = jwt.getToken().getSubject();
                        return McpTransportContext.create(Map.of("customerId", customerId));
                    }
                    log.warn("MCP request without a JWT authentication");
                    return McpTransportContext.EMPTY;
                })
                .build();
    }
}