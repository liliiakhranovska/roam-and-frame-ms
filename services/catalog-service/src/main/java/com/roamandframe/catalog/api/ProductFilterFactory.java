package com.roamandframe.catalog.api;

import com.roamandframe.catalog.model.ProductFilter;
import com.roamandframe.catalog.model.ProductSort;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/** Validates search parameters and builds a {@link ProductFilter}; shared by the REST endpoint and the MCP tool. */
final class ProductFilterFactory {

    static final List<String> FILTERABLE_ATTRIBUTES =
            List.of("waterproof", "weatherSealed", "gender", "maxWeightG");

    private ProductFilterFactory() {
    }

    static ProductFilter create(Set<String> category, Set<String> brand, Set<String> sku, String q,
                                BigDecimal minPrice, BigDecimal maxPrice, Boolean waterproof,
                                Boolean weatherSealed, String gender, Integer maxWeightG, Boolean inStock,
                                String sort, String direction) {
        if (minPrice != null && minPrice.signum() < 0) throw bad("minPrice must not be negative");
        if (maxPrice != null && maxPrice.signum() < 0) throw bad("maxPrice must not be negative");
        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            throw bad("minPrice must not be greater than maxPrice");
        }
        if (maxWeightG != null && maxWeightG <= 0) throw bad("maxWeightG must be positive");
        if (q != null && q.length() > 100) throw bad("q must be at most 100 characters");

        ProductSort sortBy;
        try {
            sortBy = ProductSort.from(sort);
        } catch (IllegalArgumentException e) {
            throw bad("sort must be one of: name, price, createdAt");
        }
        boolean descending = switch (direction.toLowerCase(Locale.ROOT)) {
            case "asc" -> false;
            case "desc" -> true;
            default -> throw bad("direction must be 'asc' or 'desc'");
        };

        return new ProductFilter(clean(category), clean(brand), clean(sku),
                blankToNull(q), minPrice, maxPrice, waterproof, weatherSealed,
                blankToNull(gender), maxWeightG, inStock, sortBy, descending);
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static Set<String> clean(Set<String> values) {
        if (values == null) return null;
        Set<String> cleaned = values.stream()
                .filter(v -> v != null && !v.isBlank())
                .map(String::trim)
                .collect(Collectors.toSet());
        return cleaned.isEmpty() ? null : cleaned;
    }
}
