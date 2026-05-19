package tn.esprit.stage.nextstep.services;

import jakarta.ws.rs.core.Response;
import lombok.RequiredArgsConstructor;
import org.keycloak.TokenVerifier;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.admin.client.KeycloakBuilder;
import org.keycloak.representations.AccessToken;
import org.keycloak.representations.idm.CredentialRepresentation;
import org.keycloak.representations.idm.UserRepresentation;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtDecoders;
import org.springframework.stereotype.Service;
import tn.esprit.stage.nextstep.entities.Role;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class KeycloakAdminService {

    @Value("${keycloak.auth-server-url}")
    private String serverUrl;

    @Value("${keycloak.realm}")
    private String realm;

    @Value("${keycloak.admin-client-id}")
    private String clientId;

    @Value("${keycloak.admin-client-secret}")
    private String clientSecret;

    @Value("${keycloak.spring-app-secret}")  // ← AJOUTER
    private String springAppSecret;

    // Obtenir un client Keycloak Admin
    private Keycloak getKeycloakAdmin() {
        return KeycloakBuilder.builder()
                .serverUrl(serverUrl)
                .realm(realm)
                .clientId(clientId)
                .clientSecret(clientSecret)
                .grantType("client_credentials")
                .build();
    }


    // ✅ Créer un utilisateur dans Keycloak
    public String createUser(String username, String email,
                             String password, String firstName,
                             String lastName) {
        Keycloak keycloak = getKeycloakAdmin();

        // Configurer le mot de passe
        CredentialRepresentation credential = new CredentialRepresentation();
        credential.setType(CredentialRepresentation.PASSWORD);
        credential.setValue(password);
        credential.setTemporary(false);

        // Configurer l'utilisateur
        UserRepresentation user = new UserRepresentation();
        user.setUsername(username);
        user.setEmail(email);
        user.setFirstName(firstName);
        user.setLastName(lastName);
        user.setEnabled(true);
        user.setEmailVerified(true);
        user.setCredentials(List.of(credential));

        // Créer l'utilisateur
        Response response = keycloak.realm(realm)
                .users()
                .create(user);

        int status = response.getStatus();

        if (status == 201) {
            // Récupérer l'ID Keycloak du nouvel utilisateur
            String location = response.getHeaderString("Location");
            return location.substring(location.lastIndexOf("/") + 1);
        } else if (status == 409) {
            throw new RuntimeException("Email ou username déjà utilisé !");
        } else {
            throw new RuntimeException("Erreur création utilisateur : " + status);
        }
    }

    // ✅ Obtenir un token (login)
    public String getToken(String username, String password) {
        try {
            Keycloak keycloak = KeycloakBuilder.builder()
                    .serverUrl(serverUrl)
                    .realm(realm)
                    .clientId("spring-app")
                    .clientSecret(springAppSecret)
                    .username(username)
                    .password(password)
                    .grantType("password")
                    .build();

            return keycloak.tokenManager()
                    .getAccessToken()
                    .getToken();
        } catch (Exception e) {
            throw new RuntimeException("Email ou mot de passe incorrect !");
        }
    }

    // ✅ Assigner un rôle à un utilisateur
    public void assignRole(String keycloakUserId, String roleName) {
        Keycloak keycloak = getKeycloakAdmin();
        var roleRepresentation = keycloak.realm(realm)
                .roles()
                .get(roleName)
                .toRepresentation();

        keycloak.realm(realm)
                .users()
                .get(keycloakUserId)
                .roles()
                .realmLevel()
                .add(List.of(roleRepresentation));
    }
    public void deleteUser(String keycloakId) {
        getKeycloakAdmin()
                .realm(realm)
                .users()
                .get(keycloakId)
                .remove();
    }








    public void toggleUserEnabled(String keycloakId, boolean enabled) {
        UserRepresentation user = getKeycloakAdmin()
                .realm(realm)
                .users()
                .get(keycloakId)
                .toRepresentation();

        user.setEnabled(enabled);

        getKeycloakAdmin()
                .realm(realm)
                .users()
                .get(keycloakId)
                .update(user);
    }



    public void updateUser(String keycloakId, String email, String firstName, String lastName) {

        Keycloak keycloak = getKeycloakAdmin();

        UserRepresentation user = keycloak.realm(realm)
                .users()
                .get(keycloakId)
                .toRepresentation();

        user.setEmail(email);
        user.setFirstName(firstName);
        user.setLastName(lastName);

        keycloak.realm(realm)
                .users()
                .get(keycloakId)
                .update(user);
    }



    public String extractRoleFromToken(Jwt jwt) {

        Map<String, Object> realmAccess =
                jwt.getClaimAsMap("realm_access");

        if (realmAccess == null) {
            return "USER";
        }

        Object rolesObj = realmAccess.get("roles");

        if (rolesObj instanceof Collection<?>) {

            Collection<?> roles = (Collection<?>) rolesObj;

            if (roles.contains("ADMIN")) {
                return "ADMIN";
            }
        }

        return "USER";
    }

}