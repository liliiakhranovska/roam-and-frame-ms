package com.roamandframe.gateway.mcp;

import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.json.jackson3.JacksonMcpJsonMapper;
import org.springframework.ai.mcp.server.common.autoconfigure.properties.McpServerStreamableHttpProperties;
import org.springframework.ai.mcp.server.webmvc.transport.WebMvcStatelessServerTransport;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;

@Configuration
class McpTransportConfig {

    @Bean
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
                                McpCaller.TOKEN_KEY, jwt.getToken().getTokenValue(),
                                McpCaller.SUBJECT_KEY, jwt.getToken().getSubject(),
                                McpCaller.ROLES_KEY, roles == null ? List.of() : List.copyOf(roles)));
                    }
                    return McpTransportContext.EMPTY;
                })
                .build();
    }
}
