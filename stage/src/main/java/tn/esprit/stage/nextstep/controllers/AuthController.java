package tn.esprit.stage.nextstep.controllers;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import tn.esprit.stage.nextstep.dto.AuthResponse;
import tn.esprit.stage.nextstep.dto.LoginRequest;
import tn.esprit.stage.nextstep.dto.RegisterRequest;
import tn.esprit.stage.nextstep.services.IUserService;
@CrossOrigin(origins = "http://localhost:4200")

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final IUserService userService;

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(
            @RequestBody RegisterRequest request) {
        return ResponseEntity.ok(userService.register(request));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(
            @RequestBody LoginRequest request) {
        return ResponseEntity.ok(userService.login(request));
    }
}