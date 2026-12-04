package com.logismart.optimizer.service;

import com.logismart.optimizer.model.Order;
import com.logismart.optimizer.model.ValidationIssue;
import com.logismart.optimizer.model.Vehicle;

import java.util.List;

/** Output of the Validator: clean records to plan with, plus every issue found. */
public class ValidationReport {
    private final List<Order> validOrders;
    private final List<Vehicle> usableVehicles;
    private final List<ValidationIssue> issues;
    private final int totalOrders;
    private final int totalVehicles;

    public ValidationReport(List<Order> validOrders, List<Vehicle> usableVehicles,
                            List<ValidationIssue> issues, int totalOrders, int totalVehicles) {
        this.validOrders = validOrders;
        this.usableVehicles = usableVehicles;
        this.issues = issues;
        this.totalOrders = totalOrders;
        this.totalVehicles = totalVehicles;
    }

    public List<Order> getValidOrders() { return validOrders; }
    public List<Vehicle> getUsableVehicles() { return usableVehicles; }
    public List<ValidationIssue> getIssues() { return issues; }
    public int getTotalOrders() { return totalOrders; }
    public int getTotalVehicles() { return totalVehicles; }

    public long errorCount() {
        return issues.stream().filter(i -> i.getSeverity() == ValidationIssue.Severity.ERROR).count();
    }

    public long warningCount() {
        return issues.stream().filter(i -> i.getSeverity() == ValidationIssue.Severity.WARNING).count();
    }
}
