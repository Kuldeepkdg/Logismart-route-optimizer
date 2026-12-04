package com.logismart.optimizer.service;

import com.logismart.optimizer.model.Order;
import com.logismart.optimizer.model.Trip;
import com.logismart.optimizer.model.UnallocatedOrder;
import com.logismart.optimizer.model.Vehicle;
import com.logismart.optimizer.model.VehicleType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.TreeMap;

/**
 * Groups orders into vehicle trips (greedy consolidation).
 *
 * For every (hub, vehicle type):
 *  1. All orders go into a PriorityQueue: High before Medium before Low,
 *     then earlier delivery window, then heavier package first.
 *  2. The head of the queue seeds a new trip.
 *  3. The trip is filled with other pending orders - same zone first (no extra km),
 *     then the nearest other zone - while capacity, window compatibility,
 *     max-zones and the working-time limit all still hold.
 *  4. Repeat until the queue is empty. Assigned orders are skipped lazily
 *     when they reach the head of the queue (lazy deletion keeps poll O(log n)).
 */
public class AllocationService {

    public static final Comparator<Order> ORDER_PRIORITY = Comparator
            .comparingInt((Order o) -> o.getPriority().getRank())
            .thenComparingInt(o -> o.getWindow().isFlexible() ? Integer.MAX_VALUE : o.getWindow().getStartMin())
            .thenComparing(Comparator.comparingDouble(Order::getWeightKg).reversed())
            .thenComparing(Order::getOrderId);

    private final RouteOptimizer router;
    private final OptimizerConfig config;

    public AllocationService(RouteOptimizer router, OptimizerConfig config) {
        this.router = router;
        this.config = config;
    }

    public static class Result {
        public final List<Trip> trips = new ArrayList<>();
        public final List<UnallocatedOrder> unallocated = new ArrayList<>();
    }

    public Result buildTrips(List<Order> orders, List<Vehicle> vehicles) {
        Result result = new Result();

        // capacity / working minutes per (hub, type) from the usable fleet
        Map<String, Double> capacity = new LinkedHashMap<>();
        Map<String, Double> workMinutes = new LinkedHashMap<>();
        for (Vehicle v : vehicles) {
            String key = key(v.getHub(), v.getType());
            capacity.merge(key, v.getCapacityKg(), Math::min);
            workMinutes.merge(key, v.getMaxWorkingMinutes(), Math::min);
        }

        // group orders by hub+type (TreeMap gives a stable processing order)
        Map<String, List<Order>> groups = new TreeMap<>();
        for (Order o : orders) groups.computeIfAbsent(key(o.getOriginHub(), o.getRequiredVehicleType()), k -> new ArrayList<>()).add(o);

        int tripCounter = 0;
        for (Map.Entry<String, List<Order>> g : groups.entrySet()) {
            Double cap = capacity.get(g.getKey());
            Double maxMin = workMinutes.get(g.getKey());
            if (cap == null) {
                for (Order o : g.getValue())
                    result.unallocated.add(new UnallocatedOrder(o, "No available " + o.getRequiredVehicleType().getLabel() + " at " + o.getOriginHub()));
                continue;
            }
            PriorityQueue<Order> queue = new PriorityQueue<>(ORDER_PRIORITY);
            queue.addAll(g.getValue());
            Map<String, List<Order>> pendingByZone = new TreeMap<>();
            for (Order o : g.getValue()) pendingByZone.computeIfAbsent(o.getDestinationZone(), k -> new ArrayList<>()).add(o);
            for (List<Order> l : pendingByZone.values()) l.sort(ORDER_PRIORITY);
            Set<String> assigned = new HashSet<>();

            while (!queue.isEmpty()) {
                Order seed = queue.poll();
                if (assigned.contains(seed.getOrderId())) continue; // lazy deletion
                String hub = seed.getOriginHub();
                VehicleType type = seed.getRequiredVehicleType();

                if (seed.getWeightKg() > cap) {
                    result.unallocated.add(new UnallocatedOrder(seed, "Weight exceeds " + type.getLabel() + " capacity"));
                    assigned.add(seed.getOrderId());
                    pendingByZone.get(seed.getDestinationZone()).remove(seed);
                    continue;
                }
                Trip trip = new Trip(String.format("T%04d", ++tripCounter), hub, type);
                if (estimateDuration(hub, List.of(seed)) > maxMin) {
                    result.unallocated.add(new UnallocatedOrder(seed, "Single delivery cannot be completed within one shift"));
                    assigned.add(seed.getOrderId());
                    pendingByZone.get(seed.getDestinationZone()).remove(seed);
                    tripCounter--;
                    continue;
                }
                addToTrip(trip, seed, assigned, pendingByZone);
                fillTrip(trip, cap, maxMin, assigned, pendingByZone);

                List<String> seq = router.optimise(hub, zonesOf(trip.getOrders()));
                trip.setZoneSequence(seq);
                double roadKm = router.tourKm(hub, seq) * config.getRoadFactor();
                trip.setDistanceKm(roadKm);
                trip.setDurationMin(estimateDuration(hub, trip.getOrders()));
                result.trips.add(trip);
            }
        }
        return result;
    }

