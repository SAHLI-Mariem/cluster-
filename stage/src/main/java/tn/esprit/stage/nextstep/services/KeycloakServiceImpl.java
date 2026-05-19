package tn.esprit.stage.nextstep.services;

import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import tn.esprit.stage.nextstep.entities.Role;
import tn.esprit.stage.nextstep.entities.User;
import tn.esprit.stage.nextstep.repositories.UserRepository;

import java.util.Collection;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class KeycloakServiceImpl implements IKeycloakService {

    private final UserRepository userRepository;

    @Override
    public User syncUser(Jwt jwt) {
        String keycloakId = jwt.getSubject();
        String email      = jwt.getClaimAsString("email");
        String username   = jwt.getClaimAsString("preferred_username");
        String firstName  = jwt.getClaimAsString("given_name");
        String lastName   = jwt.getClaimAsString("family_name");

        if (username  == null || username.isBlank())  username  = keycloakId;
        if (email     == null || email.isBlank())     email     = username + "@unknown.com";
        if (firstName == null) firstName = "";
        if (lastName  == null) lastName  = "";

        // ✅ Extraire le rôle depuis le token
        Role roleFromToken = extractRoleFromJwt(jwt);

        String sanitized = username
                .toLowerCase()
                .replaceAll("[^a-z0-9]", "-")
                .substring(0, Math.min(username.length(), 20));
        if (sanitized.isBlank()) sanitized = "user";

        final String fKeycloakId = keycloakId;
        final String fEmail      = email;
        final String fUsername   = username;
        final String fFirstName  = firstName;
        final String fLastName   = lastName;
        final String fSanitized  = sanitized;
        final Role   fRole       = roleFromToken;

        return userRepository.findByKeycloakId(keycloakId)
                .map(existing -> {
                    if (!existing.isActive()) {
                        throw new RuntimeException("Compte désactivé !");
                    }
                    existing.setUsername(fUsername);
                    existing.setRole(fRole); // ✅ sync rôle
                    return userRepository.save(existing);
                })
                .orElseGet(() -> userRepository.save(
                        User.builder()
                                .keycloakId(fKeycloakId)
                                .email(fEmail)
                                .username(fUsername)
                                .firstName(fFirstName)
                                .lastName(fLastName)
                                .role(fRole)          // ✅ rôle depuis token
                                .k8sNamespace("dev-" + fSanitized)
                                .namespaceProvisioned(false)
                                .active(true)
                                .build()
                ));
    }

    // ✅ Extraire le rôle le plus élevé depuis JWT
    private Role extractRoleFromJwt(Jwt jwt) {
        try {
            Map<String, Object> realmAccess =
                    jwt.getClaimAsMap("realm_access");
            if (realmAccess != null
                    && realmAccess.containsKey("roles")) {
                Collection<String> roles =
                        (Collection<String>) realmAccess.get("roles");
                if (roles.contains("ADMIN")) {
                    return Role.ADMIN;
                }
            }
        } catch (Exception e) {
            System.err.println(
                    "Erreur extraction rôle : " + e.getMessage());
        }
        return Role.USER;
    }
}