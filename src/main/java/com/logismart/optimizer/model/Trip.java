package com.logismart.optimizer.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * One vehicle run: hub -> stop zone(s) -> hub. Orders for the same zone are
 * delivered at one stop, so they add service time but no extra distance.
 */
public class Trip {
    private final String tripId;
    private final String hub;
    private final VehicleType vehicleType;
    private final List<Order> orders = new ArrayList<>();
    private List<String> zoneSequence = new ArrayList<>();
    private double distanceKm;
    private double durationMin;

    // filled by the scheduler
    private Vehicle vehicle;
    private int day;
    private double departureMin;
    private double returnMin;
    private final List<StopResult> stopResults = new ArrayList<>();

    public Trip(String tripId, String hub, VehicleType vehicleType) {
        this.tripId = tripId;
        this.hub = hub;
        this.vehicleType = vehicleType;
    }

    public void addOrder(Order o) { orders.add(o); }

    public double getLoadKg() {
        double sum = 0;
        for (Order o : orders) sum += o.getWeightKg();
        return sum;
    }

    /** Most urgent priority rank in the trip (1 = High). */
    public int getBestPriorityRank() {
        int best = Integer.MAX_VALUE;
        for (Order o : orders) best = Math.min(best, o.getPriority().getRank());
        return best;
    }

    /** Earliest non-flexible window start in the trip; flexible-only trips sort last. */
    public int getEarliestFixedWindowStart() {
        int best = Integer.MAX_VALUE;
        for (Order o : orders) if (!o.getWindow().isFlexible()) best = Math.min(best, o.getWindow().getStartMin());
        return best;
    }

    public String getTripId() { return tripId; }
    public String getHub() { return hub; }
    public VehicleType getVehicleType() { return vehicleType; }
    public List<Order> getOrders() { return Collections.unmodifiableList(orders); }
    public List<String> getZoneSequence() { return zoneSequence; }
    public void setZoneSequence(List<String> seq) { this.zoneSequence = new ArrayList<>(seq); }
    public double getDistanceKm() { return distanceKm; }
    public void setDistanceKm(double d) { this.distanceKm = d; }
    public double getDurationMin() { return durationMin; }
    public void setDurationMin(double d) { this.durationMin = d; }
    public Vehicle getVehicle() { return vehicle; }
    public void setVehicle(Vehicle v) { this.vehicle = v; }
    public int getDay() { return day; }
    public void setDay(int day) { this.day = day; }
    public double getDepartureMin() { return departureMin; }
    public void setDepartureMin(double m) { this.departureMin = m; }
    public double getReturnMin() { return returnMin; }
    public void setReturnMin(double m) { this.returnMin = m; }
    public List<StopResult> getStopResults() { return stopResults; }

    public double getCost() { return vehicle == null ? 0 : distanceKm * vehicle.getCostPerKm(); }

    public String routeText() {
        StringBuilder sb = new StringBuilder(hub);
        for (String z : zoneSequence) sb.append(" > ").append(z);
        sb.append(" > ").append(hub);
        return sb.toString();
    }

    /** Arrival/delay outcome for one order on this trip. */
    public static class StopResult {
        private final Order order;
        private final double arrivalMin;
        private final double delayMin;
        private final String status;

        public StopResult(Order order, double arrivalMin, double delayMin, String status) {
            this.order = order;
            this.arrivalMin = arrivalMin;
            this.delayMin = delayMin;
            this.status = status;
        }

        public Order getOrder() { return order; }
        public double getArrivalMin() { return arrivalMin; }
        public double getDelayMin() { return delayMin; }
        public String getStatus() { return status; }
    }
}
