package com.logismart.optimizer.service;

import com.logismart.optimizer.model.Order;
import com.logismart.optimizer.model.Trip;
import com.logismart.optimizer.model.UnallocatedOrder;
import com.logismart.optimizer.model.Vehicle;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Assigns each trip to a concrete vehicle, shift (day) and departure time.
 *
 * Rules (hard constraints): vehicle must be Available, at the trip's hub, of the
 * required type; trips on one vehicle may not overlap; no departure before 08:00
 * and no return after 20:00 (hub closing);
 * on each shift the time from the vehicle's first departure to its last return
 * may not exceed Max_Working_Minutes.
 * Policy: trips are taken in priority order. On each day the slot with the
 * lowest maximum delay is chosen; if even that slot would make an order
 * "Delayed" (> 28 min late) the trip is moved to the next shift. If no shift in
 * the horizon is acceptable, the least-late feasible slot is used; if no slot
 * exists at all, the trip's orders are reported as unallocated with a reason.
 */
public class Scheduler {
    private final RouteOptimizer router;
    private final OptimizerConfig config;

    public Scheduler(RouteOptimizer router, OptimizerConfig config) {
        this.router = router;
        this.config = config;
    }

    /** Busy intervals of one vehicle on one day. */
    private static class Interval {
        final double start, end;
        Interval(double s, double e) { start = s; end = e; }
    }

    private static class Slot {
        Vehicle vehicle;
        int day;
        double start;
        double maxDelay;
        double totalDelay;
    }

    public static final Comparator<Trip> TRIP_ORDER = Comparator
            .comparingInt(Trip::getBestPriorityRank)
            .thenComparingInt(Trip::getEarliestFixedWindowStart)
            .thenComparing(Trip::getTripId);

    public List<UnallocatedOrder> schedule(List<Trip> trips, List<Vehicle> vehicles) {
        List<UnallocatedOrder> unallocated = new ArrayList<>();
        Map<String, List<Interval>> busy = new HashMap<>(); // vehicleId|day -> intervals
        List<Trip> ordered = new ArrayList<>(trips);
        ordered.sort(TRIP_ORDER);

        for (Trip trip : ordered) {
            Slot chosen = null;
            Slot leastLate = null;
            for (int day = 1; day <= config.getPlanningDays() && chosen == null; day++) {
                Slot bestToday = null;
                for (Vehicle v : vehicles) {
                    if (!v.isAvailable() || !v.getHub().equals(trip.getHub()) || v.getType() != trip.getVehicleType()) continue;
                    Slot s = earliestSlot(trip, v, day, busy.getOrDefault(v.getVehicleId() + "|" + day, List.of()));
                    if (s == null) continue;
                    if (bestToday == null || better(s, bestToday)) bestToday = s;
                }
                if (bestToday == null) continue;
                if (leastLate == null || bestToday.maxDelay < leastLate.maxDelay) leastLate = bestToday;
                if (bestToday.maxDelay <= config.getAtRiskLimitMin()) chosen = bestToday;
            }
            if (chosen == null) chosen = leastLate;
            if (chosen == null) {
                for (Order o : trip.getOrders())
                    unallocated.add(new UnallocatedOrder(o, "No vehicle time left within the " + config.getPlanningDays() + "-shift planning horizon"));
                trip.setVehicle(null);
                continue;
            }
            apply(trip, chosen);
            busy.computeIfAbsent(chosen.vehicle.getVehicleId() + "|" + chosen.day, k -> new ArrayList<>())
                    .add(new Interval(trip.getDepartureMin(), trip.getReturnMin()));
        }
        trips.removeIf(t -> t.getVehicle() == null);
        return unallocated;
    }

    private static boolean better(Slot a, Slot b) {
        if (a.maxDelay != b.maxDelay) return a.maxDelay < b.maxDelay;
        if (a.start != b.start) return a.start < b.start;
        return a.vehicle.getVehicleId().compareTo(b.vehicle.getVehicleId()) < 0;
    }

