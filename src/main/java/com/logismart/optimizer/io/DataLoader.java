package com.logismart.optimizer.io;

import com.logismart.optimizer.model.DataSet;
import com.logismart.optimizer.model.DeliveryWindow;
import com.logismart.optimizer.model.Order;
import com.logismart.optimizer.model.Priority;
import com.logismart.optimizer.model.ValidationIssue;
import com.logismart.optimizer.model.Vehicle;
import com.logismart.optimizer.model.VehicleType;
import com.logismart.optimizer.service.DistanceMatrix;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads the three input sheets into model objects. A row that cannot be parsed
 * (missing value, non-numeric number, unknown category) is not loaded; it is
 * reported as an ERROR issue so the user sees exactly which row failed and why.
 */
public class DataLoader {
    public static final String ORDERS_SHEET = "Delivery Orders";
    public static final String VEHICLES_SHEET = "Vehicle Master";
    public static final String MATRIX_SHEET = "Zone Distance Matrix";

    static final String[] ORDER_COLUMNS = {
            "Order_ID", "Origin_Hub", "Destination_Zone", "Distance_Km", "Package_Weight_Kg", "Priority",
            "Delivery_Window", "Required_Vehicle_Type", "Service_Time_Min", "Existing_Planned_Distance_Km",
            "Existing_Estimated_Time_Min", "Delay_Min", "Delivery_Status"};
    static final String[] VEHICLE_COLUMNS = {
            "Vehicle_ID", "Hub", "Vehicle_Type", "Capacity_Kg", "Cost_per_Km_INR", "Availability",
            "Max_Working_Minutes"};

    public DataSet load(Path file) throws DataLoadException {
        if (file == null || !Files.exists(file)) {
            throw new DataLoadException("Input file not found: " + file);
        }
        try (InputStream in = Files.newInputStream(file)) {
            return load(in, file.getFileName().toString());
        } catch (IOException e) {
            throw new DataLoadException("Cannot open input file: " + e.getMessage(), e);
        }
    }

    public DataSet load(InputStream in, String sourceName) throws DataLoadException {
        Map<String, List<List<String>>> sheets = XlsxReader.read(in);
        for (String required : new String[]{ORDERS_SHEET, VEHICLES_SHEET, MATRIX_SHEET}) {
            if (!sheets.containsKey(required)) {
                throw new DataLoadException("Required sheet '" + required + "' is missing. Found: " + sheets.keySet());
            }
        }
        List<ValidationIssue> issues = new ArrayList<>();
        List<Order> orders = parseOrders(sheets.get(ORDERS_SHEET), issues);
        List<Vehicle> vehicles = parseVehicles(sheets.get(VEHICLES_SHEET), issues);
        DistanceMatrix matrix = parseMatrix(sheets.get(MATRIX_SHEET), issues);
        return new DataSet(orders, vehicles, matrix, issues, sourceName);
    }

    private Map<String, Integer> headerIndex(List<List<String>> rows, String sheet, String[] required)
            throws DataLoadException {
        if (rows.isEmpty()) throw new DataLoadException("Sheet '" + sheet + "' is empty");
        Map<String, Integer> idx = new HashMap<>();
        List<String> header = rows.get(0);
        for (int i = 0; i < header.size(); i++) idx.put(header.get(i).trim(), i);
        List<String> missing = new ArrayList<>();
        for (String col : required) if (!idx.containsKey(col)) missing.add(col);
        if (!missing.isEmpty()) {
            throw new DataLoadException("Sheet '" + sheet + "' is missing column(s): " + String.join(", ", missing));
        }
        return idx;
    }

