package com.logismart.optimizer.model;

/**
 * One delivery order from the "Delivery Orders" sheet.
 * Baseline fields (existing plan) are kept so the KPI module can compare
 * the current plan with the optimized plan on the same set of orders.
 */
public class Order {
    private final String orderId;
    private final String originHub;
    private final String destinationZone;
    private final double distanceKm;
    private final double weightKg;
    private final Priority priority;
    private final DeliveryWindow window;
    private final VehicleType requiredVehicleType;
    private final double serviceTimeMin;
    private final double existingPlannedDistanceKm;
    private final double existingEstimatedTimeMin;
    private final double delayMin;
    private final String deliveryStatus;

    public Order(String orderId, String originHub, String destinationZone, double distanceKm,
                 double weightKg, Priority priority, DeliveryWindow window,
                 VehicleType requiredVehicleType, double serviceTimeMin,
                 double existingPlannedDistanceKm, double existingEstimatedTimeMin,
                 double delayMin, String deliveryStatus) {
        this.orderId = orderId;
        this.originHub = originHub;
        this.destinationZone = destinationZone;
        this.distanceKm = distanceKm;
        this.weightKg = weightKg;
        this.priority = priority;
        this.window = window;
        this.requiredVehicleType = requiredVehicleType;
        this.serviceTimeMin = serviceTimeMin;
        this.existingPlannedDistanceKm = existingPlannedDistanceKm;
        this.existingEstimatedTimeMin = existingEstimatedTimeMin;
        this.delayMin = delayMin;
        this.deliveryStatus = deliveryStatus;
    }

    public String getOrderId() { return orderId; }
    public String getOriginHub() { return originHub; }
    public String getDestinationZone() { return destinationZone; }
    public double getDistanceKm() { return distanceKm; }
    public double getWeightKg() { return weightKg; }
    public Priority getPriority() { return priority; }
    public DeliveryWindow getWindow() { return window; }
    public VehicleType getRequiredVehicleType() { return requiredVehicleType; }
    public double getServiceTimeMin() { return serviceTimeMin; }
    public double getExistingPlannedDistanceKm() { return existingPlannedDistanceKm; }
    public double getExistingEstimatedTimeMin() { return existingEstimatedTimeMin; }
    public double getDelayMin() { return delayMin; }
    public String getDeliveryStatus() { return deliveryStatus; }

    @Override
    public String toString() {
        return orderId + "[" + originHub + "->" + destinationZone + ", " + weightKg + "kg, "
                + priority + ", " + window.getLabel() + "]";
    }
}
