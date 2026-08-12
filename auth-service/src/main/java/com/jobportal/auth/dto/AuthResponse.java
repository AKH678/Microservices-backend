package com.jobportal.auth.dto;

import com.jobportal.auth.model.Role;

public record AuthResponse(
        String token,
        Long userId,
        String fullName,
        String email,
        Role role
) {}
