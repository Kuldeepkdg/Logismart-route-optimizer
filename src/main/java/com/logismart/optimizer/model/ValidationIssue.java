package com.logismart.optimizer.model;

/** A record-level data quality problem. ERROR rows are excluded from optimization. */
public class ValidationIssue {
    public enum Severity { ERROR, WARNING }

    private final String sheet;
    private final String recordId;
    private final int rowNumber;
    private final String check;
    private final String message;
    private final Severity severity;

    public ValidationIssue(String sheet, String recordId, int rowNumber, String check,
                           String message, Severity severity) {
        this.sheet = sheet;
        this.recordId = recordId;
        this.rowNumber = rowNumber;
        this.check = check;
        this.message = message;
        this.severity = severity;
    }

    public String getSheet() { return sheet; }
    public String getRecordId() { return recordId; }
    public int getRowNumber() { return rowNumber; }
    public String getCheck() { return check; }
    public String getMessage() { return message; }
    public Severity getSeverity() { return severity; }

    @Override
    public String toString() {
        return severity + " " + sheet + " row " + rowNumber + " (" + recordId + ") [" + check + "] " + message;
    }
}