    private List<Order> parseOrders(List<List<String>> rows, List<ValidationIssue> issues) throws DataLoadException {
        Map<String, Integer> c = headerIndex(rows, ORDERS_SHEET, ORDER_COLUMNS);
        List<Order> orders = new ArrayList<>();
        for (int r = 1; r < rows.size(); r++) {
            List<String> row = rows.get(r);
            if (isBlankRow(row)) continue;
            String id = cell(row, c, "Order_ID");
            int excelRow = r + 1;
            try {
                requireText(id, "Order_ID");
                orders.add(new Order(
                        id.trim(),
                        requireText(cell(row, c, "Origin_Hub"), "Origin_Hub"),
                        requireText(cell(row, c, "Destination_Zone"), "Destination_Zone"),
                        number(cell(row, c, "Distance_Km"), "Distance_Km"),
                        number(cell(row, c, "Package_Weight_Kg"), "Package_Weight_Kg"),
                        Priority.parse(cell(row, c, "Priority")),
                        DeliveryWindow.parse(cell(row, c, "Delivery_Window")),
                        VehicleType.parse(cell(row, c, "Required_Vehicle_Type")),
                        number(cell(row, c, "Service_Time_Min"), "Service_Time_Min"),
                        number(cell(row, c, "Existing_Planned_Distance_Km"), "Existing_Planned_Distance_Km"),
                        number(cell(row, c, "Existing_Estimated_Time_Min"), "Existing_Estimated_Time_Min"),
                        number(cell(row, c, "Delay_Min"), "Delay_Min"),
                        cell(row, c, "Delivery_Status").trim()));
            } catch (IllegalArgumentException ex) {
                issues.add(new ValidationIssue(ORDERS_SHEET, id.isBlank() ? "(no id)" : id, excelRow,
                        "Parse", ex.getMessage(), ValidationIssue.Severity.ERROR));
            }
        }
        return orders;
    }

    private List<Vehicle> parseVehicles(List<List<String>> rows, List<ValidationIssue> issues) throws DataLoadException {
        Map<String, Integer> c = headerIndex(rows, VEHICLES_SHEET, VEHICLE_COLUMNS);
        List<Vehicle> list = new ArrayList<>();
        for (int r = 1; r < rows.size(); r++) {
            List<String> row = rows.get(r);
            if (isBlankRow(row)) continue;
            String id = cell(row, c, "Vehicle_ID");
            try {
                requireText(id, "Vehicle_ID");
                list.add(new Vehicle(
                        id.trim(),
                        requireText(cell(row, c, "Hub"), "Hub"),
                        VehicleType.parse(cell(row, c, "Vehicle_Type")),
                        number(cell(row, c, "Capacity_Kg"), "Capacity_Kg"),
                        number(cell(row, c, "Cost_per_Km_INR"), "Cost_per_Km_INR"),
                        requireText(cell(row, c, "Availability"), "Availability"),
                        number(cell(row, c, "Max_Working_Minutes"), "Max_Working_Minutes")));
            } catch (IllegalArgumentException ex) {
                issues.add(new ValidationIssue(VEHICLES_SHEET, id.isBlank() ? "(no id)" : id, r + 1,
                        "Parse", ex.getMessage(), ValidationIssue.Severity.ERROR));
            }
        }
        return list;
    }

    private DistanceMatrix parseMatrix(List<List<String>> rows, List<ValidationIssue> issues) throws DataLoadException {
        if (rows.size() < 2) throw new DataLoadException("Sheet '" + MATRIX_SHEET + "' has no data");
        List<String> header = rows.get(0);
        DistanceMatrix m = new DistanceMatrix();
        for (int r = 1; r < rows.size(); r++) {
            List<String> row = rows.get(r);
            if (isBlankRow(row)) continue;
            String from = row.get(0).trim();
            for (int col = 1; col < header.size(); col++) {
                String to = header.get(col).trim();
                String raw = col < row.size() ? row.get(col) : "";
                try {
                    double km = number(raw, from + " -> " + to);
                    if (km < 0) throw new IllegalArgumentException("Negative distance " + km + " for " + from + " -> " + to);
                    m.put(from, to, km);
                } catch (IllegalArgumentException ex) {
                    issues.add(new ValidationIssue(MATRIX_SHEET, from + "->" + to, r + 1, "Distance",
                            ex.getMessage(), ValidationIssue.Severity.ERROR));
                }
            }
        }
        return m;
    }

    private static boolean isBlankRow(List<String> row) {
        for (String s : row) if (s != null && !s.isBlank()) return false;
        return true;
    }

    private static String cell(List<String> row, Map<String, Integer> idx, String col) {
        int i = idx.get(col);
        return i < row.size() && row.get(i) != null ? row.get(i) : "";
    }

    private static String requireText(String v, String field) {
        if (v == null || v.isBlank()) throw new IllegalArgumentException(field + " is missing");
        return v.trim();
    }

    static double number(String v, String field) {
        if (v == null || v.isBlank()) throw new IllegalArgumentException(field + " is missing");
        try {
            double d = Double.parseDouble(v.trim());
            if (Double.isNaN(d) || Double.isInfinite(d)) throw new NumberFormatException();
            return d;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(field + " is not a valid number: '" + v + "'");
        }
    }
}
