package com.krikbuzz.backend.controller;

import com.krikbuzz.backend.model.User;
import com.krikbuzz.backend.repo.UserRepository;
import com.krikbuzz.backend.service.JwtService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final UserRepository users;
    private final JwtService jwt;

    public AuthController(UserRepository users, JwtService jwt) {
        this.users = users;
        this.jwt = jwt;
    }

    @PostMapping("/signup")
    public ResponseEntity<Object> signup(@RequestBody Map<String, String> body) {
        String email = body.getOrDefault("email", "").trim().toLowerCase();
        String password = body.getOrDefault("password", "");
        String name = body.getOrDefault("name", "").trim();
        if (email.isEmpty() || password.length() < 6 || name.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Valid email, name, and 6+ char password required"));
        }
        if (users.findByEmail(email).isPresent()) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", "Email already registered"));
        }
        String role = email.endsWith("@krikbuzz.admin") ? "admin" : "fan";
        User saved = users.save(new User(email, hash(password), name, role));
        String token = jwt.createToken(saved.getId(), saved.getEmail(), saved.getName(), saved.getRole());
        return ResponseEntity.ok(Map.of(
            "token", token,
            "user", Map.of("id", saved.getId(), "email", saved.getEmail(), "name", saved.getName(), "role", saved.getRole())
        ));
    }

    @PostMapping("/login")
    public ResponseEntity<Object> login(@RequestBody Map<String, String> body) {
        String email = body.getOrDefault("email", "").trim().toLowerCase();
        String password = body.getOrDefault("password", "");
        return users.findByEmail(email)
            .filter(u -> u.getPasswordHash().equals(hash(password)))
            .<ResponseEntity<Object>>map(u -> ResponseEntity.ok(Map.of(
                "token", jwt.createToken(u.getId(), u.getEmail(), u.getName(), u.getRole()),
                "user", Map.of("id", u.getId(), "email", u.getEmail(), "name", u.getName(), "role", u.getRole())
            )))
            .orElseGet(() -> ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Invalid credentials")));
    }

    private String hash(String raw) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return Base64.getEncoder().encodeToString(md.digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
