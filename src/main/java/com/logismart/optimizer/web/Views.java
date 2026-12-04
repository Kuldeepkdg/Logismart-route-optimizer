package com.logismart.optimizer.web;

import com.logismart.optimizer.model.DataSet;
import com.logismart.optimizer.model.DeliveryWindow;
import com.logismart.optimizer.model.Order;
import com.logismart.optimizer.model.Trip;
import com.logismart.optimizer.model.UnallocatedOrder;
import com.logismart.optimizer.model.ValidationIssue;
import com.logismart.optimizer.model.Vehicle;
import com.logismart.optimizer.model.VehicleType;
import com.logismart.optimizer.service.KpiCalculator;
import com.logismart.optimizer.service.KpiSet;
import com.logismart.optimizer.service.OptimizationResult;
import com.logismart.optimizer.service.ValidationReport;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/** Server-side HTML rendering (no JavaScript framework needed for the prototype). */
final class Views {
    private Views() { }

    private static final String CSS = "body{font-family:Segoe UI,Arial,sans-serif;margin:0;background:#f4f6f8;color:#1f2933}"
            + "header{background:#1e3a5f;color:#fff;padding:14px 28px}header h1{margin:0;font-size:20px}"
            + "nav{background:#2b4f7e;padding:0 28px}nav a{color:#dbe7f5;display:inline-block;padding:10px 14px;text-decoration:none;font-size:14px}"
            + "nav a.on{background:#f4f6f8;color:#1e3a5f;font-weight:600}main{padding:20px 28px}"
            + "h2{font-size:17px;margin:22px 0 10px;color:#1e3a5f}.cards{display:flex;gap:12px;flex-wrap:wrap}"
            + ".card{background:#fff;border:1px solid #d9e0e7;border-radius:6px;padding:12px 16px;min-width:150px}"
            + ".card b{display:block;font-size:22px;color:#1e3a5f}.card span{font-size:12px;color:#52606d}"
            + "table{border-collapse:collapse;background:#fff;font-size:13px;margin-bottom:8px}th,td{border:1px solid #d9e0e7;padding:5px 9px;text-align:left}"
            + "th{background:#e8eef5}td.n{text-align:right}.msg{background:#e6f4ea;border:1px solid #9bd3ae;padding:8px 12px;border-radius:4px;margin-bottom:10px}"
            + ".err{background:#fdecea;border:1px solid #f5b7b1;padding:8px 12px;border-radius:4px;margin-bottom:10px}"
            + ".ERROR{color:#b42318;font-weight:600}.WARNING{color:#b54708;font-weight:600}"
            + "form.box{background:#fff;border:1px solid #d9e0e7;border-radius:6px;padding:14px 16px;display:inline-block;margin-right:12px;vertical-align:top}"
            + "label{display:block;font-size:13px;margin:6px 0 2px}input[type=number],select{padding:4px;width:150px}"
            + "button{background:#1e3a5f;color:#fff;border:0;padding:8px 16px;border-radius:4px;margin-top:10px;cursor:pointer}"
            + ".bar{height:14px;display:inline-block;vertical-align:middle}.b0{background:#9aa5b1}.b1{background:#2f7d4f}"
            + ".good{color:#2f7d4f;font-weight:600}.bad{color:#b42318;font-weight:600}.note{font-size:12px;color:#52606d;max-width:900px}";

    static String page(String title, String body) { return page(title, body, ""); }

    static String page(String title, String body, String active) {
        StringBuilder nav = new StringBuilder();
        String[][] links = {{"/", "1. Data Summary"}, {"/optimize", "2. Optimization Controls"}, {"/plan", "3. Optimized Plan"}, {"/kpis", "4. KPI Comparison"}};
        for (String[] l : links) nav.append("<a href='").append(l[0]).append("'").append(l[0].equals(active) ? " class='on'" : "").append(">").append(l[1]).append("</a>");
        return "<!DOCTYPE html><html><head><meta charset='utf-8'><title>" + esc(title) + " - LogiSmart Route Optimizer</title><style>" + CSS + "</style></head><body>"
                + "<header><h1>LogiSmart India &middot; Delivery Route &amp; Resource Optimizer</h1></header><nav>" + nav + "</nav><main>" + body + "</main></body></html>";
    }

