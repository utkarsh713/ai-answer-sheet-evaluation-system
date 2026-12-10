package com.promote.auth;

import com.promote.common.ApiException;
import com.promote.domain.User;
import com.promote.repo.UserRepository;
import com.promote.security.AuthUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    public record LoginRequest(@NotBlank @Email String email, @NotBlank String password) { }

    private final AuthService auth;
    private final UserRepository users;

    public AuthController(AuthService auth, UserRepository users) {
        this.auth = auth;
        this.users = users;
    }

    @PostMapping("/login")
    public AuthService.LoginResponse login(@Valid @RequestBody LoginRequest body, HttpServletRequest req) {
        return auth.login(body.email(), body.password(), req.getRemoteAddr());   // not X-Forwarded-For: it can be spoofed
    }

    @GetMapping("/me")
    public AuthService.UserDto me(@AuthenticationPrincipal AuthUser me) {
        User u = users.findById(me.id()).orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Not authenticated or session expired"));
        return auth.toDto(u);
    }

    /** Stateless JWT: the client discards the token; it also expires by itself. */
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout() { }
}
