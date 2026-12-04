package com.logismart.optimizer.service;

/** One set of KPIs (baseline or optimized), calculated with the same definitions. */
public class KpiSet {
    public int orders;
    public int trips;
    public double totalDistanceKm;
    public double totalCostInr;
    public double distancePerOrderKm;
    public double avgLoadUtilisationPct;   // mean of (load / capacity) per trip
    public int onTime;
    public int atRisk;
    public int delayed;
    public double avgDelayMin;

    public double onTimeRatePct() { return orders == 0 ? 0 : onTime * 100.0 / orders; }

    /** (baseline - optimized) / baseline * 100 for "lower is better" metrics. */
    public static double reductionPct(double baseline, double optimized) {
        return baseline == 0 ? 0 : (baseline - optimized) / baseline * 100.0;
    }
}
