package com.logismart.optimizer.io;

import com.logismart.optimizer.model.DeliveryWindow;
import com.logismart.optimizer.model.Order;
import com.logismart.optimizer.model.Trip;
import com.logismart.optimizer.model.UnallocatedOrder;
import com.logismart.optimizer.model.ValidationIssue;
import com.logismart.optimizer.service.KpiSet;
import com.logismart.optimizer.service.OptimizationResult;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/** Writes the optimized plan and KPI comparison to CSV files plus a text summary. */
public class ReportWriter {

    public String write(OptimizationResult r, Path dir) throws IOException {
        Files.createDirectories(dir);
        try (PrintWriter w = writer(dir.resolve("trip_plan.csv"))) {
            w.println("Trip_ID,Day,Vehicle_ID,Hub,Vehicle_Type,Route,Orders,Load_Kg,Capacity_Kg,Load_Util_Pct,Distance_Km,Cost_INR,Depart,Return");
            for (Trip t : r.getTrips()) {
                w.printf(Locale.ROOT, "%s,%d,%s,%s,%s,%s,%d,%.2f,%.0f,%.1f,%.2f,%.2f,%s,%s%n",
                        t.getTripId(), t.getDay(), t.getVehicle().getVehicleId(), t.getHub(), t.getVehicleType().getLabel(),
                        t.routeText(), t.getOrders().size(), t.getLoadKg(), t.getVehicle().getCapacityKg(),
                        t.getLoadKg() / t.getVehicle().getCapacityKg() * 100, t.getDistanceKm(), t.getCost(),
                        DeliveryWindow.clock(t.getDepartureMin()), DeliveryWindow.clock(t.getReturnMin()));
            }
        }
        try (PrintWriter w = writer(dir.resolve("order_assignment.csv"))) {
            w.println("Order_ID,Trip_ID,Day,Vehicle_ID,Zone,Priority,Window,Est_Arrival,Delay_Min,Status,Baseline_Status,Baseline_Delay_Min");
            for (Trip t : r.getTrips()) {
                for (Trip.StopResult s : t.getStopResults()) {
                    Order o = s.getOrder();
                    w.printf(Locale.ROOT, "%s,%s,%d,%s,%s,%s,%s,%s,%.1f,%s,%s,%.1f%n", o.getOrderId(), t.getTripId(), t.getDay(),
                            t.getVehicle().getVehicleId(), o.getDestinationZone(), o.getPriority().label(), o.getWindow().getLabel(),
                            DeliveryWindow.clock(s.getArrivalMin()), s.getDelayMin(), s.getStatus(), o.getDeliveryStatus(), o.getDelayMin());
                }
            }
        }
        try (PrintWriter w = writer(dir.resolve("unallocated_orders.csv"))) {
            w.println("Order_ID,Hub,Vehicle_Type,Reason");
            for (UnallocatedOrder u : r.getUnallocated())
                w.printf("%s,%s,%s,\"%s\"%n", u.getOrder().getOrderId(), u.getOrder().getOriginHub(),
                        u.getOrder().getRequiredVehicleType().getLabel(), u.getReason());
        }
        try (PrintWriter w = writer(dir.resolve("validation_issues.csv"))) {
            w.println("Severity,Sheet,Row,Record,Check,Message");
            for (ValidationIssue i : r.getValidation().getIssues())
                w.printf("%s,%s,%d,%s,%s,\"%s\"%n", i.getSeverity(), i.getSheet(), i.getRowNumber(), i.getRecordId(), i.getCheck(), i.getMessage());
        }
        String summary = summary(r);
        Files.writeString(dir.resolve("kpi_summary.txt"), summary, StandardCharsets.UTF_8);
        try (PrintWriter w = writer(dir.resolve("kpi_comparison.csv"))) {
            KpiSet b = r.getBaselineAllocated(), o = r.getOptimized();
            w.println("KPI,Baseline,Optimized,Change_Pct,Direction");
            w.printf(Locale.ROOT, "Total distance (km),%.2f,%.2f,%.2f,lower is better%n", b.totalDistanceKm, o.totalDistanceKm, KpiSet.reductionPct(b.totalDistanceKm, o.totalDistanceKm));
            w.printf(Locale.ROOT, "Estimated cost (INR),%.2f,%.2f,%.2f,lower is better%n", b.totalCostInr, o.totalCostInr, KpiSet.reductionPct(b.totalCostInr, o.totalCostInr));
            w.printf(Locale.ROOT, "Vehicle trips,%d,%d,%.2f,lower is better%n", b.trips, o.trips, KpiSet.reductionPct(b.trips, o.trips));
            w.printf(Locale.ROOT, "Distance per order (km),%.2f,%.2f,%.2f,lower is better%n", b.distancePerOrderKm, o.distancePerOrderKm, KpiSet.reductionPct(b.distancePerOrderKm, o.distancePerOrderKm));
            w.printf(Locale.ROOT, "Avg load utilisation (%%),%.2f,%.2f,%.2f,higher is better%n", b.avgLoadUtilisationPct, o.avgLoadUtilisationPct, o.avgLoadUtilisationPct - b.avgLoadUtilisationPct);
            w.printf(Locale.ROOT, "On-time rate (%%),%.2f,%.2f,%.2f,higher is better%n", b.onTimeRatePct(), o.onTimeRatePct(), o.onTimeRatePct() - b.onTimeRatePct());
            w.printf(Locale.ROOT, "Average delay (min),%.2f,%.2f,%.2f,lower is better%n", b.avgDelayMin, o.avgDelayMin, KpiSet.reductionPct(b.avgDelayMin, o.avgDelayMin));
        }
        return summary;
    }

