package com.logismart.optimizer.service;

import com.logismart.optimizer.model.DataSet;
import com.logismart.optimizer.model.Order;
import com.logismart.optimizer.model.Trip;
import com.logismart.optimizer.model.UnallocatedOrder;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Facade used by both the web layer and the command line: validate -> build trips
 * -> schedule -> KPIs. Contains no HTML/HTTP code, so it can be unit tested alone.
 */
public class OptimizationEngine {

    public OptimizationResult run(DataSet data, OptimizerConfig config) {
        long t0 = System.currentTimeMillis();
        ValidationReport report = new Validator().validate(data);
        config.calibrate(report.getValidOrders(), data.getMatrix());

        RouteOptimizer router = new RouteOptimizer(data.getMatrix());
        AllocationService.Result built = new AllocationService(router, config)
                .buildTrips(report.getValidOrders(), report.getUsableVehicles());
        List<Trip> trips = new ArrayList<>(built.trips);
        List<UnallocatedOrder> unallocated = new ArrayList<>(built.unallocated);
        unallocated.addAll(new Scheduler(router, config).schedule(trips, report.getUsableVehicles()));

        // orders rejected by validation are also reported as not allocated
        Set<String> validIds = new HashSet<>();
        for (Order o : report.getValidOrders()) validIds.add(o.getOrderId());
        for (Order o : data.getOrders()) {
            if (!validIds.contains(o.getOrderId())) unallocated.add(new UnallocatedOrder(o, "Failed validation (see Data Summary)"));
        }

        List<Order> allocatedOrders = new ArrayList<>();
        for (Trip t : trips) allocatedOrders.addAll(t.getOrders());

        KpiCalculator kpi = new KpiCalculator();
        KpiSet baseAll = kpi.baseline(report.getValidOrders(), report.getUsableVehicles());
        KpiSet baseAlloc = kpi.baseline(allocatedOrders, report.getUsableVehicles());
        KpiSet opt = kpi.optimized(trips);
        return new OptimizationResult(report, trips, unallocated, baseAll, baseAlloc, opt, config,
                System.currentTimeMillis() - t0);
    }
}
