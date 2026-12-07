package com.roamandframe.gateway.mcp;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
class ServiceClient {

    private static final Logger log = LoggerFactory.getLogger(ServiceClient.class);
    private static final String UNAVAILABLE = "The service could not answer this request.";
    /** The detail text of these responses is written for the caller, so the model may see it. */
    private static final Set<Integer> SHOWN_STATUSES = Set.of(400, 404, 503);

    private final RestClient restClient;
    private final JsonMapper jsonMapper;

    ServiceClient(@LoadBalanced RestClient.Builder builder, JsonMapper jsonMapper,
                  @Value("${mcp.timeout}") Duration timeout) {
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(timeout)
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(timeout);
        this.restClient = builder.requestFactory(requestFactory).build();
        this.jsonMapper = jsonMapper;
    }

    /** Null and blank query values are left out; a collection becomes a repeated parameter. */
    JsonNode get(String token, String baseUrl, String path, Map<String, ?> query, Object... pathVariables) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(baseUrl).path(path);
        List<Object> values = new ArrayList<>(Arrays.asList(pathVariables));
        query.forEach((name, value) -> {
            if (value == null) {
                return;
            }
            for (Object item : value instanceof Collection<?> many ? many : List.of(value)) {
                if (item != null && !item.toString().isBlank()) {
                    builder.queryParam(name, "{q" + values.size() + "}");
                    values.add(item);
                }
            }
        });
        URI uri = builder.encode().buildAndExpand(values.toArray()).toUri();

        try {
            return restClient.get().uri(uri)
                    .headers(headers -> headers.setBearerAuth(token))
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientResponseException e) {
            String detail = detail(e);
            if (SHOWN_STATUSES.contains(e.getStatusCode().value()) && !detail.isBlank()) {
                throw new IllegalArgumentException(detail);
            }
            log.error("MCP call to {} failed with {}", uri, e.getStatusCode());
            throw new IllegalStateException(UNAVAILABLE);
        } catch (RestClientException | IllegalStateException e) {
            log.error("MCP call to {} failed", uri, e);
            throw new IllegalStateException(UNAVAILABLE);
        }
    }

    private String detail(RestClientResponseException e) {
        try {
            return jsonMapper.readTree(e.getResponseBodyAsString()).path("detail").asString("");
        } catch (JacksonException notJson) {
            return "";
        }
    }
}
