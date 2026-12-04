package com.logismart.optimizer;

import com.logismart.optimizer.io.DataLoadException;
import com.logismart.optimizer.io.DataLoader;
import com.logismart.optimizer.model.DataSet;
import com.logismart.optimizer.model.Order;
import com.logismart.optimizer.model.Priority;
import com.logismart.optimizer.model.Trip;
import com.logismart.optimizer.model.ValidationIssue;
import com.logismart.optimizer.model.Vehicle;
import com.logismart.optimizer.model.VehicleType;
import com.logismart.optimizer.service.OptimizationEngine;
import com.logismart.optimizer.service.OptimizationResult;
import com.logismart.optimizer.service.OptimizerConfig;
import com.logismart.optimizer.service.ValidationReport;
import com.logismart.optimizer.service.Validator;
import org.junit.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/** Functional test cases TC-01 .. TC-10 (IDs match the workbook test table). */
public class FunctionalTest {

    private static OptimizerConfig cfg() {
        return new OptimizerConfig().setRoadFactor(1.0).setAvgSpeedKmph(30).setPlanningDays(5);
    }

    private static boolean hasIssue(ValidationReport r, String recordId, String check, ValidationIssue.Severity sev) {
        for (ValidationIssue i : r.getIssues())
            if (i.getRecordId().equals(recordId) && i.getCheck().equals(check) && i.getSeverity() == sev) return true;
        return false;
    }

    @Test // TC-01 valid allocation
    public void tc01_validOrdersAreConsolidatedOntoOneVan() {
        List<Order> orders = List.of(
                TestData.order("O1", "Zone A", 60, Priority.HIGH, "08:00-11:00", VehicleType.VAN),
                TestData.order("O2", "Zone A", 50, Priority.MEDIUM, "Flexible", VehicleType.VAN));
        OptimizationResult r = new OptimizationEngine().run(TestData.dataSet(orders, List.of(TestData.van("V1", "Available"))), cfg());
        assertEquals(1, r.getTrips().size());
        assertEquals(2, r.getTrips().get(0).getOrders().size());
        assertEquals("V1", r.getTrips().get(0).getVehicle().getVehicleId());
        assertEquals(100.0, r.allocationRatePct(), 1e-9);
    }

    @Test // TC-02 unavailable vehicle
    public void tc02_vehicleUnderMaintenanceIsNotUsed() {
        List<Order> orders = List.of(TestData.order("O1", "Zone B", 40, Priority.HIGH, "Flexible", VehicleType.VAN));
        DataSet ds = TestData.dataSet(orders, List.of(TestData.van("V1", "Maintenance")));
        ValidationReport v = new Validator().validate(ds);
        assertTrue(hasIssue(v, "V1", "Unavailable", ValidationIssue.Severity.WARNING));
        assertTrue(hasIssue(v, "O1", "No vehicle type", ValidationIssue.Severity.ERROR));
        OptimizationResult r = new OptimizationEngine().run(ds, cfg());
        assertEquals(0, r.getTrips().size());
        assertEquals(1, r.getUnallocated().size());
    }

    @Test // TC-03 overweight order
    public void tc03_overweightOrderIsRejectedWithReason() {
        List<Order> orders = List.of(TestData.order("O1", "Zone A", 25, Priority.LOW, "Flexible", VehicleType.BIKE));
        ValidationReport v = new Validator().validate(TestData.dataSet(orders, List.of(TestData.bike("B1"))));
        assertTrue(hasIssue(v, "O1", "Overweight", ValidationIssue.Severity.ERROR));
        assertEquals(0, v.getValidOrders().size());
    }

    @Test // TC-04 invalid input rows (non-numeric, negative, unknown zone, bad window, missing value, duplicates)
    public void tc04_invalidRowsAreReportedNotLoaded() throws Exception {
        DataSet ds = new DataLoader().load(Path.of("src/test/resources/invalid_dataset.xlsx"));
        ValidationReport v = new Validator().validate(ds);
        assertTrue(hasIssue(v, "ORD-90001", "Parse", ValidationIssue.Severity.ERROR));   // weight 'abc'
        assertTrue(hasIssue(v, "ORD-90002", "Weight", ValidationIssue.Severity.ERROR));  // -5 kg
        assertTrue(hasIssue(v, "ORD-90003", "Missing distance", ValidationIssue.Severity.ERROR)); // Zone Z
        assertTrue(hasIssue(v, "ORD-90004", "Overweight", ValidationIssue.Severity.ERROR));
        assertTrue(hasIssue(v, "ORD-90005", "Parse", ValidationIssue.Severity.ERROR));   // missing priority
        assertTrue(hasIssue(v, "ORD-90006", "Parse", ValidationIssue.Severity.ERROR));   // 25:00
        assertTrue(hasIssue(v, "ORD-90007", "Parse", ValidationIssue.Severity.ERROR));   // 'Urgent'
        assertTrue(hasIssue(v, "ORD-90008", "Overweight", ValidationIssue.Severity.ERROR));
        assertTrue(hasIssue(v, "ORD-00001", "Duplicate ID", ValidationIssue.Severity.ERROR));
        assertTrue(hasIssue(v, "VEH-901", "Capacity", ValidationIssue.Severity.ERROR));
        assertTrue(hasIssue(v, "VEH-001", "Duplicate ID", ValidationIssue.Severity.ERROR));
        assertEquals(39, v.getValidOrders().size()); // 40 originals minus the duplicated ORD-00001
    }

