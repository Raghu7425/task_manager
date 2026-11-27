package model;

/** Allowed task priorities. */
public enum Priority {
    LOW, MEDIUM, HIGH;

    /** Returns the matching priority, or null when the text is not exactly LOW, MEDIUM or HIGH. */
    public static Priority fromString(String value) {
        if (value == null) return null;
        for (Priority p : values()) {
            if (p.name().equals(value.trim())) return p;
        }
        return null;
    }
}
