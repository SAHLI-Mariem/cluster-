package tn.esprit.stage.nextstep.services;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import tn.esprit.stage.nextstep.dto.DeploymentResponse;
import tn.esprit.stage.nextstep.entities.Application;
import tn.esprit.stage.nextstep.entities.Deployment;
import tn.esprit.stage.nextstep.entities.DeploymentStatus;
import tn.esprit.stage.nextstep.entities.User;
import tn.esprit.stage.nextstep.repositories.ApplicationRepository;
import tn.esprit.stage.nextstep.repositories.DeploymentRepository;
import tn.esprit.stage.nextstep.repositories.UserRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class DeployServiceImp implements IDeployService {

    private final DeploymentRepository  deploymentRepository;
    private final ApplicationRepository applicationRepository;
    private final UserRepository        userRepository;
    private final KnativeService        knativeService; // ✅ Knative

    // ── USER — deployments d'une app ─────────────────────
    @Override
    public List<DeploymentResponse> getMyDeployments(
            Long appId, String keycloakId) {

        User owner = userRepository
                .findByKeycloakId(keycloakId)
                .orElseThrow(() ->
                        new RuntimeException("Utilisateur non trouvé"));

        Application app = applicationRepository
                .findByIdAndOwnerId(appId, owner.getId())
                .orElseThrow(() ->
                        new RuntimeException("Application non trouvée"));

        String namespace = owner.getK8sNamespace();
        String appName   = app.getName();

        // ✅ Récupérer depuis Knative (pas K8s classique)
        List<DeploymentResponse> knativeDeployments =
                knativeService.listKnativeServices(namespace)
                        .stream()
                        .filter(svc -> {
                            Map<String, Object> meta =
                                    (Map<String, Object>)
                                            svc.get("metadata");
                            return meta != null
                                    && appName.equals(meta.get("name"));
                        })
                        .map(svc -> knativeToResponse(svc, namespace))
                        .collect(Collectors.toList());

        // Si Knative retourne des résultats → les utiliser
        if (!knativeDeployments.isEmpty()) {
            return knativeDeployments;
        }

        // Sinon → historique DB
        return deploymentRepository
                .findByApplicationIdOrderByStartedAtDesc(appId)
                .stream()
                .map(this::toDbResponse)
                .collect(Collectors.toList());
    }

    // ── ADMIN — tous les deployments ─────────────────────
    @Override
    public List<DeploymentResponse> getAllDeployments() {
        // ✅ Parcourir tous les namespaces Knative
        return userRepository.findAll()
                .stream()
                .filter(user ->
                        user.getK8sNamespace() != null
                                && !user.getK8sNamespace().isBlank()
                )
                .flatMap(user ->
                        knativeService
                                .listKnativeServices(
                                        user.getK8sNamespace())
                                .stream()
                                .map(svc -> knativeToResponse(
                                        svc, user.getK8sNamespace()))
                )
                .collect(Collectors.toList());
    }

    // ── ADMIN — filtrer par statut ────────────────────────
    @Override
    public List<DeploymentResponse> getDeploymentsByStatus(
            String status) {

        // ✅ Valider le statut avant de l'utiliser
        DeploymentStatus deploymentStatus;
        try {
            deploymentStatus = DeploymentStatus
                    .valueOf(status.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new RuntimeException(
                    "Statut invalide : " + status
                            + ". Valeurs acceptées : "
                            + "PENDING, BUILDING, RUNNING, "
                            + "FAILED, STOPPED"
            );
        }

        return userRepository.findAll()
                .stream()
                .filter(user ->
                        user.getK8sNamespace() != null
                                && !user.getK8sNamespace().isBlank()
                )
                .flatMap(user ->
                        knativeService
                                .listKnativeServices(
                                        user.getK8sNamespace())
                                .stream()
                                .map(svc -> knativeToResponse(
                                        svc, user.getK8sNamespace()))
                )
                // ✅ Comparer avec le nom de l'enum
                .filter(d -> deploymentStatus.name()
                        .equalsIgnoreCase(d.getStatus()))
                .collect(Collectors.toList());
    }

    // ── Helpers ───────────────────────────────────────────

    // Convertir un Knative Service en DeploymentResponse
    @SuppressWarnings("unchecked")
    private DeploymentResponse knativeToResponse(
            Map<String, Object> svc, String namespace) {

        Map<String, Object> meta =
                (Map<String, Object>) svc.get("metadata");
        Map<String, Object> status =
                (Map<String, Object>) svc.get("status");

        String name = meta != null
                ? (String) meta.get("name") : "unknown";
        String url  = status != null
                ? (String) status.get("url") : null;

        // ✅ Statut réel depuis Knative
        String knStatus = knativeService
                .getKnativeServiceStatus(namespace, name);

        return DeploymentResponse.builder()
                .id(name)
                .appName(name)
                .status(knStatus)
                .deployedUrl(url)
                .startedAt(LocalDateTime.now())
                .build();
    }

    // Convertir un Deployment DB en DeploymentResponse
    private DeploymentResponse toDbResponse(Deployment d) {
        return DeploymentResponse.builder()
                .id(String.valueOf(d.getId()))
                .appName(d.getApplication() != null
                        ? d.getApplication().getName() : "")
                .status(d.getStatus().name())
                .deployedUrl(d.getDeployedUrl())
                .logs(d.getLogs())
                .podName(d.getPodName())
                .startedAt(d.getStartedAt())
                .finishedAt(d.getFinishedAt())
                .build();
    }
}