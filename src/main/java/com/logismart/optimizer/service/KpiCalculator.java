package com.logismart.optimizer.service;

import com.logismart.optimizer.model.Order;
import com.logismart.optimizer.model.Trip;
import com.logismart.optimizer.model.Vehicle;
import com.logismart.optimizer.model.VehicleType;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Baseline and optimized KPIs (formulas follow the "Formula Guidance" sheet).
 * Baseline assumption: the current plan dispatches each order as its own run,
 * so one order = one trip and its distance is Existing_Planned_Distance_Km.
 */
public class KpiCalculator {

    public KpiSet baseline(List<Order> orders, List<Vehicle> fleet) {
        Map<VehicleType, Double> costPerKm = new EnumMap<>(VehicleType.class);
        Map<VehicleType, Double> capacity = new EnumMap<>(VehicleType.class);
        for (Vehicle v : fleet) {
            costPerKm.putIfAbsent(v.getType(), v.getCostPerKm());
            capacity.putIfAbsent(v.getType(), v.getCapacityKg());
        }
        KpiSet k = new KpiSet();
        double utilSum = 0, delaySum = 0;
        for (Order o : orders) {
            k.orders++;
            k.trips++;
            k.totalDistanceKm += o.getExistingPlannedDistanceKm();
            k.totalCostInr += o.getExistingPlannedDistanceKm() * costPerKm.getOrDefault(o.getRequiredVehicleType(), 0.0);
            utilSum += o.getWeightKg() / capacity.getOrDefault(o.getRequiredVehicleType(), 1.0);
            delaySum += o.getDelayMin();
            switch (o.getDeliveryStatus()) {
                case "On Time": k.onTime++; break;
                case "At Risk": k.atRisk++; break;
                default: k.delayed++;
            }
        }
        finish(k, utilSum, delaySum);
        return k;
    }

    public KpiSet optimized(List<Trip> trips) {
        KpiSet k = new KpiSet();
        double utilSum = 0, delaySum = 0;
        for (Trip t : trips) {
            k.trips++;
            k.totalDistanceKm += t.getDistanceKm();
            k.totalCostInr += t.getCost();
            utilSum += t.getLoadKg() / t.getVehicle().getCapacityKg();
            for (Trip.StopResult s : t.getStopResults()) {
                k.orders++;
                delaySum += s.getDelayMin();
                switch (s.getStatus()) {
                    case "On Time": k.onTime++; break;
                    case "At Risk": k.atRisk++; break;
                    default: k.delayed++;
                }
            }
        }
        finish(k, utilSum, delaySum);
        return k;
    }

    private void finish(KpiSet k, double utilSum, double delaySum) {
        k.distancePerOrderKm = k.orders == 0 ? 0 : k.totalDistanceKm / k.orders;
        k.avgLoadUtilisationPct = k.trips == 0 ? 0 : utilSum / k.trips * 100.0;
        k.avgDelayMin = k.orders == 0 ? 0 : delaySum / k.orders;
    }
}
