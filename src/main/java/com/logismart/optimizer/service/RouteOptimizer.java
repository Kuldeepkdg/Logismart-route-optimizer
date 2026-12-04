package com.logismart.optimizer.service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Orders the stops of one trip. Nearest-neighbour builds a first route in
 * O(k^2); a 2-opt pass then removes crossing legs. With k <= 3 zones per trip
 * this is effectively optimal and runs in microseconds.
 */
public class RouteOptimizer {
    private final DistanceMatrix matrix;

    public RouteOptimizer(DistanceMatrix matrix) { this.matrix = matrix; }

    public List<String> nearestNeighbour(String hub, Collection<String> zones) {
        Set<String> remaining = new LinkedHashSet<>(zones);
        remaining.remove(hub);
        List<String> route = new ArrayList<>();
        String current = hub;
        while (!remaining.isEmpty()) {
            String best = null;
            double bestKm = Double.MAX_VALUE;
            for (String z : remaining) {
                double d = matrix.distance(current, z);
                if (d < bestKm || (d == bestKm && best != null && z.compareTo(best) < 0)) {
                    bestKm = d;
                    best = z;
                }
            }
            route.add(best);
            remaining.remove(best);
            current = best;
        }
        return route;
    }

    /** 2-opt improvement on a closed tour hub -> route -> hub. */
    public List<String> twoOpt(String hub, List<String> route) {
        List<String> best = new ArrayList<>(route);
        boolean improved = true;
        while (improved) {
            improved = false;
            for (int i = 0; i < best.size() - 1; i++) {
                for (int j = i + 1; j < best.size(); j++) {
                    List<String> candidate = new ArrayList<>(best.subList(0, i));
                    List<String> middle = new ArrayList<>(best.subList(i, j + 1));
                    java.util.Collections.reverse(middle);
                    candidate.addAll(middle);
                    candidate.addAll(best.subList(j + 1, best.size()));
                    if (tourKm(hub, candidate) + 1e-9 < tourKm(hub, best)) {
                        best = candidate;
                        improved = true;
                    }
                }
            }
        }
        return best;
    }

    public List<String> optimise(String hub, Collection<String> zones) {
        return twoOpt(hub, nearestNeighbour(hub, zones));
    }

    /** Matrix (straight-line style) km for hub -> route -> hub. */
    public double tourKm(String hub, List<String> route) {
        double km = 0;
        String prev = hub;
        for (String z : route) {
            km += matrix.distance(prev, z);
            prev = z;
        }
        km += matrix.distance(prev, hub);
        return km;
    }

    public DistanceMatrix getMatrix() { return matrix; }
}
