package com.krikbuzz.backend.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import com.fasterxml.jackson.databind.ObjectMapper;

@Service
public class JwtService {
    private final String secret;
    private final ObjectMapper mapper = new ObjectMapper();

    public JwtService(@Value("${JWT_SECRET:dev-only-change-me-krikbuzz-secret}") String secret) {
        this.secret = secret;
    }

    public String createToken(String userId, String email, String name, String role) {
        try {
            String header = b64("{\"alg\":\"HS256\",\"typ\":\"JWT\"}");
            long exp = Instant.now().plusSeconds(60L * 60 * 24 * 7).getEpochSecond();
            String payload = b64(mapper.writeValueAsString(Map.of(
                "sub", userId, "email", email, "name", name, "role", role, "exp", exp
            )));
            String sig = sign(header + "." + payload);
            return header + "." + payload + "." + sig;
        } catch (Exception e) {
            throw new RuntimeException("Failed to sign token", e);
        }
    }

    public Map<String, Object> parseAndVerify(String token) {
        try {
            String[] parts = token.split("\\.");
            if (parts.length != 3) return null;
            String expected = sign(parts[0] + "." + parts[1]);
            if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), parts[2].getBytes(StandardCharsets.UTF_8))) return null;
            byte[] json = Base64.getUrlDecoder().decode(parts[1]);
            Map<String, Object> claims = mapper.readValue(json, Map.class);
            long exp = ((Number) claims.get("exp")).longValue();
            if (Instant.now().getEpochSecond() > exp) return null;
            return claims;
        } catch (Exception e) {
            return null;
        }
    }

    private String sign(String data) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
    }

    private String b64(String s) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(s.getBytes(StandardCharsets.UTF_8));
    }
}
