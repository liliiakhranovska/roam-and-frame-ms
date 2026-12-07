package com.roamandframe.gateway.mcp;

import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;

record ListResult(List<JsonNode> items, int total, boolean truncated, String note) {

    static ListResult of(JsonNode array, int max) {
        List<JsonNode> all = new ArrayList<>();
        array.forEach(all::add);
        boolean truncated = all.size() > max;
        String note = truncated
                ? "Showing the first " + max + " of " + all.size() + ". Narrow the search with filters to see the rest."
                : null;
        return new ListResult(truncated ? all.subList(0, max) : all, all.size(), truncated, note);
    }
}
