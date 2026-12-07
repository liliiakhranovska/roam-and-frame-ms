package com.roamandframe.order.api;

import com.roamandframe.order.exception.OrderNotFoundException;
import com.roamandframe.order.exception.ShippingUnavailableException;
import com.roamandframe.mcpsupport.ListResult;
import com.roamandframe.order.model.OrderFilter;
import com.roamandframe.order.model.OrderStatus;
import com.roamandframe.order.service.OrderService;
import io.modelcontextprotocol.common.McpTransportContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import com.roamandframe.mcpsupport.McpCustomer;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;

@Component
class OrderMcpTools {

    private static final Logger log = LoggerFactory.getLogger(OrderMcpTools.class);

    private final OrderService orderService;
    private final int maxItems;

    OrderMcpTools(OrderService orderService, @Value("${mcp.max-items}") int maxItems) {
        this.orderService = orderService;
        this.maxItems = maxItems;
    }

    @McpTool(name = "list_orders",
            description = "List the current customer's orders (placed or shipped). All filters are optional. "
                    + "Dates are calendar dates (YYYY-MM-DD) in the customer's timezone, both ends inclusive. "
                    + "Use createdFrom/createdTo for when the order was placed and shippedFrom/shippedTo for when it was shipped. "
                    + "For 'last month' or 'this year' work out the dates yourself from today's date.")
    public ListResult<OrderResponse> listOrders(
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

        UUID customerId = McpCustomer.id(context);
        return guarded(() -> {
            ZoneId zone = zone(timezone);
            OrderFilter filter = OrderFilterFactory.create(customerId,
                    OrderFilterFactory.customerStatuses(statuses(status, "PLACED or SHIPPED")),
                    start(createdFrom, zone), endExclusive(createdTo, zone),
                    start(shippedFrom, zone), endExclusive(shippedTo, zone),
                    minTotal, maxTotal, sku,
                    orDefault(sort, "createdAt"), orDefault(direction, "desc"));
            List<OrderResponse> orders = orderService.searchOrders(filter).stream().map(OrderResponse::from).toList();
            return ListResult.of(orders, maxItems);
        });
    }

    @McpTool(name = "get_order",
            description = "Get one of the current customer's orders by its id, with items and shipment status.")
    public OrderResponse getOrder(
            McpTransportContext context,
            @McpToolParam(description = "Order id (UUID), as returned by list_orders") String orderId) {

        UUID customerId = McpCustomer.id(context);
        UUID id = orderId(orderId);
        return guarded(() -> OrderResponse.from(orderService.getOrder(customerId, id)));
    }

    @McpTool(name = "list_all_orders",
            description = "ADMINISTRATORS ONLY. List the orders of ALL customers, or of one customer when customerId "
                    + "is given. Each order carries its customerId. Cancelled orders are included unless status is set. "
                    + "All filters are optional. Dates are calendar dates (YYYY-MM-DD) in the given timezone, both ends "
                    + "inclusive. For 'last month' or 'this year' work out the dates yourself from today's date.")
    public ListResult<AdminOrderResponse> listAllOrders(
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

        UUID adminId = McpCustomer.requireAdmin(context);       // the check comes first
        return guarded(() -> {
            ZoneId zone = zone(timezone);
            OrderFilter filter = OrderFilterFactory.create(optionalUuid(customerId, "customerId"),
                    statuses(status, "PLACED, SHIPPED or CANCELLED"),
                    start(createdFrom, zone), endExclusive(createdTo, zone),
                    start(shippedFrom, zone), endExclusive(shippedTo, zone),
                    minTotal, maxTotal, sku,
                    orDefault(sort, "createdAt"), orDefault(direction, "desc"));
            log.info("Admin {} lists orders: {}", adminId, filter);       // audit
            List<AdminOrderResponse> orders = orderService.searchOrders(filter).stream()
                    .map(AdminOrderResponse::from).toList();
            return ListResult.of(orders, maxItems);
        });
    }

    /** Messages of these exceptions are written for the model; anything else is logged and hidden. */
    private static <T> T guarded(Supplier<T> call) {
        try {
            return call.get();
        } catch (OrderNotFoundException | ShippingUnavailableException | IllegalArgumentException e) {
            throw e;
        } catch (ResponseStatusException e) {          // a filter rejected by OrderFilterFactory
            throw new IllegalArgumentException(e.getReason());
        } catch (RuntimeException e) {
            log.error("MCP tool failed", e);
            throw new IllegalStateException("The order service could not answer this request.");
        }
    }

    private static UUID orderId(String value) {
        try {
            return UUID.fromString(value == null ? "" : value);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("orderId must be a UUID such as the ids returned by list_orders.");
        }
    }

    private static String orDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private static Set<OrderStatus> statuses(List<String> values, String allowed) {
        if (values == null || values.isEmpty()) {
            return null;
        }
        try {
            return values.stream().map(v -> OrderStatus.valueOf(v.trim().toUpperCase(Locale.ROOT)))
                    .collect(Collectors.toSet());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("status must be " + allowed);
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

    /** Start of the given local day. */
    private static Instant start(String date, ZoneId zone) {
        LocalDate d = parse(date);
        return d == null ? null : d.atStartOfDay(zone).toInstant();
    }

    /** Start of the day AFTER the given date: the exclusive upper bound that makes "to" inclusive. */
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

    private static UUID optionalUuid(String value, String name) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(value.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(name + " must be a UUID.");
        }
    }
}
