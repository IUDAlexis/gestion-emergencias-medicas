package org.iudigital.emergencies;

public enum EmergencySeverity {

    CRITICAL(100),
    SERIOUS(75),
    MODERATE(50),
    MINOR(25);

    private final int priority;

    EmergencySeverity(int priority) {
        this.priority = priority;
    }

    public int getPriority() {
        return priority;
    }

}

