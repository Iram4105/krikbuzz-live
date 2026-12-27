package com.krikbuzz.backend.controller;

import com.krikbuzz.backend.service.JwtService;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class Auth {
    public record Caller(String id, String name, String role) {}

    private final JwtService jwt;

    public Auth(JwtService jwt) { this.jwt = jwt; }

    public Caller require(String header) {
        Map<String, Object> claims = header != null && header.startsWith("Bearer ")
            ? jwt.parseAndVerify(header.substring(7)) : null;
        if (claims == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in required");
        return new Caller((String) claims.get("sub"), (String) claims.get("name"), (String) claims.get("role"));
    }

    public Caller requireRole(String header, String role) {
        Caller caller = require(header);
        if (!role.equals(caller.role())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Requires the " + role + " role");
        }
        return caller;
    }
}
