package com.krikbuzz.backend.config;

import com.krikbuzz.backend.model.User;
import com.krikbuzz.backend.repo.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

/** Admins can only be created from environment variables, never through signup. */
@Component
public class SeedUsers implements CommandLineRunner {
    private final UserRepository users;
    @Value("${app.admin-email}") private String adminEmail;
    @Value("${app.admin-password}") private String adminPassword;
    @Value("${app.fan-email}") private String fanEmail;
    @Value("${app.fan-password}") private String fanPassword;

    public SeedUsers(UserRepository users) { this.users = users; }

    @Override
    public void run(String... args) {
        seed(adminEmail, adminPassword, "Admin", "admin");
        seed(fanEmail, fanPassword, "Test Fan", "fan");
    }

    private void seed(String email, String password, String name, String role) {
        String key = email.trim().toLowerCase();
        if (key.isEmpty() || password.isEmpty() || users.findByEmail(key).isPresent()) return;
        users.save(new User(key, new BCryptPasswordEncoder().encode(password), name, role));
    }
}
