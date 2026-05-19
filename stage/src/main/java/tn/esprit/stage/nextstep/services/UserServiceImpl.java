package tn.esprit.stage.nextstep.services;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.stereotype.Service;
import tn.esprit.stage.nextstep.dto.*;
import tn.esprit.stage.nextstep.entities.Role;
import tn.esprit.stage.nextstep.entities.User;
import tn.esprit.stage.nextstep.repositories.ApplicationRepository;
import tn.esprit.stage.nextstep.repositories.DeploymentRepository;
import tn.esprit.stage.nextstep.repositories.UserRepository;
import tn.esprit.stage.nextstep.services.KeycloakAdminService;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class UserServiceImpl implements IUserService{
    private final JwtDecoder jwtDecoder;

    private final UserRepository userRepository;

    private final  ApplicationRepository applicationRepository;

    private final DeploymentRepository deploymentRepository;
    private final KeycloakAdminService  keycloakAdminService; // ← AJOUTER

    @Override
    public AuthResponse register(RegisterRequest request) {
        // 1. Créer dans Keycloak
        String keycloakId = keycloakAdminService.createUser(
                request.getEmail(),   // username = email
                request.getEmail(),
                request.getPassword(),
                request.getFullName().split(" ")[0],
                request.getFullName().contains(" ")
                        ? request.getFullName().split(" ", 2)[1] : ""
        );

        // 2. Assigner le rôle USER
        keycloakAdminService.assignRole(keycloakId, "USER");

        // 3. Sauvegarder en DB locale
        String sanitized = request.getEmail()
                .toLowerCase()
                .replaceAll("[^a-z0-9]", "-")
                .substring(0, Math.min(request.getEmail().length(), 20));

        User newUser = User.builder()
                .keycloakId(keycloakId)
                .email(request.getEmail())
                .username(request.getEmail())
                .firstName(request.getFullName().split(" ")[0])
                .lastName(request.getFullName().contains(" ")
                        ? request.getFullName().split(" ", 2)[1] : "")
                .role(Role.USER)
                .k8sNamespace("dev-" + sanitized)
                .namespaceProvisioned(false)
                .active(true)
                .build();

        userRepository.save(newUser);

        // 4. Obtenir le token
        String token = keycloakAdminService.getToken(
                request.getEmail(), request.getPassword());

        ///////////////


       return new AuthResponse(token, request.getEmail(), "USER");
    }

    @Override
    public AuthResponse login(LoginRequest request) {
        // Obtenir le token depuis Keycloak
        String token = keycloakAdminService.getToken(
                request.getEmail(), request.getPassword());
        Jwt jwt = jwtDecoder.decode(token);

        String role = keycloakAdminService.extractRoleFromToken(jwt);
        // Retourner le token
        return new AuthResponse(token, request.getEmail(), role);
///////////////



    }
    @Override
    public UserResponse updateMyProfile(String keycloakId, UpdateUserRequest request) {
        User user = userRepository.findByKeycloakId(keycloakId)
                .orElseThrow(() -> new RuntimeException("Utilisateur non trouvé"));

        //if (request.getFullName() != null) {
        if (request.getFullName() != null && !request.getFullName().isBlank()) {
            String[] parts = request.getFullName().split(" ", 2);
            user.setFirstName(parts[0]);
            user.setLastName(parts.length > 1 ? parts[1] : "");
        }
      //  if (request.getEmail() != null) {
        if (request.getEmail() != null && !request.getEmail().isBlank()) {
            user.setEmail(request.getEmail());
        }

        //return toResponse(userRepository.save(user));


        // 1️⃣ update DB
        userRepository.save(user);

        // 2️⃣ update Keycloak
        keycloakAdminService.updateUser(
                keycloakId,
                user.getEmail(),
                user.getFirstName(),
                user.getLastName()
        );

        return toResponse(user);



    }

    @Override
    public List<UserResponse> getAllUsers() {
        return userRepository.findAll()
                .stream()
                .filter(u -> u.getRole() == Role.USER) // ✅ filtre ici
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @Override
    public UserResponse getUserByKeycloakId(String keycloakId) {
        User user = userRepository.findByKeycloakId(keycloakId)
                .orElseThrow(() -> new RuntimeException("Utilisateur non trouvé"));
        return toResponse(user);
    }


/*

    @Override
    public void toggleUserStatus(String keycloakId) {
        User user = userRepository.findByKeycloakId(keycloakId)
                .orElseThrow(() -> new RuntimeException("Utilisateur non trouvé"));
        user.setActive(!user.isActive());
        userRepository.save(user);

    }*/


    @Override
    public void deleteUser(String keycloakId) {
        User user = userRepository.findByKeycloakId(keycloakId)
                .orElseThrow(() -> new RuntimeException("Utilisateur non trouvé"));
        keycloakAdminService.deleteUser(keycloakId);
        userRepository.delete(user);
    }

    @Override
    public void toggleUserStatus(String keycloakId) {
        User user = userRepository.findByKeycloakId(keycloakId)
                .orElseThrow(() ->
                        new RuntimeException("Utilisateur non trouvé"));

        // Toggle le statut
        boolean newStatus = !user.isActive();
        user.setActive(newStatus);
        userRepository.save(user);

        // ✅ Synchroniser avec Keycloak
        keycloakAdminService.toggleUserEnabled(keycloakId, newStatus);
    }


    @Override
    public DashboardResponse getDashboard() {
        return DashboardResponse.builder()
                .totalUsers(userRepository.count())
                .totalApps(applicationRepository.count())
                .totalDeployments(deploymentRepository.count())
                .successDeployments(deploymentRepository.countByStatus(
                        tn.esprit.stage.nextstep.entities.DeploymentStatus.RUNNING))
                .failedDeployments(deploymentRepository.countByStatus(
                        tn.esprit.stage.nextstep.entities.DeploymentStatus.FAILED))
                .runningDeployments(deploymentRepository.countByStatus(
                        tn.esprit.stage.nextstep.entities.DeploymentStatus.RUNNING))
                .build();
    }


    private UserResponse toResponse(User u) {
        return UserResponse.builder()
                .id(u.getKeycloakId())
                .email(u.getEmail())
                .fullName(u.getFullName())
                .role(u.getRole().name())
                .enabled(u.isActive())
                .createdAt(u.getCreatedAt())
                .totalApps(applicationRepository.countByOwnerId(u.getId()))
                .build();
    }
}
