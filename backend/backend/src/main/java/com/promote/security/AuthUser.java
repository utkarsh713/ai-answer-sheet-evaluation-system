package com.promote.security;

/** The authenticated caller, taken from the validated JWT and the database (never from request parameters). */
public record AuthUser(Long id, String email, String role) {
    public boolean isAdmin() { return "admin".equals(role); }
    public boolean isFaculty() { return "faculty".equals(role); }
    public boolean isStudent() { return "student".equals(role); }
}
