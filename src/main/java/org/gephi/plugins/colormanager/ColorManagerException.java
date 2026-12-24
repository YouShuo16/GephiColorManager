package org.gephi.plugins.colormanager;

/** A user-facing problem while reading or updating Gephi colour partitions. */
public final class ColorManagerException extends Exception {

    private static final long serialVersionUID = 1L;

    public ColorManagerException(String message) {
        super(message);
    }

    public ColorManagerException(String message, Throwable cause) {
        super(message, cause);
    }
}
