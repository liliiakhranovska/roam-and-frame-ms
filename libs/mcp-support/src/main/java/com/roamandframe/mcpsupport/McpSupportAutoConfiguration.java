package com.roamandframe.mcpsupport;

import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.json.jackson3.JacksonMcpJsonMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.mcp.server.common.autoconfigure.properties.McpServerStreamableHttpProperties;
import org.springframework.ai.mcp.server.webmvc.transport.WebMvcStatelessServerTransport;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;

/**
 * Replaces Spring AI's own stateless transport (it backs off when one exists) and copies the verified
 * customer id into the transport context, so that tools can read it with {@link McpCustomer#id}.
 * It must be created BEFORE Spring AI's auto-configuration, hence the explicit ordering.
 */
@AutoConfiguration(
        beforeName = "org.springframework.ai.mcp.server.webmvc.autoconfigure.McpServerStatelessWebMvcAutoConfiguration")
@ConditionalOnClass(WebMvcStatelessServerTransport.class)
@ConditionalOnProperty(prefix = "spring.ai.mcp.server", name = "protocol", havingValue = "STATELESS")
class McpSupportAutoConfiguration {

    private static final Logger log = LoggerFactory.getLogger(McpSupportAutoConfiguration.class);

    @Bean
    @ConditionalOnMissingBean
    WebMvcStatelessServerTransport mcpStatelessTransport(
            JsonMapper jsonMapper, McpServerStreamableHttpProperties properties) {
        return WebMvcStatelessServerTransport.builder()
                .jsonMapper(new JacksonMcpJsonMapper(jsonMapper))
                .messageEndpoint(properties.getMcpEndpoint())
                .contextExtractor(request -> {
                    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
                    if (authentication instanceof JwtAuthenticationToken jwt && jwt.getToken().getSubject() != null) {
                        List<String> roles = jwt.getToken().getClaimAsStringList("roles");
                        return McpTransportContext.create(Map.<String, Object>of(
                                McpCustomer.KEY, jwt.getToken().getSubject(),
                                McpCustomer.ROLES_KEY, roles == null ? List.of() : List.copyOf(roles)));
                    }
                    log.warn("MCP request without a customer in the JWT");
                    return McpTransportContext.EMPTY;
                })
                .build();
    }
}
