package com.roamandframe.gateway.mcp;

import io.modelcontextprotocol.common.McpTransportContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Component
class OrderMcpTools {

    private static final Logger log = LoggerFactory.getLogger(OrderMcpTools.class);
    private static final List<String> CUSTOMER_STATUSES = List.of("PLACED", "SHIPPED");
    private static final List<String> ALL_STATUSES = List.of("PLACED", "SHIPPED", "CANCELLED");

    private final ServiceClient client;
    private final String orderUrl;
    private final int maxItems;

    OrderMcpTools(ServiceClient client, @Value("${order.url}") String orderUrl,
                  @Value("${mcp.max-items}") int maxItems) {
        this.client = client;
        this.orderUrl = orderUrl;
        this.maxItems = maxItems;
    }

    @McpTool(name = "list_orders",
            description = "List the current customer's orders (placed or shipped). All filters are optional. "
                    + "Dates are calendar dates (YYYY-MM-DD) in the customer's timezone, both ends inclusive. "
                    + "Use createdFrom/createdTo for when the order was placed and shippedFrom/shippedTo for when it was shipped. "
                    + "For 'last month' or 'this year' work out the dates yourself from today's date.")
    public ListResult listOrders(
            McpTransportContext context,
            @McpToolParam(description = "PLACED or SHIPPED", required = false) List<String> status,
            @McpToolParam(description = "Placed on or after this date, YYYY-MM-DD", required = false) String createdFrom,
            @McpToolParam(description = "Placed on or before this date, YYYY-MM-DD", required = false) String createdTo,
            @McpToolParam(description = "Shipped on or after this date, YYYY-MM-DD", required = false) String shippedFrom,
            @McpToolParam(description = "Shipped on or before this date, YYYY-MM-DD", required = false) String shippedTo,
            @McpToolParam(description = "IANA timezone for the dates, e.g. Europe/Kyiv. Default UTC", required = false) String timezone,
            @McpToolParam(description = "Minimum order total", required = false) BigDecimal minTotal,
            @McpToolParam(description = "Maximum order total", required = false) BigDecimal maxTotal,
            @McpToolParam(description = "Only orders containing this product SKU", required = false) String sku,
            @McpToolParam(description = "Sort by: createdAt, shippedAt or total. Default createdAt", required = false) String sort,
            @McpToolParam(description = "asc or desc. Default desc", required = false) String direction) {

        Map<String, Object> query = filters(statuses(status, CUSTOMER_STATUSES, "PLACED or SHIPPED"),
                createdFrom, createdTo, shippedFrom, shippedTo, timezone, minTotal, maxTotal, sku, sort, direction);
        return ListResult.of(client.get(McpCaller.token(context), orderUrl, "/api/v1/orders", query), maxItems);
    }

    @McpTool(name = "get_order",
            description = "Get one of the current customer's orders by its id, with items and shipment status.")
    public JsonNode getOrder(
            McpTransportContext context,
            @McpToolParam(description = "Order id (UUID), as returned by list_orders") String orderId) {

        UUID id = uuid(orderId, "orderId must be a UUID such as the ids returned by list_orders.");
        return client.get(McpCaller.token(context), orderUrl, "/api/v1/orders/{orderId}", Map.of(), id);
    }

