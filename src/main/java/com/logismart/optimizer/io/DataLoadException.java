package com.logismart.optimizer.io;

/** Thrown when the input file itself cannot be used (wrong format, missing sheet/column). */
public class DataLoadException extends Exception {
    public DataLoadException(String message) { super(message); }
    public DataLoadException(String message, Throwable cause) { super(message, cause); }
}
