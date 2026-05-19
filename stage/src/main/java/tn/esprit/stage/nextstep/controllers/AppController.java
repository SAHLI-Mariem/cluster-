package tn.esprit.stage.nextstep.controllers;


import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import tn.esprit.stage.nextstep.dto.AppRequest;
import tn.esprit.stage.nextstep.dto.AppResponse;
import tn.esprit.stage.nextstep.dto.DeploymentResponse;
import tn.esprit.stage.nextstep.services.IAppService;
import tn.esprit.stage.nextstep.services.IKeycloakService;

import java.util.List;
//@CrossOrigin(origins = "http://localhost:4200")

@RestController
@RequestMapping("/api/apps")
@RequiredArgsConstructor
public class AppController {
    private final IAppService appService;
    private final IKeycloakService keycloakService;

    @PostMapping
    @PreAuthorize("hasAnyRole('USER')")
    public ResponseEntity<AppResponse> createApp(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody AppRequest request) {
        keycloakService.syncUser(jwt);
        return ResponseEntity.ok(
                appService.createApp(request, jwt.getSubject()));
    }

    @PostMapping("/{id}/deploy")
    @PreAuthorize("hasAnyRole('USER')")
    public ResponseEntity<DeploymentResponse> deployApp(
            @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(
                appService.deployApp(id, jwt.getSubject()));
    }

    @DeleteMapping("/{id}/undeploy")
    @PreAuthorize("hasAnyRole('USER')")
    public ResponseEntity<Void> undeployApp(
            @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt) {
        appService.undeployApp(id, jwt.getSubject());
        return ResponseEntity.noContent().build();
    }


    @GetMapping
    @PreAuthorize("hasAnyRole('USER')")
    public ResponseEntity<List<AppResponse>> getMyApps(
            @AuthenticationPrincipal Jwt jwt) {
        keycloakService.syncUser(jwt);
        return ResponseEntity.ok(
                appService.getMyApps(jwt.getSubject()));
    }


    @GetMapping("/myapp/{id}")
    @PreAuthorize("hasAnyRole('USER')")
    public ResponseEntity<AppResponse> getApp(
            @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(
                appService.getApp(id, jwt.getSubject()));
    }

    @GetMapping("/{id}/deployments")
    @PreAuthorize("hasAnyRole('USER')")
    public ResponseEntity<List<DeploymentResponse>> getDeployments(
            @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(
                appService.getAppDeployments(id, jwt.getSubject()));
    }



    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('USER')")
    public ResponseEntity<Void> deleteApp(
            @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt) {
        appService.deleteApp(id, jwt.getSubject());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/admin/all")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<AppResponse>> getAllApps() {
        return ResponseEntity.ok(appService.getAllApps());
    }



    @GetMapping("/admin/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<AppResponse> getAppByAdmin(
            @PathVariable Long id) {
        return ResponseEntity.ok(appService.getAppByAdmin(id));

    }


    @DeleteMapping("/admin/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deleteByAdmin(
            @PathVariable Long id) {
        appService.deleteAppByAdmin(id);
        return ResponseEntity.noContent().build();
    }










}
