package com.jane.casmec.model;

public enum Role {
    ADMIN_FRONTDESK("Admin / Front Desk"),
    DOCTOR("Doctor"),
    PATIENT("Patient");

    private final String label;

    Role(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public static Role fromDatabase(String value) {
        return Role.valueOf(value);
    }
}
