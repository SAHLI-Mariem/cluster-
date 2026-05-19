package tn.esprit.stage.nextstep.controllers;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import tn.esprit.stage.nextstep.dto.DeploymentResponse;
import tn.esprit.stage.nextstep.repositories.UserRepository;
import tn.esprit.stage.nextstep.services.IDeployService;
import tn.esprit.stage.nextstep.services.KubernetesService;

import java.util.List;
@CrossOrigin(origins = "http://localhost:4200")

@RestController
@RequestMapping("/api/deployments")
@RequiredArgsConstructor
public class DeploymentController {
    private final IDeployService deployService;
    private final KubernetesService kubernetesService;
    private final UserRepository userRepository;



    @GetMapping("/app/{appId}")
    public ResponseEntity<List<DeploymentResponse>> getMyDeployments(
            @PathVariable Long appId,
            @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(
                deployService.getMyDeployments(appId, jwt.getSubject()));
    }

    @GetMapping("/admin/all")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<DeploymentResponse>> getAllDeployments() {
        return ResponseEntity.ok(deployService.getAllDeployments());
    }



    @GetMapping("/admin/status/{status}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<DeploymentResponse>> getByStatus( @AuthenticationPrincipal Jwt jwt,
            @PathVariable String status) {
        return ResponseEntity.ok(deployService.getDeploymentsByStatus(status));
    }

    @GetMapping("/logs/{podName}")
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    public ResponseEntity<String> getPodLogs(
            @PathVariable String podName,
            @AuthenticationPrincipal Jwt jwt) {
        String namespace = getNamespace(jwt.getSubject());
        return ResponseEntity.ok(
                kubernetesService.getPodLogs(
                        namespace, podName));
    }



    @GetMapping("/pods/{appName}")
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    public ResponseEntity<List<String>> getPodsForApp(
            @PathVariable String appName,
            @AuthenticationPrincipal Jwt jwt) {
        String namespace = getNamespace(jwt.getSubject());
        return ResponseEntity.ok(
                kubernetesService.getPodsForApp(
                        namespace, appName));
    }



    @GetMapping("/status/{appName}")
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    public ResponseEntity<String> getDeploymentStatus(
            @PathVariable String appName,
            @AuthenticationPrincipal Jwt jwt) {
        String namespace = getNamespace(jwt.getSubject());
        return ResponseEntity.ok(
                kubernetesService.getDeploymentStatus(
                        namespace, appName).name());
    }
    private String getNamespace(String keycloakId) {
        return userRepository
                .findByKeycloakId(keycloakId)
                .orElseThrow(() ->
                        new RuntimeException("User non trouvé"))
                .getK8sNamespace();
    }



}