    static String summary(DataSet data, ValidationReport v, String message) {
        StringBuilder b = new StringBuilder();
        banner(b, message);
        b.append("<form class='box' method='post' action='/upload' enctype='multipart/form-data'><b>Load dataset (.xlsx)</b>"
                + "<label>Workbook with sheets Delivery Orders, Vehicle Master, Zone Distance Matrix</label><input type='file' name='file' accept='.xlsx'>"
                + "<br><button type='submit'>Upload &amp; validate</button></form>"
                + "<form class='box' method='get' action='/reset'><b>Default data</b><label>Reload the supplied client dataset</label><button type='submit'>Reload default</button></form>");
        if (data == null) return page("Data Summary", b.toString(), "/");
        b.append("<h2>Dataset: ").append(esc(data.getSourceName())).append("</h2><div class='cards'>")
                .append(card(String.valueOf(v.getTotalOrders()), "Orders read"))
                .append(card(String.valueOf(v.getValidOrders().size()), "Valid orders"))
                .append(card(v.getUsableVehicles().size() + " / " + v.getTotalVehicles(), "Usable / total vehicles"))
                .append(card(String.valueOf(v.errorCount()), "Validation errors"))
                .append(card(String.valueOf(v.warningCount()), "Warnings"))
                .append(card(String.valueOf(data.getMatrix().size()), "Locations in matrix"))
                .append("</div>");

        // orders by hub and vehicle type
        Map<String, int[]> byHub = new TreeMap<>();
        for (Order o : v.getValidOrders()) byHub.computeIfAbsent(o.getOriginHub(), k -> new int[3])[o.getRequiredVehicleType().ordinal()]++;
        Map<String, int[]> fleet = new TreeMap<>();
        for (Vehicle x : v.getUsableVehicles()) fleet.computeIfAbsent(x.getHub(), k -> new int[3])[x.getType().ordinal()]++;
        b.append("<h2>Valid orders and usable vehicles by hub</h2><table><tr><th>Hub</th>");
        for (VehicleType t : VehicleType.values()) b.append("<th>").append(t.getLabel()).append(" orders</th>");
        for (VehicleType t : VehicleType.values()) b.append("<th>").append(t.getLabel()).append(" vehicles</th>");
        b.append("</tr>");
        TreeSet<String> hubs = new TreeSet<>(byHub.keySet());
        hubs.addAll(fleet.keySet());
        for (String h : hubs) {
            b.append("<tr><td>").append(esc(h)).append("</td>");
            int[] a = byHub.getOrDefault(h, new int[3]), f = fleet.getOrDefault(h, new int[3]);
            for (int i : a) b.append("<td class='n'>").append(i).append("</td>");
            for (int i : f) b.append("<td class='n'>").append(i).append("</td>");
            b.append("</tr>");
        }
        b.append("</table>");

        KpiSet base = new KpiCalculator().baseline(v.getValidOrders(), v.getUsableVehicles());
        b.append("<h2>Baseline (current plan) on valid orders</h2><div class='cards'>")
                .append(card(fmt(base.totalDistanceKm) + " km", "Total planned distance"))
                .append(card("&#8377; " + fmt(base.totalCostInr), "Estimated cost"))
                .append(card(pct(base.onTimeRatePct()), "On-time rate (" + base.onTime + "/" + base.orders + ")"))
                .append(card(String.format(Locale.ROOT, "%.2f min", base.avgDelayMin), "Average delay"))
                .append("</div>");

        b.append("<h2>Validation results</h2>");
        List<ValidationIssue> issues = v.getIssues();
        if (issues.isEmpty()) b.append("<div class='msg'>All records passed validation.</div>");
        else {
            b.append("<table><tr><th>Severity</th><th>Sheet</th><th>Row</th><th>Record</th><th>Check</th><th>Message</th></tr>");
            int shown = 0;
            for (ValidationIssue i : issues) {
                if (shown++ == 100) break;
                b.append("<tr><td class='").append(i.getSeverity()).append("'>").append(i.getSeverity()).append("</td><td>")
                        .append(esc(i.getSheet())).append("</td><td class='n'>").append(i.getRowNumber()).append("</td><td>")
                        .append(esc(i.getRecordId())).append("</td><td>").append(esc(i.getCheck())).append("</td><td>")
                        .append(esc(i.getMessage())).append("</td></tr>");
            }
            b.append("</table>");
            if (issues.size() > 100) b.append("<p class='note'>Showing first 100 of ").append(issues.size()).append(" issues.</p>");
        }
        return page("Data Summary", b.toString(), "/");
    }

