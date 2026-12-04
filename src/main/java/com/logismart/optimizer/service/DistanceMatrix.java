package com.logismart.optimizer.service;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Weighted graph of hubs and zones stored as an adjacency map
 * (node -> (neighbour -> km)). Lookup of one edge is O(1).
 */
public class DistanceMatrix {
    private final Map<String, Map<String, Double>> adjacency = new LinkedHashMap<>();

    public void put(String from, String to, double km) {
        adjacency.computeIfAbsent(from, k -> new LinkedHashMap<>()).put(to, km);
    }

    public boolean hasNode(String node) { return adjacency.containsKey(node); }

    public boolean hasEdge(String from, String to) {
        return adjacency.containsKey(from) && adjacency.get(from).containsKey(to);
    }

    /** @throws IllegalArgumentException if either node or the edge is unknown */
    public double distance(String from, String to) {
        if (from.equals(to)) return 0.0;
        Map<String, Double> row = adjacency.get(from);
        if (row == null || !row.containsKey(to)) {
            throw new IllegalArgumentException("No distance from '" + from + "' to '" + to + "'");
        }
        return row.get(to);
    }

    public Set<String> nodes() {
        Set<String> all = new LinkedHashSet<>(adjacency.keySet());
        for (Map<String, Double> r : adjacency.values()) all.addAll(r.keySet());
        return Collections.unmodifiableSet(all);
    }

    public int size() { return adjacency.size(); }
}
