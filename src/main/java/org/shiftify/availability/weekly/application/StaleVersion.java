package org.shiftify.availability.weekly.application;

public class StaleVersion extends RuntimeException {
    private final int currentVersion;

    public StaleVersion(int currentVersion) {
        super("The availability changed since it was read; it is now at version " + currentVersion + ".");
        this.currentVersion = currentVersion;
    }

    public int currentVersion() {
        return currentVersion;
    }
}
