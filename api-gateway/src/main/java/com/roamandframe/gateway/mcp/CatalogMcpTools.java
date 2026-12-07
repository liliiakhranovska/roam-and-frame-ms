package com.roamandframe.gateway.mcp;

import io.modelcontextprotocol.common.McpTransportContext;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
class CatalogMcpTools {

    private static final String PRODUCTS = "/api/v1/products";

    private final ServiceClient client;
    private final String catalogUrl;
    private final int maxItems;

    CatalogMcpTools(ServiceClient client, @Value("${catalog.url}") String catalogUrl,
                    @Value("${mcp.max-items}") int maxItems) {
        this.client = client;
        this.catalogUrl = catalogUrl;
        this.maxItems = maxItems;
    }

    @McpTool(name = "search_products",
            description = "Search the Roam & Frame product catalogue. All filters are optional and can be combined. "
                    + "Returns a short list with sku, name, brand, price, category and stock quantity. "
                    + "Use get_catalog_filters first if you need valid category codes or brands.")
    public ListResult searchProducts(
            McpTransportContext context,
            @McpToolParam(description = "Words to look for in the product name or description", required = false) String text,
            @McpToolParam(description = "Category codes, e.g. lenses, cameras (see get_catalog_filters)", required = false) List<String> categories,
            @McpToolParam(description = "Brand names, e.g. Aperture. Not case sensitive", required = false) List<String> brands,
            @McpToolParam(description = "Minimum price", required = false) BigDecimal minPrice,
            @McpToolParam(description = "Maximum price", required = false) BigDecimal maxPrice,
            @McpToolParam(description = "true to return only waterproof products", required = false) Boolean waterproof,
            @McpToolParam(description = "true to return only weather-sealed products", required = false) Boolean weatherSealed,
            @McpToolParam(description = "Target gender, e.g. unisex", required = false) String gender,
            @McpToolParam(description = "Maximum weight in grams", required = false) Integer maxWeightG,
            @McpToolParam(description = "true for products in stock only, false for out of stock only", required = false) Boolean inStock,
            @McpToolParam(description = "Sort by: name, price or createdAt. Default name", required = false) String sort,
            @McpToolParam(description = "asc or desc. Default asc", required = false) String direction) {

        Map<String, Object> query = new HashMap<>();
        query.put("q", text);
        query.put("category", categories);
        query.put("brand", brands);
        query.put("minPrice", minPrice);
        query.put("maxPrice", maxPrice);
        query.put("waterproof", waterproof);
        query.put("weatherSealed", weatherSealed);
        query.put("gender", gender);
        query.put("maxWeightG", maxWeightG);
        query.put("inStock", inStock);
        query.put("sort", sort);
        query.put("direction", direction);
        return ListResult.of(client.get(McpCaller.token(context), catalogUrl, PRODUCTS, query), maxItems);
    }

    @McpTool(name = "get_product",
            description = "Get full details of one product by SKU: description, price, all attributes "
                    + "(waterproof, weight, gender, ...) and stock quantity.")
    public JsonNode getProduct(
            McpTransportContext context,
            @McpToolParam(description = "Product SKU, e.g. as returned by search_products") String sku) {

        if (sku == null || sku.isBlank()) {
            throw new IllegalArgumentException("sku is required.");
        }
        return product(McpCaller.token(context), sku.trim());
    }

    @McpTool(name = "compare_products",
            description = "Compare 2 to 5 products side by side. Returns full details of each, "
                    + "so differences in price, attributes and stock can be described.")
    public List<JsonNode> compareProducts(
            McpTransportContext context,
            @McpToolParam(description = "2 to 5 product SKUs") List<String> skus) {

        List<String> distinct = skus == null ? List.of()
                : skus.stream().filter(s -> s != null && !s.isBlank()).map(String::trim).distinct().toList();
        if (distinct.size() < 2 || distinct.size() > 5) {
            throw new IllegalArgumentException("Provide between 2 and 5 different SKUs to compare.");
        }
        String token = McpCaller.token(context);

        Set<String> found = new HashSet<>();
        client.get(token, catalogUrl, PRODUCTS, Map.of("sku", distinct))
                .forEach(p -> found.add(p.path("sku").asString("")));
        List<String> missing = distinct.stream().filter(s -> !found.contains(s)).toList();
        if (!missing.isEmpty()) {
            throw new IllegalArgumentException("Product not found: " + String.join(", ", missing));
        }
        return distinct.stream().map(s -> product(token, s)).toList();
    }

    @McpTool(name = "get_catalog_filters",
            description = "List valid filter values for search_products: category codes, brands, price range, "
                    + "and the product attributes that can be filtered. Call this before filtering by category or brand.")
    public JsonNode getCatalogFilters(McpTransportContext context) {
        return client.get(McpCaller.token(context), catalogUrl, PRODUCTS + "/filters", Map.of());
    }

    private JsonNode product(String token, String sku) {
        return client.get(token, catalogUrl, PRODUCTS + "/{sku}", Map.of(), sku);
    }
}