    private void fillTrip(Trip trip, double cap, double maxMin, Set<String> assigned,
                          Map<String, List<Order>> pendingByZone) {
        String hub = trip.getHub();
        boolean added = true;
        while (added) {
            added = false;
            Set<String> tripZones = zonesOf(trip.getOrders());
            // candidate zones: zones already in the trip first, then others by nearest distance to the trip
            List<String> candidateZones = new ArrayList<>(tripZones);
            List<String> others = new ArrayList<>();
            for (String z : pendingByZone.keySet()) if (!tripZones.contains(z) && !pendingByZone.get(z).isEmpty()) others.add(z);
            others.sort(Comparator.comparingDouble((String z) -> nearestDistance(z, tripZones)).thenComparing(z -> z));
            if (tripZones.size() < config.getMaxZonesPerTrip()) candidateZones.addAll(others);

            for (String zone : candidateZones) {
                List<Order> pending = pendingByZone.get(zone);
                if (pending == null) continue;
                for (Order cand : new ArrayList<>(pending)) {
                    if (trip.getLoadKg() + cand.getWeightKg() > cap) continue;
                    if (!windowFits(trip, cand)) continue;
                    List<Order> trial = new ArrayList<>(trip.getOrders());
                    trial.add(cand);
                    if (estimateDuration(hub, trial) > maxMin) continue;
                    addToTrip(trip, cand, assigned, pendingByZone);
                    added = true;
                    break;
                }
                if (added) break;
            }
        }
    }

    private static boolean windowFits(Trip trip, Order cand) {
        for (Order o : trip.getOrders()) if (!o.getWindow().compatibleWith(cand.getWindow())) return false;
        return true;
    }

    private void addToTrip(Trip trip, Order o, Set<String> assigned, Map<String, List<Order>> pendingByZone) {
        trip.addOrder(o);
        assigned.add(o.getOrderId());
        pendingByZone.get(o.getDestinationZone()).remove(o);
    }

    private double nearestDistance(String zone, Set<String> tripZones) {
        double best = Double.MAX_VALUE;
        for (String t : tripZones) best = Math.min(best, router.getMatrix().distance(t, zone));
        return best;
    }

    /** Driving time on the optimised route plus service time of every order (no waiting). */
    double estimateDuration(String hub, List<Order> orders) {
        List<String> seq = router.optimise(hub, zonesOf(orders));
        double minutes = config.travelMinutes(router.tourKm(hub, seq) * config.getRoadFactor());
        for (Order o : orders) minutes += o.getServiceTimeMin();
        return minutes;
    }

    static Set<String> zonesOf(List<Order> orders) {
        Set<String> z = new LinkedHashSet<>();
        for (Order o : orders) z.add(o.getDestinationZone());
        return z;
    }

    static String key(String hub, VehicleType type) { return hub + "|" + type.name(); }
}
