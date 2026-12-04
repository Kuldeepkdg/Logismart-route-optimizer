package com.logismart.optimizer.model;

/** Business priority. Lower rank = served first. */
public enum Priority {
    HIGH(1), MEDIUM(2), LOW(3);

    private final int rank;

    Priority(int rank) { this.rank = rank; }

    public int getRank() { return rank; }

    public static Priority parse(String value) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Priority is missing");
        switch (value.trim().toLowerCase()) {
            case "high": return HIGH;
            case "medium": return MEDIUM;
            case "low": return LOW;
            default: throw new IllegalArgumentException("Unknown priority '" + value + "'");
        }
    }

    public String label() {
        return name().charAt(0) + name().substring(1).toLowerCase();
    }
}
