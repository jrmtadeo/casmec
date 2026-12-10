package com.jane.casmec.model;

public record SessionUser(
        long userId,
        String username,
        String displayName,
        Role role,
        Long doctorId,
        Long patientId,
        boolean mustChangePassword
) {
}
