package com.logismart.optimizer.service;

import com.logismart.optimizer.model.DataSet;
import com.logismart.optimizer.model.Order;
import com.logismart.optimizer.model.ValidationIssue;
import com.logismart.optimizer.model.ValidationIssue.Severity;
import com.logismart.optimizer.model.Vehicle;
import com.logismart.optimizer.model.VehicleType;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Business-rule checks that run after parsing and before optimization.
 * ERROR records are excluded from planning; WARNING records are kept but shown.
 */
public class Validator {
    private static final String O = "Delivery Orders";
    private static final String V = "Vehicle Master";
    /** Distance_Km more than this far from the matrix hub->zone value is flagged. */
    static final double DISTANCE_TOLERANCE = 0.50;

    public ValidationReport validate(DataSet data) {
        List<ValidationIssue> issues = new ArrayList<>(data.getParseIssues());
        DistanceMatrix matrix = data.getMatrix();

        // ---- vehicles ----
        List<Vehicle> usable = new ArrayList<>();
        Set<String> vehicleIds = new HashSet<>();
        int row = 1;
        for (Vehicle v : data.getVehicles()) {
            row++;
            boolean ok = true;
            if (!vehicleIds.add(v.getVehicleId())) {
                issues.add(new ValidationIssue(V, v.getVehicleId(), row, "Duplicate ID", "Vehicle_ID appears more than once", Severity.ERROR));
                ok = false;
            }
            if (v.getCapacityKg() <= 0) {
                issues.add(new ValidationIssue(V, v.getVehicleId(), row, "Capacity", "Capacity_Kg must be > 0 (found " + v.getCapacityKg() + ")", Severity.ERROR));
                ok = false;
            }
            if (v.getCostPerKm() <= 0) {
                issues.add(new ValidationIssue(V, v.getVehicleId(), row, "Cost", "Cost_per_Km_INR must be > 0", Severity.ERROR));
                ok = false;
            }
            if (v.getMaxWorkingMinutes() <= 0) {
                issues.add(new ValidationIssue(V, v.getVehicleId(), row, "Working time", "Max_Working_Minutes must be > 0", Severity.ERROR));
                ok = false;
            }
            if (!matrix.hasNode(v.getHub())) {
                issues.add(new ValidationIssue(V, v.getVehicleId(), row, "Unknown hub", "Hub '" + v.getHub() + "' is not in the distance matrix", Severity.ERROR));
                ok = false;
            }
            String a = v.getAvailability();
            if (!a.equalsIgnoreCase("Available") && !a.equalsIgnoreCase("Maintenance")) {
                issues.add(new ValidationIssue(V, v.getVehicleId(), row, "Availability", "Unknown availability '" + a + "'", Severity.ERROR));
                ok = false;
            } else if (!v.isAvailable()) {
                issues.add(new ValidationIssue(V, v.getVehicleId(), row, "Unavailable", "Vehicle is under " + a + " - excluded from planning", Severity.WARNING));
                ok = false;
            }
            if (ok) usable.add(v);
        }

        // largest capacity per type and available types per hub (from usable fleet)
        Map<VehicleType, Double> maxCap = new EnumMap<>(VehicleType.class);
        Map<String, Set<VehicleType>> typesAtHub = new HashMap<>();
        for (Vehicle v : usable) {
            maxCap.merge(v.getType(), v.getCapacityKg(), Math::max);
            typesAtHub.computeIfAbsent(v.getHub(), k -> new HashSet<>()).add(v.getType());
        }

        // ---- orders ----
        List<Order> valid = new ArrayList<>();
        Set<String> orderIds = new HashSet<>();
        Set<String> duplicates = new HashSet<>();
        for (Order o : data.getOrders()) if (!orderIds.add(o.getOrderId())) duplicates.add(o.getOrderId());

        row = 1;
        for (Order o : data.getOrders()) {
            row++;
            String id = o.getOrderId();
            boolean ok = true;
            if (duplicates.contains(id)) {
                issues.add(new ValidationIssue(O, id, row, "Duplicate ID", "Order_ID appears more than once", Severity.ERROR));
                ok = false;
            }
            if (o.getWeightKg() <= 0) {
                issues.add(new ValidationIssue(O, id, row, "Weight", "Package_Weight_Kg must be > 0", Severity.ERROR));
                ok = false;
            }
            if (o.getDistanceKm() <= 0) {
                issues.add(new ValidationIssue(O, id, row, "Distance", "Distance_Km must be > 0", Severity.ERROR));
                ok = false;
            }
            if (o.getServiceTimeMin() < 0) {
                issues.add(new ValidationIssue(O, id, row, "Service time", "Service_Time_Min cannot be negative", Severity.ERROR));
                ok = false;
            }
            if (!matrix.hasNode(o.getOriginHub())) {
                issues.add(new ValidationIssue(O, id, row, "Unknown hub", "Origin_Hub '" + o.getOriginHub() + "' not in distance matrix", Severity.ERROR));
                ok = false;
            } else if (!matrix.hasEdge(o.getOriginHub(), o.getDestinationZone())) {
                issues.add(new ValidationIssue(O, id, row, "Missing distance", "No matrix distance for " + o.getOriginHub() + " -> " + o.getDestinationZone(), Severity.ERROR));
                ok = false;
            } else if (o.getDistanceKm() > 0) {
                double mx = matrix.distance(o.getOriginHub(), o.getDestinationZone());
                if (mx > 0 && Math.abs(o.getDistanceKm() - mx) / mx > DISTANCE_TOLERANCE) {
                    issues.add(new ValidationIssue(O, id, row, "Distance mismatch",
                            String.format("Distance_Km %.2f differs from matrix %.2f by more than 50%%", o.getDistanceKm(), mx), Severity.WARNING));
                }
            }
            Double cap = maxCap.get(o.getRequiredVehicleType());
            if (cap == null) {
                issues.add(new ValidationIssue(O, id, row, "No vehicle type", "No usable " + o.getRequiredVehicleType().getLabel() + " in the fleet", Severity.ERROR));
                ok = false;
            } else if (o.getWeightKg() > cap) {
                issues.add(new ValidationIssue(O, id, row, "Overweight",
                        String.format("%.2f kg exceeds %s capacity %.0f kg", o.getWeightKg(), o.getRequiredVehicleType().getLabel(), cap), Severity.ERROR));
                ok = false;
            }
            Set<VehicleType> hubTypes = typesAtHub.getOrDefault(o.getOriginHub(), Set.of());
            if (cap != null && !hubTypes.contains(o.getRequiredVehicleType())) {
                issues.add(new ValidationIssue(O, id, row, "No vehicle at hub",
                        "No available " + o.getRequiredVehicleType().getLabel() + " at " + o.getOriginHub(), Severity.ERROR));
                ok = false;
            }
            if (ok) valid.add(o);
        }
        return new ValidationReport(valid, usable, issues, data.getOrders().size() + countParseErrors(data, O),
                data.getVehicles().size() + countParseErrors(data, V));
    }

    private int countParseErrors(DataSet d, String sheet) {
        int n = 0;
        for (ValidationIssue i : d.getParseIssues()) if (i.getSheet().equals(sheet) && i.getCheck().equals("Parse")) n++;
        return n;
    }
}
