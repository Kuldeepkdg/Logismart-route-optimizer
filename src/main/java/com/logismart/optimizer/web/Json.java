package com.logismart.optimizer.web;

import com.logismart.optimizer.model.DataSet;
import com.logismart.optimizer.model.DeliveryWindow;
import com.logismart.optimizer.model.Trip;
import com.logismart.optimizer.model.UnallocatedOrder;
import com.logismart.optimizer.service.KpiSet;
import com.logismart.optimizer.service.OptimizationResult;
import com.logismart.optimizer.service.ValidationReport;

import java.util.Locale;

/** Small hand-written JSON responses for the REST endpoints (keeps the build dependency-free). */
final class Json {
    private Json() { }

    static String summary(DataSet d, ValidationReport v) {
        if (d == null) return "{\"error\":\"no dataset loaded\"}";
        return String.format(Locale.ROOT, "{\"source\":%s,\"orders\":%d,\"validOrders\":%d,\"vehicles\":%d,\"usableVehicles\":%d,\"errors\":%d,\"warnings\":%d}",
                str(d.getSourceName()), v.getTotalOrders(), v.getValidOrders().size(), v.getTotalVehicles(),
                v.getUsableVehicles().size(), v.errorCount(), v.warningCount());
    }

    static String kpis(OptimizationResult r) {
        if (r == null) return "{\"error\":\"run /optimize first\"}";
        return String.format(Locale.ROOT, "{\"allocatedOrders\":%d,\"allocationRatePct\":%.2f,\"shiftsUsed\":%d,\"baseline\":%s,\"optimized\":%s}",
                r.allocatedOrders(), r.allocationRatePct(), r.shiftsUsed(), kpi(r.getBaselineAllocated()), kpi(r.getOptimized()));
    }

    private static String kpi(KpiSet k) {
        return String.format(Locale.ROOT, "{\"orders\":%d,\"trips\":%d,\"distanceKm\":%.2f,\"costInr\":%.2f,\"avgLoadUtilisationPct\":%.2f,\"onTimeRatePct\":%.2f,\"avgDelayMin\":%.2f}",
                k.orders, k.trips, k.totalDistanceKm, k.totalCostInr, k.avgLoadUtilisationPct, k.onTimeRatePct(), k.avgDelayMin);
    }

    static String plan(OptimizationResult r) {
        if (r == null) return "{\"error\":\"run /optimize first\"}";
        StringBuilder sb = new StringBuilder("{\"trips\":[");
        boolean first = true;
        for (Trip t : r.getTrips()) {
            if (!first) sb.append(',');
            first = false;
            sb.append(String.format(Locale.ROOT, "{\"tripId\":%s,\"shift\":%d,\"vehicleId\":%s,\"route\":%s,\"orders\":%d,\"loadKg\":%.2f,\"distanceKm\":%.2f,\"costInr\":%.2f,\"depart\":%s,\"return\":%s}",
                    str(t.getTripId()), t.getDay(), str(t.getVehicle().getVehicleId()), str(t.routeText()), t.getOrders().size(),
                    t.getLoadKg(), t.getDistanceKm(), t.getCost(), str(DeliveryWindow.clock(t.getDepartureMin())), str(DeliveryWindow.clock(t.getReturnMin()))));
        }
        sb.append("],\"unallocated\":[");
        first = true;
        for (UnallocatedOrder u : r.getUnallocated()) {
            if (!first) sb.append(',');
            first = false;
            sb.append("{\"orderId\":").append(str(u.getOrder().getOrderId())).append(",\"reason\":").append(str(u.getReason())).append('}');
        }
        return sb.append("]}").toString();
    }

    private static String str(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }
}
