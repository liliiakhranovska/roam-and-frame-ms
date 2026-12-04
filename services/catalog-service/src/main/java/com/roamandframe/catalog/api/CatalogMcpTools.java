package com.roamandframe.catalog.api;

import com.roamandframe.catalog.client.InventoryUnavailableException;
import com.roamandframe.catalog.exception.ProductNotFoundException;
import com.roamandframe.catalog.model.Product;
import com.roamandframe.catalog.model.ProductFilter;
import com.roamandframe.catalog.model.WithStock;
import com.roamandframe.catalog.service.CatalogService;
import com.roamandframe.mcpsupport.ListResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

@Component
class CatalogMcpTools {

    private static final Logger log = LoggerFactory.getLogger(CatalogMcpTools.class);

    private final CatalogService catalogService;
    private final int maxItems;

    CatalogMcpTools(CatalogService catalogService, @Value("${mcp.max-items}") int maxItems) {
        this.catalogService = catalogService;
        this.maxItems = maxItems;
    }

    @McpTool(name = "search_products",
            description = "Search the Roam & Frame product catalogue. All filters are optional and can be combined. "
                    + "Returns a short list with sku, name, brand, price, category and stock quantity. "
                    + "Use get_catalog_filters first if you need valid category codes or brands.")
    public ListResult<ProductSummaryResponse> searchProducts(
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

        return guarded(() -> {
            ProductFilter filter = ProductFilterFactory.create(toSet(categories), toSet(brands), null, text,
                    minPrice, maxPrice, waterproof, weatherSealed, gender, maxWeightG, inStock,
                    orDefault(sort, "name"), orDefault(direction, "asc"));
            List<ProductSummaryResponse> products = catalogService.searchProducts(filter).stream()
                    .map(ProductSummaryResponse::from).toList();
            return ListResult.of(products, maxItems);
        });
    }

    @McpTool(name = "get_product",
            description = "Get full details of one product by SKU: description, price, all attributes "
                    + "(waterproof, weight, gender, ...) and stock quantity.")
    public ProductResponse getProduct(
            @McpToolParam(description = "Product SKU, e.g. as returned by search_products") String sku) {

        if (sku == null || sku.isBlank()) {
            throw new IllegalArgumentException("sku is required.");
        }
        return guarded(() -> ProductResponse.from(catalogService.getProduct(sku.trim())));
    }

    @McpTool(name = "compare_products",
            description = "Compare 2 to 5 products side by side. Returns full details of each, "
                    + "so differences in price, attributes and stock can be described.")
    public List<ProductResponse> compareProducts(
            @McpToolParam(description = "2 to 5 product SKUs") List<String> skus) {

        List<String> distinct = skus == null ? List.of()
                : skus.stream().filter(s -> s != null && !s.isBlank()).map(String::trim).distinct().toList();
        if (distinct.size() < 2 || distinct.size() > 5) {
            throw new IllegalArgumentException("Provide between 2 and 5 different SKUs to compare.");
        }
        return guarded(() -> {
            Map<String, WithStock<Product>> found = catalogService.getProducts(distinct);
            List<String> missing = distinct.stream().filter(s -> !found.containsKey(s)).toList();
            if (!missing.isEmpty()) {
                throw new IllegalArgumentException("Product not found: " + String.join(", ", missing));
            }
            return distinct.stream().map(s -> ProductResponse.from(found.get(s))).toList();
        });
    }

    @McpTool(name = "get_catalog_filters",
            description = "List valid filter values for search_products: category codes, brands, price range, "
                    + "and the product attributes that can be filtered. Call this before filtering by category or brand.")
    public FacetsResponse getCatalogFilters() {
        return guarded(() -> FacetsResponse.of(catalogService.getCategories(), catalogService.getBrands(),
                catalogService.getPriceRange(), ProductFilterFactory.FILTERABLE_ATTRIBUTES));
    }

    /** Messages of these exceptions are written for the model; anything else is logged and hidden. */
    private static <T> T guarded(Supplier<T> call) {
        try {
            return call.get();
        } catch (ProductNotFoundException | InventoryUnavailableException | IllegalArgumentException e) {
            throw e;
        } catch (ResponseStatusException e) {          // a filter rejected by ProductFilterFactory
            throw new IllegalArgumentException(e.getReason());
        } catch (RuntimeException e) {
            log.error("MCP tool failed", e);
            throw new IllegalStateException("The catalog service could not answer this request.");
        }
    }

    private static String orDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private static Set<String> toSet(List<String> values) {
        return values == null ? null : new LinkedHashSet<>(values);
    }
}
