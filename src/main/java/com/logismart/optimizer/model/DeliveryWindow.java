package com.logismart.optimizer.model;

/**
 * Delivery window in minutes from midnight. "Flexible" orders are treated as
 * 08:00-17:00 (any time during the business day) - documented assumption.
 */
public class DeliveryWindow {
    public static final int DAY_START = 8 * 60;
    public static final int DAY_END = 17 * 60;

    private final String label;
    private final int startMin;
    private final int endMin;
    private final boolean flexible;

    private DeliveryWindow(String label, int startMin, int endMin, boolean flexible) {
        this.label = label;
        this.startMin = startMin;
        this.endMin = endMin;
        this.flexible = flexible;
    }

    public static DeliveryWindow parse(String value) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Delivery window is missing");
        String v = value.trim();
        if (v.equalsIgnoreCase("Flexible")) return new DeliveryWindow("Flexible", DAY_START, DAY_END, true);
        String[] parts = v.split("-");
        if (parts.length != 2) throw new IllegalArgumentException("Invalid delivery window '" + value + "'");
        int s = toMinutes(parts[0]);
        int e = toMinutes(parts[1]);
        if (e <= s) throw new IllegalArgumentException("Window end before start '" + value + "'");
        return new DeliveryWindow(v, s, e, false);
    }

    private static int toMinutes(String hhmm) {
        String[] p = hhmm.trim().split(":");
        if (p.length != 2) throw new IllegalArgumentException("Invalid time '" + hhmm + "'");
        int h = Integer.parseInt(p[0]);
        int m = Integer.parseInt(p[1]);
        if (h < 0 || h > 23 || m < 0 || m > 59) throw new IllegalArgumentException("Invalid time '" + hhmm + "'");
        return h * 60 + m;
    }

    public String getLabel() { return label; }
    public int getStartMin() { return startMin; }
    public int getEndMin() { return endMin; }
    public boolean isFlexible() { return flexible; }

    /** Two windows can share a trip if they are equal or one of them is flexible. */
    public boolean compatibleWith(DeliveryWindow other) {
        return flexible || other.flexible || label.equals(other.label);
    }

    public static String clock(double minutes) {
        int m = (int) Math.round(minutes);
        return String.format("%02d:%02d", m / 60, m % 60);
    }
}
