package com.logismart.optimizer.model;

import com.logismart.optimizer.service.DistanceMatrix;

import java.util.ArrayList;
import java.util.List;

/** Everything read from the input workbook, plus issues found while parsing. */
public class DataSet {
    private final List<Order> orders;
    private final List<Vehicle> vehicles;
    private final DistanceMatrix matrix;
    private final List<ValidationIssue> parseIssues;
    private final String sourceName;

    public DataSet(List<Order> orders, List<Vehicle> vehicles, DistanceMatrix matrix,
                   List<ValidationIssue> parseIssues, String sourceName) {
        this.orders = orders;
        this.vehicles = vehicles;
        this.matrix = matrix;
        this.parseIssues = parseIssues == null ? new ArrayList<>() : parseIssues;
        this.sourceName = sourceName;
    }

    public List<Order> getOrders() { return orders; }
    public List<Vehicle> getVehicles() { return vehicles; }
    public DistanceMatrix getMatrix() { return matrix; }
    public List<ValidationIssue> getParseIssues() { return parseIssues; }
    public String getSourceName() { return sourceName; }
}
