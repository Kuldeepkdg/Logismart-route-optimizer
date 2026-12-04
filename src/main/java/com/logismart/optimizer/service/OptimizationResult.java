package com.logismart.optimizer.service;

import com.logismart.optimizer.model.Trip;
import com.logismart.optimizer.model.UnallocatedOrder;

import java.util.List;

public class OptimizationResult {
    private final ValidationReport validation;
    private final List<Trip> trips;
    private final List<UnallocatedOrder> unallocated;
    private final KpiSet baselineAll;
    private final KpiSet baselineAllocated;
    private final KpiSet optimized;
    private final OptimizerConfig config;
    private final long runtimeMs;

    public OptimizationResult(ValidationReport validation, List<Trip> trips, List<UnallocatedOrder> unallocated,
                              KpiSet baselineAll, KpiSet baselineAllocated, KpiSet optimized,
                              OptimizerConfig config, long runtimeMs) {
        this.validation = validation;
        this.trips = trips;
        this.unallocated = unallocated;
        this.baselineAll = baselineAll;
        this.baselineAllocated = baselineAllocated;
        this.optimized = optimized;
        this.config = config;
        this.runtimeMs = runtimeMs;
    }

    public ValidationReport getValidation() { return validation; }
    public List<Trip> getTrips() { return trips; }
    public List<UnallocatedOrder> getUnallocated() { return unallocated; }
    public KpiSet getBaselineAll() { return baselineAll; }
    public KpiSet getBaselineAllocated() { return baselineAllocated; }
    public KpiSet getOptimized() { return optimized; }
    public OptimizerConfig getConfig() { return config; }
    public long getRuntimeMs() { return runtimeMs; }

    public int allocatedOrders() { return optimized.orders; }

    public double allocationRatePct() {
        int total = validation.getTotalOrders();
        return total == 0 ? 0 : allocatedOrders() * 100.0 / total;
    }

    public int shiftsUsed() {
        int max = 0;
        for (Trip t : trips) max = Math.max(max, t.getDay());
        return max;
    }

    public long ordersOnDay(int day) {
        return trips.stream().filter(t -> t.getDay() == day).mapToLong(t -> t.getOrders().size()).sum();
    }

    /** Driving + service + waiting minutes used / minutes available on the shifts used. */
    public double fleetTimeUtilisationPct() {
        double used = 0;
        for (Trip t : trips) used += t.getReturnMin() - t.getDepartureMin();
        double available = 0;
        for (var v : validation.getUsableVehicles()) available += v.getMaxWorkingMinutes();
        available *= shiftsUsed();
        return available == 0 ? 0 : used / available * 100.0;
    }
}