    @Test // TC-05 malformed file
    public void tc05_nonWorkbookAndMissingSheetAreRejected() {
        try {
            new DataLoader().load(Path.of("src/test/resources/not_a_workbook.xlsx"));
            fail("CSV text renamed to .xlsx must be rejected");
        } catch (DataLoadException e) {
            assertTrue(e.getMessage().contains("not a valid .xlsx") || e.getMessage().contains("not a readable"));
        }
        try {
            new DataLoader().load(Path.of("src/test/resources/missing_sheet.xlsx"));
            fail("Workbook without the distance matrix must be rejected");
        } catch (DataLoadException e) {
            assertTrue(e.getMessage().contains("Zone Distance Matrix"));
        }
    }

    @Test // TC-06 no feasible slot -> flagged, not dropped
    public void tc06_ordersBeyondHorizonAreFlaggedWithReason() {
        List<Order> orders = new ArrayList<>();
        // 6 heavy orders to Zone A; each van trip can carry only one (150 kg of 180 kg)
        for (int i = 1; i <= 6; i++) orders.add(TestData.order("O" + i, "Zone A", 150, Priority.MEDIUM, "14:00-17:00", VehicleType.VAN));
        OptimizerConfig c = cfg().setPlanningDays(1);
        OptimizationResult r = new OptimizationEngine().run(TestData.dataSet(orders, List.of(TestData.van("V1", "Available"))), c);
        int placed = r.allocatedOrders();
        assertTrue(placed >= 1 && placed < 6);
        assertEquals(6 - placed, r.getUnallocated().size());
        assertTrue(r.getUnallocated().get(0).getReason().contains("planning horizon"));
    }

    @Test // TC-07 window compatibility
    public void tc07_incompatibleWindowsAreNotMixedInOneTrip() {
        List<Order> orders = List.of(
                TestData.order("O1", "Zone A", 20, Priority.HIGH, "08:00-11:00", VehicleType.VAN),
                TestData.order("O2", "Zone A", 20, Priority.HIGH, "14:00-17:00", VehicleType.VAN));
        OptimizationResult r = new OptimizationEngine().run(TestData.dataSet(orders, List.of(TestData.van("V1", "Available"))), cfg());
        assertEquals(2, r.getTrips().size());
        for (Trip t : r.getTrips()) assertEquals(0, t.getStopResults().get(0).getDelayMin(), 1e-9);
    }

    @Test // TC-08 priority order
    public void tc08_highPriorityOrderIsPlannedFirst() {
        List<Order> orders = List.of(
                TestData.order("LOW1", "Zone C", 170, Priority.LOW, "Flexible", VehicleType.VAN),
                TestData.order("HIGH1", "Zone A", 170, Priority.HIGH, "Flexible", VehicleType.VAN));
        OptimizationResult r = new OptimizationEngine().run(TestData.dataSet(orders, List.of(TestData.van("V1", "Available"))), cfg());
        Trip first = r.getTrips().stream().min((a, b) -> Double.compare(a.getDay() * 10000 + a.getDepartureMin(), b.getDay() * 10000 + b.getDepartureMin())).get();
        assertEquals("HIGH1", first.getOrders().get(0).getOrderId());
    }

    @Test // TC-09 hard constraints hold on the full client dataset
    public void tc09_fullDatasetRespectsCapacityTimeAndAvailability() throws Exception {
        DataSet ds = new DataLoader().load(Path.of("data/delivery_dataset.xlsx"));
        OptimizationResult r = new OptimizationEngine().run(ds, new OptimizerConfig());
        java.util.Map<String, double[]> span = new java.util.HashMap<>();
        java.util.Map<String, List<double[]>> busy = new java.util.HashMap<>();
        for (Trip t : r.getTrips()) {
            Vehicle v = t.getVehicle();
            assertTrue("capacity " + t.getTripId(), t.getLoadKg() <= v.getCapacityKg() + 1e-9);
            assertTrue("available " + v.getVehicleId(), v.isAvailable());
            assertEquals(t.getHub(), v.getHub());
            for (Order o : t.getOrders()) assertEquals(o.getRequiredVehicleType(), v.getType());
            assertTrue(t.getDepartureMin() >= 8 * 60 - 1e-9);
            String key = v.getVehicleId() + "|" + t.getDay();
            double[] s = span.computeIfAbsent(key, k -> new double[]{Double.MAX_VALUE, 0});
            s[0] = Math.min(s[0], t.getDepartureMin());
            s[1] = Math.max(s[1], t.getReturnMin());
            for (double[] b : busy.computeIfAbsent(key, k -> new ArrayList<>()))
                assertTrue("overlap on " + key, t.getDepartureMin() >= b[1] - 1e-9 || t.getReturnMin() <= b[0] + 1e-9);
            busy.get(key).add(new double[]{t.getDepartureMin(), t.getReturnMin()});
        }
        for (double[] s : span.values()) assertTrue(s[1] - s[0] <= 480 + 1e-9);
    }

    @Test // TC-10 every order accounted for exactly once
    public void tc10_everyOrderIsEitherAllocatedOnceOrFlagged() throws Exception {
        DataSet ds = new DataLoader().load(Path.of("data/delivery_dataset.xlsx"));
        OptimizationResult r = new OptimizationEngine().run(ds, new OptimizerConfig());
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (Trip t : r.getTrips()) for (Order o : t.getOrders()) assertTrue("duplicate " + o.getOrderId(), seen.add(o.getOrderId()));
        r.getUnallocated().forEach(u -> assertTrue(seen.add(u.getOrder().getOrderId())));
        assertEquals(1800, seen.size());
        r.getUnallocated().forEach(u -> assertTrue(!u.getReason().isBlank()));
    }
}
