package com.logismart.optimizer;

import com.logismart.optimizer.model.DataSet;
import com.logismart.optimizer.model.DeliveryWindow;
import com.logismart.optimizer.model.Order;
import com.logismart.optimizer.model.Priority;
import com.logismart.optimizer.model.Vehicle;
import com.logismart.optimizer.model.VehicleType;
import com.logismart.optimizer.service.DistanceMatrix;

import java.util.ArrayList;
import java.util.List;

/** Small hand-made data for unit tests. Distances are copied from the client matrix. */
public final class TestData {
    private TestData() { }

    public static DistanceMatrix northMatrix() {
        DistanceMatrix m = new DistanceMatrix();
        String[] n = {"North Hub", "Zone A", "Zone B", "Zone C"};
        double[][] d = {
                {0, 18.75, 16.44, 14.71},
                {18.75, 0, 11.63, 26.00},
                {16.44, 11.63, 0, 16.44},
                {14.71, 26.00, 16.44, 0}};
        for (int i = 0; i < n.length; i++) for (int j = 0; j < n.length; j++) m.put(n[i], n[j], d[i][j]);
        return m;
    }

    public static Order order(String id, String zone, double kg, Priority p, String window, VehicleType type) {
        return new Order(id, "North Hub", zone, 20, kg, p, DeliveryWindow.parse(window), type, 10, 25, 60, 0, "On Time");
    }

    public static Vehicle van(String id, String availability) {
        return new Vehicle(id, "North Hub", VehicleType.VAN, 180, 11, availability, 480);
    }

    public static Vehicle bike(String id) {
        return new Vehicle(id, "North Hub", VehicleType.BIKE, 18, 5.5, "Available", 480);
    }

    public static DataSet dataSet(List<Order> orders, List<Vehicle> vehicles) {
        return new DataSet(new ArrayList<>(orders), new ArrayList<>(vehicles), northMatrix(), new ArrayList<>(), "unit-test");
    }
}