    private static PrintWriter writer(Path p) throws IOException {
        return new PrintWriter(Files.newBufferedWriter(p, StandardCharsets.UTF_8));
    }

    public static String summary(OptimizationResult r) {
        KpiSet b = r.getBaselineAllocated(), o = r.getOptimized(), all = r.getBaselineAll();
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.ROOT, "Orders read: %d | valid: %d | validation errors: %d | warnings: %d%n",
                r.getValidation().getTotalOrders(), r.getValidation().getValidOrders().size(),
                r.getValidation().errorCount(), r.getValidation().warningCount()));
        sb.append(String.format(Locale.ROOT, "Vehicles read: %d | usable: %d%n", r.getValidation().getTotalVehicles(), r.getValidation().getUsableVehicles().size()));
        sb.append(String.format(Locale.ROOT, "Calibration: road factor %.4f | avg speed %.2f km/h | max zones/trip %d | horizon %d shifts%n",
                r.getConfig().getRoadFactor(), r.getConfig().getAvgSpeedKmph(), r.getConfig().getMaxZonesPerTrip(), r.getConfig().getPlanningDays()));
        sb.append(String.format(Locale.ROOT, "Allocated orders: %d (%.2f%%) | unallocated: %d | shifts used: %d | trips: %d | runtime %d ms%n",
                r.allocatedOrders(), r.allocationRatePct(), r.getUnallocated().size(), r.shiftsUsed(), o.trips, r.getRuntimeMs()));
        for (int d = 1; d <= r.shiftsUsed(); d++) sb.append(String.format("  shift %d: %d orders%n", d, r.ordersOnDay(d)));
        sb.append(String.format(Locale.ROOT, "Fleet time utilisation on shifts used: %.2f%%%n", r.fleetTimeUtilisationPct()));
        sb.append(String.format(Locale.ROOT, "Baseline (all valid orders): distance %.2f km | cost %.2f INR | on-time %.2f%% | avg delay %.2f min%n",
                all.totalDistanceKm, all.totalCostInr, all.onTimeRatePct(), all.avgDelayMin));
        sb.append(String.format(Locale.ROOT, "%-28s %14s %14s %10s%n", "KPI (allocated orders)", "Baseline", "Optimized", "Change*"));
        row(sb, "Total distance (km)", b.totalDistanceKm, o.totalDistanceKm, KpiSet.reductionPct(b.totalDistanceKm, o.totalDistanceKm), "%");
        row(sb, "Estimated cost (INR)", b.totalCostInr, o.totalCostInr, KpiSet.reductionPct(b.totalCostInr, o.totalCostInr), "%");
        row(sb, "Vehicle trips", b.trips, o.trips, KpiSet.reductionPct(b.trips, o.trips), "%");
        row(sb, "Distance per order (km)", b.distancePerOrderKm, o.distancePerOrderKm, KpiSet.reductionPct(b.distancePerOrderKm, o.distancePerOrderKm), "%");
        row(sb, "Avg load utilisation (%)", b.avgLoadUtilisationPct, o.avgLoadUtilisationPct, o.avgLoadUtilisationPct - b.avgLoadUtilisationPct,  " pts");
        row(sb, "On-time rate (%)", b.onTimeRatePct(), o.onTimeRatePct(), o.onTimeRatePct() - b.onTimeRatePct(),  " pts");
        row(sb, "Average delay (min)", b.avgDelayMin, o.avgDelayMin, KpiSet.reductionPct(b.avgDelayMin, o.avgDelayMin), "%");
        sb.append("* positive = improvement (% reduction for lower-is-better KPIs, percentage points for rates)\n");
        sb.append(String.format("Status counts  baseline: %d/%d/%d  optimized: %d/%d/%d (On Time/At Risk/Delayed)%n",
                b.onTime, b.atRisk, b.delayed, o.onTime, o.atRisk, o.delayed));
        return sb.toString();
    }

    private static void row(StringBuilder sb, String name, double b, double o, double ch, String unit) {
        sb.append(String.format(Locale.ROOT, "%-28s %14.2f %14.2f %9.2f%s%n", name, b, o, ch, unit));
    }
}