    static String controls(DataSet data, ValidationReport v, OptimizationResult r, String message) {
        StringBuilder b = new StringBuilder();
        banner(b, message);
        if (data == null) return page("Optimization Controls", b.append("<div class='err'>Load a dataset first.</div>").toString(), "/optimize");
        b.append("<h2>Run optimization</h2><form class='box' method='post' action='/optimize'>")
                .append("<label>Planning horizon (shifts, 1-60)</label><input type='number' name='days' min='1' max='60' value='10'>")
                .append("<label>Max zones per trip (1-8)</label><input type='number' name='zones' min='1' max='8' value='3'>")
                .append("<label>Road factor (0 = calibrate from data)</label><input type='number' step='0.0001' name='roadFactor' value='0'>")
                .append("<label>Average speed km/h (0 = calibrate from data)</label><input type='number' step='0.01' name='speed' value='0'>")
                .append("<br><button type='submit'>Optimize ").append(v.getValidOrders().size()).append(" valid orders</button></form>")
                .append("<div class='box' style='display:inline-block;max-width:520px'><p class='note'><b>Method.</b> Orders are grouped by hub and required vehicle type, "
                        + "taken from a priority queue (High &gt; Medium &gt; Low, then earliest window), and consolidated into trips "
                        + "(same zone first, then nearest zone) within vehicle capacity, window compatibility and the working-time limit. "
                        + "Each trip's stop order is set by nearest-neighbour + 2-opt on the zone distance matrix. Trips are then scheduled on "
                        + "available vehicles shift by shift without overlaps.</p></div>");
        if (r != null) b.append("<p class='note'>Last run: ").append(r.getTrips().size()).append(" trips, ")
                .append(pct(r.allocationRatePct())).append(" allocated, ").append(r.getRuntimeMs()).append(" ms.</p>");
        return page("Optimization Controls", b.toString(), "/optimize");
    }

