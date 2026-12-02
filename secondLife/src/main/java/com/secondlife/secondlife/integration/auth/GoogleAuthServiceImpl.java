package com.secondlife.secondlife.integration.auth;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import com.secondlife.secondlife.dto.response.GoogleUserInfo;
import com.secondlife.secondlife.exception.UnauthorizedException;
import com.secondlife.secondlife.service.GoogleAuthService;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Slf4j
@Service
public class GoogleAuthServiceImpl implements GoogleAuthService {

    @Value("${app.google.client-id}")
    private String googleClientId;

    @Value("${app.google.allowed-client-ids:}")
    private String additionalGoogleClientIds;

    private GoogleIdTokenVerifier verifier;

    @PostConstruct
    public void init() {
        if (this.verifier == null) {
            List<String> allowedAudiences = resolveAllowedClientIds();
            if (allowedAudiences.isEmpty()) {
                throw new IllegalArgumentException("Google OAuth client ID must be configured");
            }
            GoogleIdTokenVerifier.Builder builder = new GoogleIdTokenVerifier.Builder(
                    new NetHttpTransport(),
                    GsonFactory.getDefaultInstance()
            );

            builder.setAudience(allowedAudiences);
            log.info("Google ID token verifier initialized with {} allowed audience(s)", allowedAudiences.size());

            this.verifier = builder.build();
        }
    }

    public List<String> resolveAllowedClientIds() {
        Set<String> clientIds = new LinkedHashSet<>();
        addCommaSeparatedClientIds(clientIds, googleClientId);
        addCommaSeparatedClientIds(clientIds, additionalGoogleClientIds);
        return List.copyOf(clientIds);
    }

    private void addCommaSeparatedClientIds(Set<String> target, String rawValue) {
        if (rawValue == null || rawValue.isBlank()) {
            return;
        }
        Arrays.stream(rawValue.split(","))
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .forEach(target::add);
    }

    public void setVerifier(GoogleIdTokenVerifier verifier) {
        this.verifier = verifier;
    }

    @Override
    public GoogleUserInfo verifyToken(String idTokenString) {
        if (idTokenString == null || idTokenString.isBlank()) {
            throw new UnauthorizedException("Google ID token is required");
        }

        try {
            GoogleIdToken idToken = verifier.verify(idTokenString.trim());
            if (idToken == null) {
                log.warn("Google ID token verification failed: token is invalid, expired, or has an unrecognized audience");
                throw new UnauthorizedException("Invalid Google ID token");
            }

            GoogleIdToken.Payload payload = idToken.getPayload();
            String email = payload.getEmail();
            boolean emailVerified = Boolean.TRUE.equals(payload.getEmailVerified());
            String name = (String) payload.get("name");
            String picture = (String) payload.get("picture");
            String sub = payload.getSubject();

            if (sub == null || sub.isBlank()) {
                log.warn("Google ID token verification failed: missing subject claim");
                throw new UnauthorizedException("Invalid Google ID token");
            }

            if (email == null || email.isBlank()) {
                throw new UnauthorizedException("Google account has no email associated");
            }

            if (!emailVerified) {
                log.warn("Google ID token rejected: email is not verified");
                throw new UnauthorizedException("Google account email is not verified");
            }

            return new GoogleUserInfo(sub, email, true, name, picture);
        } catch (GeneralSecurityException | IOException | IllegalArgumentException e) {
            log.warn("Error verifying Google ID token: {}", e.getMessage());
            throw new UnauthorizedException("Invalid or unverifiable Google ID token");
        }
    }
}