    private Slot earliestSlot(Trip trip, Vehicle v, int day, List<Interval> intervals) {
        // working span of the vehicle on this day so far (first departure .. last return)
        double dayFirst = Double.MAX_VALUE, dayLast = -Double.MAX_VALUE;
        for (Interval i : intervals) { dayFirst = Math.min(dayFirst, i.start); dayLast = Math.max(dayLast, i.end); }
        double desired = desiredDeparture(trip);
        List<Double> candidates = new ArrayList<>();
        candidates.add(desired);
        for (Interval i : intervals) if (i.end > desired) candidates.add(i.end);
        candidates.sort(Double::compare);
        for (double start : candidates) {
            Simulation sim = simulate(trip, start);
            double spanStart = Math.min(dayFirst, start);
            double spanEnd = Math.max(dayLast, sim.returnMin);
            if (spanEnd - spanStart > v.getMaxWorkingMinutes() + 1e-9) continue; // Max_Working_Minutes per shift
            if (sim.returnMin > config.getHubCloseMin() + 1e-9) continue;          // hub closes at 20:00
            boolean overlap = false;
            for (Interval i : intervals) if (start < i.end - 1e-9 && sim.returnMin > i.start + 1e-9) { overlap = true; break; }
            if (overlap) continue;
            Slot s = new Slot();
            s.vehicle = v;
            s.day = day;
            s.start = start;
            s.maxDelay = sim.maxDelay;
            s.totalDelay = sim.totalDelay;
            return s;
        }
        return null;
    }

    /** Leave so that the first fixed-window stop is reached at its window start (never before 08:00). */
    double desiredDeparture(Trip trip) {
        double travel = 0;
        String prev = trip.getHub();
        for (String z : trip.getZoneSequence()) {
            travel += config.travelMinutes(router.getMatrix().distance(prev, z) * config.getRoadFactor());
            prev = z;
            for (Order o : trip.getOrders()) {
                if (o.getDestinationZone().equals(z) && !o.getWindow().isFlexible()) {
                    return Math.max(config.getShiftStartMin(), o.getWindow().getStartMin() - travel);
                }
            }
        }
        return config.getShiftStartMin();
    }

    static class Simulation {
        double returnMin;
        double maxDelay;
        double totalDelay;
        final List<Trip.StopResult> stops = new ArrayList<>();
    }

    /** Drives the route from a departure time; waits at a stop if it arrives before the window opens. */
    Simulation simulate(Trip trip, double departure) {
        Simulation sim = new Simulation();
        double t = departure;
        String prev = trip.getHub();
        for (String z : trip.getZoneSequence()) {
            t += config.travelMinutes(router.getMatrix().distance(prev, z) * config.getRoadFactor());
            prev = z;
            List<Order> atStop = new ArrayList<>();
            for (Order o : trip.getOrders()) if (o.getDestinationZone().equals(z)) atStop.add(o);
            atStop.sort(Comparator.comparingInt((Order o) -> o.getWindow().getEndMin()).thenComparing(Order::getOrderId));
            for (Order o : atStop) {
                if (!o.getWindow().isFlexible() && t < o.getWindow().getStartMin()) t = o.getWindow().getStartMin();
                double delay = Math.max(0, t - o.getWindow().getEndMin());
                sim.stops.add(new Trip.StopResult(o, t, delay, config.statusFor(delay)));
                sim.maxDelay = Math.max(sim.maxDelay, delay);
                sim.totalDelay += delay;
                t += o.getServiceTimeMin();
            }
        }
        t += config.travelMinutes(router.getMatrix().distance(prev, trip.getHub()) * config.getRoadFactor());
        sim.returnMin = t;
        return sim;
    }

    private void apply(Trip trip, Slot slot) {
        Simulation sim = simulate(trip, slot.start);
        trip.setVehicle(slot.vehicle);
        trip.setDay(slot.day);
        trip.setDepartureMin(slot.start);
        trip.setReturnMin(sim.returnMin);
        trip.getStopResults().clear();
        trip.getStopResults().addAll(sim.stops);
    }
}
