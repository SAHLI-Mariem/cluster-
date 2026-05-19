package tn.esprit.stage.nextstep.services;

import tn.esprit.stage.nextstep.dto.*;

import java.util.List;

public interface IUserService {

    // Auth
    AuthResponse register(RegisterRequest request);
    AuthResponse login(LoginRequest request);

    // User — gère son propre profil
   // UserResponse getMyProfile(String email);
    UserResponse updateMyProfile(String keycloakId, UpdateUserRequest request);
    //void deleteMyAccount(String email);

    // Admin — gère tous les utilisateurs
    List<UserResponse> getAllUsers();
    UserResponse getUserByKeycloakId(String keycloakId);
    //UserResponse updateUserRole(String keycloakId, String role);
    void toggleUserStatus(String keycloakId);    // activer / désactiver
    void deleteUser(String keycloakId);
    DashboardResponse getDashboard();



}
