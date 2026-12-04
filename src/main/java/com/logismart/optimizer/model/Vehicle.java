package com.logismart.optimizer.model;

public class Vehicle {
    private final String vehicleId;
    private final String hub;
    private final VehicleType type;
    private final double capacityKg;
    private final double costPerKm;
    private final String availability;
    private final double maxWorkingMinutes;

    public Vehicle(String vehicleId, String hub, VehicleType type, double capacityKg,
                   double costPerKm, String availability, double maxWorkingMinutes) {
        this.vehicleId = vehicleId;
        this.hub = hub;
        this.type = type;
        this.capacityKg = capacityKg;
        this.costPerKm = costPerKm;
        this.availability = availability;
        this.maxWorkingMinutes = maxWorkingMinutes;
    }

    public String getVehicleId() { return vehicleId; }
    public String getHub() { return hub; }
    public VehicleType getType() { return type; }
    public double getCapacityKg() { return capacityKg; }
    public double getCostPerKm() { return costPerKm; }
    public String getAvailability() { return availability; }
    public double getMaxWorkingMinutes() { return maxWorkingMinutes; }

    public boolean isAvailable() { return "Available".equalsIgnoreCase(availability); }
}
