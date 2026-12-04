package com.logismart.optimizer.model;

public enum VehicleType {
    BIKE("Bike"), VAN("Van"), MINI_TRUCK("Mini Truck");

    private final String label;

    VehicleType(String label) { this.label = label; }

    public String getLabel() { return label; }

    public static VehicleType parse(String value) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Vehicle type is missing");
        String v = value.trim();
        for (VehicleType t : values()) {
            if (t.label.equalsIgnoreCase(v)) return t;
        }
        throw new IllegalArgumentException("Unknown vehicle type '" + value + "'");
    }
}
