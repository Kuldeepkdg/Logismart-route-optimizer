package com.logismart.optimizer.service;

import com.logismart.optimizer.model.DeliveryWindow;
import com.logismart.optimizer.model.Order;

import java.util.List;

/**
 * Planning parameters. Values can come from environment variables so the same
 * container image can be configured per environment (cloud-native principle).
 * A value of 0 for roadFactor/speed means "calibrate from the supplied data".
 */
public class OptimizerConfig {
    private double roadFactor;          // multiplier applied to matrix km to get road km
    private double avgSpeedKmph;        // average driving speed
    private int maxZonesPerTrip = 3;    // keeps each trip short and timing realistic
    private int planningDays = 10;      // horizon: number of shifts the plan may use
    private int shiftStartMin = DeliveryWindow.DAY_START; // 08:00 earliest departure
    private int hubCloseMin = 20 * 60;                     // 20:00 latest return to hub
    private double onTimeToleranceMin = 12.0;  // status thresholds derived from the dataset
    private double atRiskLimitMin = 28.0;

    public static OptimizerConfig fromEnvironment() {
        OptimizerConfig c = new OptimizerConfig();
        c.roadFactor = envDouble("ROAD_FACTOR", 0);
        c.avgSpeedKmph = envDouble("AVG_SPEED_KMPH", 0);
        c.maxZonesPerTrip = (int) envDouble("MAX_ZONES_PER_TRIP", 3);
        c.planningDays = (int) envDouble("PLANNING_DAYS", 10);
        return c;
    }

    private static double envDouble(String name, double def) {
        String v = System.getenv(name);
        if (v == null || v.isBlank()) return def;
        try {
            return Double.parseDouble(v.trim());
        } catch (NumberFormatException e) {
            System.err.println("WARN: environment variable " + name + "='" + v + "' is not a number, using " + def);
            return def;
        }
    }

    /**
     * Fills roadFactor and speed from the data when they were not set explicitly:
     * roadFactor = sum(Distance_Km) / sum(matrix hub->zone km)
     * speed      = sum(Existing_Planned_Distance_Km) / sum(Existing_Estimated_Time_Min - Service_Time_Min) * 60
     */
    public OptimizerConfig calibrate(List<Order> orders, DistanceMatrix matrix) {
        if (roadFactor <= 0) {
            double road = 0, straight = 0;
            for (Order o : orders) {
                road += o.getDistanceKm();
                straight += matrix.distance(o.getOriginHub(), o.getDestinationZone());
            }
            roadFactor = straight > 0 ? road / straight : 1.0;
        }
        if (avgSpeedKmph <= 0) {
            double km = 0, min = 0;
            for (Order o : orders) {
                km += o.getExistingPlannedDistanceKm();
                min += o.getExistingEstimatedTimeMin() - o.getServiceTimeMin();
            }
            avgSpeedKmph = min > 0 ? km / min * 60.0 : 30.0;
        }
        return this;
    }

    public double travelMinutes(double roadKm) { return roadKm / avgSpeedKmph * 60.0; }

    public String statusFor(double delayMin) {
        if (delayMin <= onTimeToleranceMin) return "On Time";
        if (delayMin <= atRiskLimitMin) return "At Risk";
        return "Delayed";
    }

    public double getRoadFactor() { return roadFactor; }
    public OptimizerConfig setRoadFactor(double v) { roadFactor = v; return this; }
    public double getAvgSpeedKmph() { return avgSpeedKmph; }
    public OptimizerConfig setAvgSpeedKmph(double v) { avgSpeedKmph = v; return this; }
    public int getMaxZonesPerTrip() { return maxZonesPerTrip; }
    public OptimizerConfig setMaxZonesPerTrip(int v) { maxZonesPerTrip = v; return this; }
    public int getPlanningDays() { return planningDays; }
    public OptimizerConfig setPlanningDays(int v) { planningDays = v; return this; }
    public int getShiftStartMin() { return shiftStartMin; }
    public int getHubCloseMin() { return hubCloseMin; }
    public double getOnTimeToleranceMin() { return onTimeToleranceMin; }
    public double getAtRiskLimitMin() { return atRiskLimitMin; }
}
