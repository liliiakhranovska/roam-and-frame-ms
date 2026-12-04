package com.roamandframe.catalog.api;

import com.roamandframe.catalog.model.ProductFilter;
import com.roamandframe.catalog.service.CatalogService;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

@RestController
@RequestMapping("/api/v1/products")
class CatalogController {

    private final CatalogService catalogService;

    CatalogController(CatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @GetMapping
    List<ProductSummaryResponse> search(@RequestParam(required = false) Set<String> category,
                                        @RequestParam(required = false) Set<String> brand,
                                        @RequestParam(required = false) Set<String> sku,
                                        @RequestParam(required = false) String q,
                                        @RequestParam(required = false) BigDecimal minPrice,
                                        @RequestParam(required = false) BigDecimal maxPrice,
                                        @RequestParam(required = false) Boolean waterproof,
                                        @RequestParam(required = false) Boolean weatherSealed,
                                        @RequestParam(required = false) String gender,
                                        @RequestParam(required = false) Integer maxWeightG,
                                        @RequestParam(required = false) Boolean inStock,
                                        @RequestParam(defaultValue = "name") String sort,
                                        @RequestParam(defaultValue = "asc") String direction) {
        ProductFilter filter = ProductFilterFactory.create(category, brand, sku, q, minPrice, maxPrice,
                waterproof, weatherSealed, gender, maxWeightG, inStock, sort, direction);

        return catalogService.searchProducts(filter).stream()
                .map(ProductSummaryResponse::from)
                .toList();
    }

    @GetMapping("/{sku}")
    ProductResponse getProduct(@PathVariable String sku) {
        return ProductResponse.from(catalogService.getProduct(sku));
    }

    @GetMapping("/filters")
    FacetsResponse filters() {
        return FacetsResponse.of(catalogService.getCategories(), catalogService.getBrands(),
                catalogService.getPriceRange(), ProductFilterFactory.FILTERABLE_ATTRIBUTES);
    }
}