    @McpTool(name = "list_all_orders",
            description = "ADMINISTRATORS ONLY. List the orders of ALL customers, or of one customer when customerId "
                    + "is given. Each order carries its customerId. Cancelled orders are included unless status is set. "
                    + "All filters are optional. Dates are calendar dates (YYYY-MM-DD) in the given timezone, both ends "
                    + "inclusive. For 'last month' or 'this year' work out the dates yourself from today's date.")
    public ListResult listAllOrders(
            McpTransportContext context,
            @McpToolParam(description = "Only the orders of this customer (UUID)", required = false) String customerId,
            @McpToolParam(description = "PLACED, SHIPPED or CANCELLED", required = false) List<String> status,
            @McpToolParam(description = "Placed on or after this date, YYYY-MM-DD", required = false) String createdFrom,
            @McpToolParam(description = "Placed on or before this date, YYYY-MM-DD", required = false) String createdTo,
            @McpToolParam(description = "Shipped on or after this date, YYYY-MM-DD", required = false) String shippedFrom,
            @McpToolParam(description = "Shipped on or before this date, YYYY-MM-DD", required = false) String shippedTo,
            @McpToolParam(description = "IANA timezone for the dates, e.g. Europe/Kyiv. Default UTC", required = false) String timezone,
            @McpToolParam(description = "Minimum order total", required = false) BigDecimal minTotal,
            @McpToolParam(description = "Maximum order total", required = false) BigDecimal maxTotal,
            @McpToolParam(description = "Only orders containing this product SKU", required = false) String sku,
            @McpToolParam(description = "Sort by: createdAt, shippedAt or total. Default createdAt", required = false) String sort,
            @McpToolParam(description = "asc or desc. Default desc", required = false) String direction) {

        String adminId = McpCaller.requireAdmin(context);       // the check comes first
        Map<String, Object> query = filters(statuses(status, ALL_STATUSES, "PLACED, SHIPPED or CANCELLED"),
                createdFrom, createdTo, shippedFrom, shippedTo, timezone, minTotal, maxTotal, sku, sort, direction);
        if (customerId != null && !customerId.isBlank()) {
            query.put("customerId", uuid(customerId.trim(), "customerId must be a UUID."));
        }
        log.info("Admin {} lists orders: {}", adminId, query);       // audit
        return ListResult.of(client.get(McpCaller.token(context), orderUrl, "/api/v1/admin/orders", query), maxItems);
    }

    /** "To" dates are inclusive, so they become the start of the following day ("...Before"). */
    private static Map<String, Object> filters(List<String> status, String createdFrom, String createdTo,
                                               String shippedFrom, String shippedTo, String timezone,
                                               BigDecimal minTotal, BigDecimal maxTotal, String sku,
                                               String sort, String direction) {
        ZoneId zone = zone(timezone);
        Map<String, Object> query = new HashMap<>();
        query.put("status", status);
        query.put("createdFrom", start(createdFrom, zone));
        query.put("createdBefore", endExclusive(createdTo, zone));
        query.put("shippedFrom", start(shippedFrom, zone));
        query.put("shippedBefore", endExclusive(shippedTo, zone));
        query.put("minTotal", minTotal);
        query.put("maxTotal", maxTotal);
        query.put("sku", sku);
        query.put("sort", sort);
        query.put("direction", direction);
        return query;
    }

    private static List<String> statuses(List<String> values, List<String> allowed, String allowedText) {
        if (values == null) {
            return null;
        }
        List<String> statuses = values.stream().map(v -> v.trim().toUpperCase(Locale.ROOT)).toList();
        if (!statuses.stream().allMatch(allowed::contains)) {
            throw new IllegalArgumentException("status must be " + allowedText);
        }
        return statuses;
    }

    private static UUID uuid(String value, String message) {
        try {
            return UUID.fromString(value == null ? "" : value);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(message);
        }
    }

    private static ZoneId zone(String timezone) {
        if (timezone == null || timezone.isBlank()) {
            return ZoneOffset.UTC;
        }
        try {
            return ZoneId.of(timezone);
        } catch (DateTimeException e) {
            throw new IllegalArgumentException("Unknown timezone '" + timezone + "'. Use an IANA name such as Europe/Kyiv.");
        }
    }

    private static Instant start(String date, ZoneId zone) {
        LocalDate d = parse(date);
        return d == null ? null : d.atStartOfDay(zone).toInstant();
    }

    private static Instant endExclusive(String date, ZoneId zone) {
        LocalDate d = parse(date);
        return d == null ? null : d.plusDays(1).atStartOfDay(zone).toInstant();
    }

    private static LocalDate parse(String date) {
        if (date == null || date.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(date);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Invalid date '" + date + "'. Use YYYY-MM-DD.");
        }
    }
}
