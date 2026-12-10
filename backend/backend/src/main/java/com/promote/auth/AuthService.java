package com.promote.auth;

import com.promote.common.ApiException;
import com.promote.common.AuditService;
import com.promote.domain.StudentProfile;
import com.promote.domain.User;
import com.promote.repo.StudentProfileRepository;
import com.promote.repo.UserRepository;
import com.promote.security.JwtService;
import com.promote.security.LoginRateLimiter;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {
    public record UserDto(Long id, String email, String fullName, String role, String enrollmentNo) { }
    public record LoginResponse(String accessToken, String tokenType, long expiresIn, UserDto user) { }

    private final UserRepository users;
    private final StudentProfileRepository students;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final LoginRateLimiter limiter;
    private final AuditService audit;
    private final String dummyHash;   // compared when the email is unknown, so timing does not reveal which emails exist

    public AuthService(UserRepository users, StudentProfileRepository students, PasswordEncoder encoder,
                       JwtService jwt, LoginRateLimiter limiter, AuditService audit) {
        this.users = users;
        this.students = students;
        this.encoder = encoder;
        this.jwt = jwt;
        this.limiter = limiter;
        this.audit = audit;
        this.dummyHash = encoder.encode("dummy-password-for-timing");
    }

    public LoginResponse login(String email, String password, String clientAddress) {
        limiter.check(clientAddress, email);
        User u = users.findByEmailIgnoreCase(email.trim()).orElse(null);
        boolean ok = encoder.matches(password, u != null ? u.getPasswordHash() : dummyHash);
        if (u == null || !ok || !u.isActive()) {
            audit.log(u == null ? null : u.getId(), "auth.login_failed", "user", u == null ? null : u.getId(), Map.of("email", email));
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
        }
        return new LoginResponse(jwt.issue(u), "bearer", jwt.expirySeconds(), toDto(u));
    }

    public UserDto toDto(User u) {
        String enrollment = students.findByUserId(u.getId()).map(StudentProfile::getEnrollmentNo).orElse(null);
        return new UserDto(u.getId(), u.getEmail(), u.getFullName(), u.getRole(), enrollment);
    }
}
