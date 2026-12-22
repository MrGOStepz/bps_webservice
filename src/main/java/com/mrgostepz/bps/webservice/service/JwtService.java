package com.mrgostepz.bps.webservice.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class JwtService {

    private static final long TOKEN_LIFETIME_SECONDS = 8 * 60 * 60;
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder DECODER = Base64.getUrlDecoder();

    private final ObjectMapper objectMapper;
    private final SecretKey signingKey;
    private final ConcurrentHashMap<String, Instant> revokedTokens = new ConcurrentHashMap<>();

    public JwtService(ObjectMapper objectMapper, @Value("${app.jwt.secret:}") String configuredSecret) {
        this.objectMapper = objectMapper;
        if (configuredSecret == null || configuredSecret.isBlank()) {
            byte[] keyBytes = new byte[32];
            new SecureRandom().nextBytes(keyBytes);
            signingKey = new SecretKeySpec(keyBytes, "HmacSHA256");
        } else {
            try {
                byte[] keyBytes = MessageDigest.getInstance("SHA-256")
                        .digest(configuredSecret.getBytes(StandardCharsets.UTF_8));
                signingKey = new SecretKeySpec(keyBytes, "HmacSHA256");
            } catch (Exception e) {
                throw new IllegalStateException("Unable to initialize JWT signing key", e);
            }
        }
    }

    public String issue(String subject, String role, String name) {
        Instant expiresAt = Instant.now().plusSeconds(TOKEN_LIFETIME_SECONDS);
        Map<String, Object> claims = Map.of(
                "sub", subject,
                "role", role,
                "name", name == null ? "" : name,
                "jti", UUID.randomUUID().toString(),
                "iat", Instant.now().getEpochSecond(),
                "exp", expiresAt.getEpochSecond()
        );
        try {
            String header = ENCODER.encodeToString(
                    objectMapper.writeValueAsBytes(Map.of("alg", "HS256", "typ", "JWT")));
            String payload = ENCODER.encodeToString(objectMapper.writeValueAsBytes(claims));
            String unsigned = header + "." + payload;
            return unsigned + "." + ENCODER.encodeToString(sign(unsigned));
        } catch (Exception e) {
            throw new IllegalStateException("Unable to create authentication token", e);
        }
    }

    public Optional<TokenClaims> validate(String token) {
        Optional<TokenClaims> claims = readClaims(token);
        if (claims.isEmpty()) {
            return Optional.empty();
        }
        purgeExpiredRevocations();
        return revokedTokens.containsKey(claims.get().tokenId()) ? Optional.empty() : claims;
    }

    public void revoke(String token) {
        readClaims(token).ifPresent(claims -> revokedTokens.put(claims.tokenId(), claims.expiresAt()));
    }

    private Optional<TokenClaims> readClaims(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        try {
            String[] parts = token.split("\\.", -1);
            if (parts.length != 3) {
                return Optional.empty();
            }
            Map<String, Object> header = objectMapper.readValue(DECODER.decode(parts[0]),
                    new TypeReference<>() {});
            if (!"HS256".equals(header.get("alg"))) {
                return Optional.empty();
            }
            byte[] suppliedSignature = DECODER.decode(parts[2]);
            byte[] expectedSignature = sign(parts[0] + "." + parts[1]);
            if (!MessageDigest.isEqual(expectedSignature, suppliedSignature)) {
                return Optional.empty();
            }
            Map<String, Object> claims = objectMapper.readValue(DECODER.decode(parts[1]),
                    new TypeReference<>() {});
            String subject = (String) claims.get("sub");
            String role = (String) claims.get("role");
            String name = (String) claims.get("name");
            String tokenId = (String) claims.get("jti");
            long expiry = ((Number) claims.get("exp")).longValue();
            if (subject == null || role == null || tokenId == null || expiry <= Instant.now().getEpochSecond()) {
                return Optional.empty();
            }
            return Optional.of(new TokenClaims(subject, role, name, tokenId, Instant.ofEpochSecond(expiry)));
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    private byte[] sign(String content) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(signingKey);
        return mac.doFinal(content.getBytes(StandardCharsets.US_ASCII));
    }

    private void purgeExpiredRevocations() {
        Instant now = Instant.now();
        revokedTokens.entrySet().removeIf(entry -> !entry.getValue().isAfter(now));
    }

    public record TokenClaims(String subject, String role, String name, String tokenId, Instant expiresAt) {}
}
