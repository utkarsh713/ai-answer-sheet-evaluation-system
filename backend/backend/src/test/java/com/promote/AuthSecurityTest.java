package com.promote;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.promote.config.PromoteProperties;
import com.promote.domain.User;
import java.time.Instant;
import java.util.Date;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AuthSecurityTest extends ApiTestBase {
    private String login(String email, String password) { return "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"; }

    @Test void loginSuccessAndMe() throws Exception {
        String token = token("stu@t.edu");
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("student")).andExpect(jsonPath("$.enrollment_no").value("BCA003"))
                .andExpect(jsonPath("$.password_hash").doesNotExist());
    }

    @Test void wrongPasswordAndUnknownUserGetTheSameAnswer() throws Exception {
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(login("stu@t.edu", "nope")))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.detail").value("Invalid email or password"));
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(login("ghost@t.edu", "nope")))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.detail").value("Invalid email or password"));
    }

    @Test void loginIsRateLimited() throws Exception {
        for (int i = 0; i < 5; i++)
            mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(login("stu@t.edu", "bad"))).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(login("stu@t.edu", "bad"))).andExpect(status().isTooManyRequests());
    }

    @Test void invalidLoginBodyIs422() throws Exception {
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"not-an-email\",\"password\":\"\"}"))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.detail[0].loc[1]").exists());
    }

    @Test void protectedEndpointsNeedAValidToken() throws Exception {
        mvc.perform(get("/api/v1/auth/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer garbage")).andExpect(status().isUnauthorized());
    }

    @Test void expiredTokenIsRejected() throws Exception {
        Long id = users.findByEmailIgnoreCase("stu@t.edu").orElseThrow().getId();
        String t = JWT.create().withSubject(String.valueOf(id)).withExpiresAt(Date.from(Instant.now().minusSeconds(60)))
                .sign(Algorithm.HMAC256("test-secret-test-secret-test-secret-test-secret"));
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + t)).andExpect(status().isUnauthorized());
    }

    @Test void tokenSignedWithAnotherSecretIsRejected() throws Exception {
        Long id = users.findByEmailIgnoreCase("stu@t.edu").orElseThrow().getId();
        String t = JWT.create().withSubject(String.valueOf(id)).withExpiresAt(Date.from(Instant.now().plusSeconds(600))).sign(Algorithm.HMAC256("x".repeat(48)));
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + t)).andExpect(status().isUnauthorized());
    }

    @Test void inactiveUserCannotLogInAndOldTokenStopsWorking() throws Exception {
        String token = token("stu@t.edu");
        User u = users.findByEmailIgnoreCase("stu@t.edu").orElseThrow();
        u.setActive(false);
        users.saveAndFlush(u);
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(login("stu@t.edu", PW))).andExpect(status().isUnauthorized());
    }

    @Test void configRejectsMissingShortAndPlaceholderSecrets() {
        for (String bad : new String[]{null, "", "short", "changeme" + "x".repeat(40)})
            assertThrows(IllegalStateException.class, () -> new PromoteProperties(bad, 60, "http://localhost:5173", "./storage", 25, "http://localhost:8001", 5, 60));
    }

    @Test void healthEndpointIsPublic() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));
    }
}
