package com.promote.security;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.exceptions.JWTVerificationException;
import com.promote.config.PromoteProperties;
import com.promote.domain.User;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import org.springframework.stereotype.Service;

@Service
public class JwtService {
    private final Algorithm algorithm;
    private final long minutes;

    public JwtService(PromoteProperties props) {
        this.algorithm = Algorithm.HMAC256(props.jwtSecret());
        this.minutes = props.accessTokenMinutes();
    }

    public String issue(User user) {
        Instant now = Instant.now();
        return JWT.create().withSubject(String.valueOf(user.getId())).withClaim("role", user.getRole())
                .withIssuedAt(now).withExpiresAt(now.plus(minutes, ChronoUnit.MINUTES)).sign(algorithm);
    }

    /** Returns the user id if the token is correctly signed and not expired. */
    public Optional<Long> verify(String token) {
        try {
            return Optional.of(Long.parseLong(JWT.require(algorithm).build().verify(token).getSubject()));
        } catch (JWTVerificationException | NumberFormatException e) {
            return Optional.empty();
        }
    }

    public long expirySeconds() { return minutes * 60; }
}