    static String plan(OptimizationResult r, Map<String, String> q) {
        if (r == null) return page("Optimized Plan", "<div class='err'>No plan yet - run the optimization first.</div>", "/plan");
        String hub = q.getOrDefault("hub", "");
        String day = q.getOrDefault("day", "");
        StringBuilder b = new StringBuilder();
        TreeSet<String> hubs = new TreeSet<>();
        for (Trip t : r.getTrips()) hubs.add(t.getHub());
        b.append("<form method='get' action='/plan'>Hub <select name='hub'><option value=''>All</option>");
        for (String h : hubs) b.append("<option").append(h.equals(hub) ? " selected" : "").append(">").append(esc(h)).append("</option>");
        b.append("</select> Shift <select name='day'><option value=''>All</option>");
        for (int d = 1; d <= r.shiftsUsed(); d++) b.append("<option").append(String.valueOf(d).equals(day) ? " selected" : "").append(">").append(d).append("</option>");
        b.append("</select> <button type='submit'>Filter</button></form>");
        b.append("<h2>Trips</h2><table><tr><th>Trip</th><th>Shift</th><th>Vehicle</th><th>Type</th><th>Route</th><th>Orders</th><th>Load kg</th><th>Load %</th><th>Km</th><th>Cost &#8377;</th><th>Depart</th><th>Return</th><th>Status of orders</th></tr>");
        int shown = 0, matched = 0;
        for (Trip t : r.getTrips()) {
            if (!hub.isEmpty() && !t.getHub().equals(hub)) continue;
            if (!day.isEmpty() && !String.valueOf(t.getDay()).equals(day)) continue;
            matched++;
            if (shown++ >= 150) continue;
            int ok = 0, risk = 0, late = 0;
            for (Trip.StopResult s : t.getStopResults()) { if (s.getStatus().equals("On Time")) ok++; else if (s.getStatus().equals("At Risk")) risk++; else late++; }
            b.append("<tr><td>").append(t.getTripId()).append("</td><td class='n'>").append(t.getDay()).append("</td><td>")
                    .append(t.getVehicle().getVehicleId()).append("</td><td>").append(t.getVehicleType().getLabel()).append("</td><td>")
                    .append(esc(t.routeText())).append("</td><td class='n'>").append(t.getOrders().size()).append("</td><td class='n'>")
                    .append(String.format(Locale.ROOT, "%.1f", t.getLoadKg())).append("</td><td class='n'>")
                    .append(String.format(Locale.ROOT, "%.0f%%", t.getLoadKg() / t.getVehicle().getCapacityKg() * 100)).append("</td><td class='n'>")
                    .append(String.format(Locale.ROOT, "%.1f", t.getDistanceKm())).append("</td><td class='n'>")
                    .append(fmt(t.getCost())).append("</td><td>").append(DeliveryWindow.clock(t.getDepartureMin())).append("</td><td>")
                    .append(DeliveryWindow.clock(t.getReturnMin())).append("</td><td>").append(ok).append(" on time")
                    .append(risk > 0 ? ", " + risk + " at risk" : "").append(late > 0 ? ", " + late + " delayed" : "").append("</td></tr>");
        }
        b.append("</table><p class='note'>").append(matched).append(" trips match the filter").append(matched > 150 ? " (first 150 shown; full plan in /api/plan or output/trip_plan.csv)" : "").append(".</p>");
        b.append("<h2>Orders not allocated (").append(r.getUnallocated().size()).append(")</h2>");
        if (r.getUnallocated().isEmpty()) b.append("<div class='msg'>Every valid order was allocated.</div>");
        else {
            b.append("<table><tr><th>Order</th><th>Hub</th><th>Zone</th><th>Type</th><th>Priority</th><th>Window</th><th>Reason</th></tr>");
            for (UnallocatedOrder u : r.getUnallocated()) {
                Order o = u.getOrder();
                b.append("<tr><td>").append(o.getOrderId()).append("</td><td>").append(esc(o.getOriginHub())).append("</td><td>")
                        .append(esc(o.getDestinationZone())).append("</td><td>").append(o.getRequiredVehicleType().getLabel()).append("</td><td>")
                        .append(o.getPriority().label()).append("</td><td>").append(o.getWindow().getLabel()).append("</td><td>")
                        .append(esc(u.getReason())).append("</td></tr>");
            }
            b.append("</table>");
        }
        return page("Optimized Plan", b.toString(), "/plan");
    }

    static String kpis(OptimizationResult r) {
        if (r == null) return page("KPI Comparison", "<div class='err'>No results yet - run the optimization first.</div>", "/kpis");
        KpiSet b = r.getBaselineAllocated(), o = r.getOptimized();
        StringBuilder s = new StringBuilder();
        s.append("<div class='cards'>")
                .append(card(r.allocatedOrders() + " / " + r.getValidation().getTotalOrders(), "Orders allocated (" + pct(r.allocationRatePct()) + ")"))
                .append(card(String.valueOf(o.trips), "Vehicle trips"))
                .append(card(String.valueOf(r.shiftsUsed()), "Shifts used"))
                .append(card(pct(KpiSet.reductionPct(b.totalDistanceKm, o.totalDistanceKm)), "Distance reduction"))
                .append(card(pct(KpiSet.reductionPct(b.totalCostInr, o.totalCostInr)), "Cost reduction"))
                .append("</div>");
        s.append("<h2>Baseline vs optimized (same ").append(o.orders).append(" allocated orders)</h2>")
                .append("<table><tr><th>KPI</th><th>Baseline</th><th>Optimized</th><th>Change</th><th>Direction</th><th style='width:260px'>Visual (grey = baseline, green = optimized)</th></tr>");
        row(s, "Total distance (km)", b.totalDistanceKm, o.totalDistanceKm, KpiSet.reductionPct(b.totalDistanceKm, o.totalDistanceKm), "% lower", true);
        row(s, "Estimated cost (INR)", b.totalCostInr, o.totalCostInr, KpiSet.reductionPct(b.totalCostInr, o.totalCostInr), "% lower", true);
        row(s, "Vehicle trips", b.trips, o.trips, KpiSet.reductionPct(b.trips, o.trips), "% lower", true);
        row(s, "Distance per order (km)", b.distancePerOrderKm, o.distancePerOrderKm, KpiSet.reductionPct(b.distancePerOrderKm, o.distancePerOrderKm), "% lower", true);
        row(s, "Avg load utilisation (%)", b.avgLoadUtilisationPct, o.avgLoadUtilisationPct, o.avgLoadUtilisationPct - b.avgLoadUtilisationPct, " pts higher", false);
        row(s, "On-time rate (%)", b.onTimeRatePct(), o.onTimeRatePct(), o.onTimeRatePct() - b.onTimeRatePct(), " pts higher", false);
        row(s, "Average delay vs window (min)", b.avgDelayMin, o.avgDelayMin, KpiSet.reductionPct(b.avgDelayMin, o.avgDelayMin), "% lower", true);
        s.append("</table>");
        s.append("<p class='note'>Baseline values come from the supplied dataset (Existing_Planned_Distance_Km, Delivery_Status, Delay_Min); one order = one run. "
                + "Optimized delay/status is estimated by the prototype's time model (calibrated speed ")
                .append(String.format(Locale.ROOT, "%.2f km/h", r.getConfig().getAvgSpeedKmph()))
                .append(", road factor ").append(String.format(Locale.ROOT, "%.4f", r.getConfig().getRoadFactor()))
                .append(") against each order's window on its scheduled shift, using the same status bands as the dataset (On Time &le; 12 min, At Risk &le; 28 min). "
                        + "Orders deferred to later shifts are not counted as late.</p>");
        s.append("<h2>Orders delivered per shift</h2><table><tr><th>Shift</th><th>Orders</th><th></th></tr>");
        long max = 1;
        for (int d = 1; d <= r.shiftsUsed(); d++) max = Math.max(max, r.ordersOnDay(d));
        for (int d = 1; d <= r.shiftsUsed(); d++) {
            long n = r.ordersOnDay(d);
            s.append("<tr><td class='n'>").append(d).append("</td><td class='n'>").append(n).append("</td><td style='width:260px'><span class='bar b1' style='width:")
                    .append(n * 250 / max).append("px'></span></td></tr>");
        }
        s.append("</table><p class='note'>Fleet time utilisation on shifts used: ").append(pct(r.fleetTimeUtilisationPct())).append(".</p>");
        return page("KPI Comparison", s.toString(), "/kpis");
    }

    private static void row(StringBuilder s, String name, double base, double opt, double change, String unit, boolean lowerBetter) {
        double max = Math.max(Math.abs(base), Math.abs(opt));
        int wb = max == 0 ? 0 : (int) Math.round(Math.abs(base) / max * 240);
        int wo = max == 0 ? 0 : (int) Math.round(Math.abs(opt) / max * 240);
        boolean improved = change > 0;
        s.append("<tr><td>").append(name).append("</td><td class='n'>").append(fmt2(base)).append("</td><td class='n'>").append(fmt2(opt))
                .append("</td><td class='n ").append(improved ? "good" : "bad").append("'>").append(String.format(Locale.ROOT, "%.2f", change)).append(unit)
                .append("</td><td>").append(lowerBetter ? "lower is better" : "higher is better").append("</td><td>")
                .append("<span class='bar b0' style='width:").append(wb).append("px'></span><br><span class='bar b1' style='width:").append(wo).append("px'></span></td></tr>");
    }

    private static void banner(StringBuilder b, String m) {
        if (m == null) return;
        boolean bad = m.startsWith("Upload rejected") || m.startsWith("Invalid") || m.startsWith("Default dataset not") || m.startsWith("Load a");
        b.append("<div class='").append(bad ? "err" : "msg").append("'>").append(esc(m)).append("</div>");
    }

    private static String card(String value, String label) { return "<div class='card'><b>" + value + "</b><span>" + label + "</span></div>"; }
    private static String fmt(double d) { return String.format(Locale.ROOT, "%,.0f", d); }
    private static String fmt2(double d) { return String.format(Locale.ROOT, "%,.2f", d); }
    private static String pct(double d) { return String.format(Locale.ROOT, "%.2f%%", d); }

    static String esc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;");
    }
}
