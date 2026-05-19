package tn.esprit.stage.nextstep.services;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import tn.esprit.stage.nextstep.dto.AppRequest;
import tn.esprit.stage.nextstep.dto.AppResponse;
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
import java.util.Optional;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class AppServiceImp implements IAppService {

    private final ApplicationRepository applicationRepository;
    private final UserRepository        userRepository;
    private final DeploymentRepository  deploymentRepository;
    private final KubernetesService     kubernetesService;
    private final KnativeService        knativeService; // ✅ AJOUTÉ

    // ── Créer une app ─────────────────────────────────────
    @Override
    public AppResponse createApp(AppRequest request,
                                 String keycloakId) {
        User owner = getOwner(keycloakId);

        Application app = Application.builder()
                .name(request.getName())
                .dockerImage(request.getDockerImage())
                .description(request.getDescription())
                .port(request.getPort())
                .envVariables(request.getEnvVariables())
                .type(request.getType())
                .kafkaTopic(request.getKafkaTopic()) // ✅ AJOUTÉ
                .owner(owner)
                .build();

        return toResponse(applicationRepository.save(app));
    }

    // ── Mes apps ──────────────────────────────────────────
    @Override
    public List<AppResponse> getMyApps(String keycloakId) {
        User owner = getOwner(keycloakId);
        return applicationRepository
                .findByOwnerId(owner.getId())
                .stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    // ── Une app ───────────────────────────────────────────
    @Override
    public AppResponse getApp(Long appId,
                              String keycloakId) {
        User owner = getOwner(keycloakId);
        return toResponse(getAppForOwner(
                appId, owner.getId()));
    }

    // ── Modifier une app ──────────────────────────────────
    @Override
    public AppResponse updateApp(Long appId,
                                 AppRequest request,
                                 String keycloakId) {
        User owner = getOwner(keycloakId);
        Application app = getAppForOwner(
                appId, owner.getId());

        if (request.getName() != null
                && !request.getName().isBlank())
            app.setName(request.getName());
        if (request.getDockerImage() != null
                && !request.getDockerImage().isBlank())
            app.setDockerImage(request.getDockerImage());
        if (request.getDescription() != null)
            app.setDescription(request.getDescription());
        if (request.getPort() != null)
            app.setPort(request.getPort());
        if (request.getEnvVariables() != null)
            app.setEnvVariables(request.getEnvVariables());
        if (request.getType() != null)
            app.setType(request.getType());
        if (request.getKafkaTopic() != null)
            app.setKafkaTopic(request.getKafkaTopic());

        return toResponse(applicationRepository.save(app));
    }

    // ── Supprimer une app ─────────────────────────────────
    @Override
    public void deleteApp(Long appId, String keycloakId) {
        User owner = getOwner(keycloakId);
        Application app = getAppForOwner(
                appId, owner.getId());

        // ✅ Supprimer aussi dans Knative + Kafka
        try {
            String namespace = owner.getK8sNamespace();
            // Supprimer KafkaSource si event-driven
            if (app.getKafkaTopic() != null) {
                knativeService.deleteKafkaSource(
                        namespace, app.getName());
            }
            // Supprimer Knative Service
            knativeService.deleteKnativeService(
                    namespace, app.getName());
        } catch (Exception e) {
            log.warn("Cleanup K8s lors suppression app : {}",
                    e.getMessage());
        }

        applicationRepository.delete(app);
    }

    // ── ✅ Déployer avec Knative (Serverless) ─────────────
    @Override
    public DeploymentResponse deployApp(Long appId,
                                        String keycloakId) {
        User owner = getOwner(keycloakId);
        Application app = getAppForOwner(
                appId, owner.getId());

        // Créer l'entrée en DB
        Deployment deployment = Deployment.builder()
                .application(app)
                .status(DeploymentStatus.BUILDING)
                .startedAt(LocalDateTime.now())
                .build();
        deploymentRepository.save(deployment);

        try {
            int port = parsePort(app.getPort());
            String namespace = owner.getK8sNamespace();

            log.info("🚀 Déploiement Serverless : {}/{} → {}",
                    namespace, app.getName(),
                    app.getDockerImage());
            kubernetesService.provisionUserDatabase(namespace, app.getName());


            // ✅ TOUJOURS Serverless avec Knative
            knativeService.createKnativeService(
                    namespace,
                    app.getName(),
                    app.getDockerImage(),
                    port,
                    app.getEnvVariables()
            );

            // ✅ Si kafkaTopic → Event-Driven
            if (app.getKafkaTopic() != null
                    && !app.getKafkaTopic().isBlank()) {

                log.info("📨 Mode Event-Driven avec Kafka : {}",
                        app.getKafkaTopic());

                // Créer le Kafka Topic
                knativeService.createKafkaTopic(
                        app.getKafkaTopic(), 3);

                // Créer le KafkaSource
                knativeService.createKafkaSource(
                        namespace,
                        app.getName(),
                        app.getKafkaTopic()
                );
            }

            // ✅ Attendre le vrai statut Knative
            DeploymentStatus realStatus =
                    waitForKnativeStatus(
                            namespace, app.getName(), 60);

            deployment.setStatus(realStatus);

            if (realStatus == DeploymentStatus.RUNNING) {
                // Récupérer l'URL Knative
                String url = knativeService
                        .getKnativeServiceUrl(
                                namespace, app.getName());
                deployment.setDeployedUrl(url);

                // Récupérer le pod (peut être absent
                // si scale-to-zero actif)
                List<String> pods = kubernetesService
                        .getPodsForApp(
                                namespace, app.getName());
                if (!pods.isEmpty()) {
                    deployment.setPodName(pods.get(0));
                }

                log.info("✅ Déployé : {} → {}",
                        app.getName(), url);
            }

        } catch (Exception e) {
            log.error("❌ Échec déploiement : {}",
                    e.getMessage());
            deployment.setStatus(DeploymentStatus.FAILED);
            deployment.setLogs(e.getMessage());
        }

        deployment.setFinishedAt(LocalDateTime.now());
        deploymentRepository.save(deployment);

        return toDeployResponse(deployment);
    }

    // ── ✅ Stopper le Knative Service ─────────────────────
    @Override
    public void undeployApp(Long appId,
                            String keycloakId) {
        User owner = getOwner(keycloakId);
        Application app = getAppForOwner(
                appId, owner.getId());

        String namespace = owner.getK8sNamespace();

        // Supprimer KafkaSource si event-driven
        if (app.getKafkaTopic() != null) {
            knativeService.deleteKafkaSource(
                    namespace, app.getName());
        }

        // Supprimer le Knative Service
        knativeService.deleteKnativeService(
                namespace, app.getName());

        // Mettre à jour en DB
        deploymentRepository
                .findTopByApplicationIdOrderByStartedAtDesc(
                        appId)
                .ifPresent(d -> {
                    d.setStatus(DeploymentStatus.STOPPED);
                    d.setFinishedAt(LocalDateTime.now());
                    deploymentRepository.save(d);
                });

        log.info("⏹️ App stoppée : {}/{}", namespace,
                app.getName());
    }

    // ── Deployments d'une app ─────────────────────────────
    @Override
    public List<DeploymentResponse> getAppDeployments(
            Long appId, String keycloakId) {
        User owner = getOwner(keycloakId);
        getAppForOwner(appId, owner.getId());

        // ✅ Récupérer depuis Knative en temps réel
        List<DeploymentResponse> knativeDeployments =
                knativeService
                        .listKnativeServices(owner.getK8sNamespace())
                        .stream()
                        .map(svc -> knativeServiceToResponse(svc,
                                owner.getK8sNamespace()))
                        .collect(Collectors.toList());

        // Fallback sur historique DB
        if (knativeDeployments.isEmpty()) {
            return deploymentRepository
                    .findByApplicationIdOrderByStartedAtDesc(
                            appId)
                    .stream()
                    .map(this::toDeployResponse)
                    .collect(Collectors.toList());
        }

        return knativeDeployments;
    }

    // ── ADMIN ─────────────────────────────────────────────
    @Override
    public List<AppResponse> getAllApps() {
        return applicationRepository.findAll()
                .stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @Override
    public AppResponse getAppByAdmin(Long appId) {
        return toResponse(applicationRepository
                .findById(appId)
                .orElseThrow(() -> new RuntimeException(
                        "Application non trouvée")));
    }

    @Override
    public void deleteAppByAdmin(Long appId) {
        Application app = applicationRepository
                .findById(appId)
                .orElseThrow(() -> new RuntimeException(
                        "Application non trouvée"));

        // Cleanup Knative + Kafka
        try {
            if (app.getOwner() != null) {
                String namespace =
                        app.getOwner().getK8sNamespace();
                if (app.getKafkaTopic() != null) {
                    knativeService.deleteKafkaSource(
                            namespace, app.getName());
                }
                knativeService.deleteKnativeService(
                        namespace, app.getName());
            }
        } catch (Exception e) {
            log.warn("Cleanup admin : {}", e.getMessage());
        }

        applicationRepository.deleteById(appId);
    }

    // ════════════════════════════════════════════════════════
    //  HELPERS PRIVÉS
    // ════════════════════════════════════════════════════════

    // ── Attendre le statut Knative ────────────────────────
    private DeploymentStatus waitForKnativeStatus(
            String namespace,
            String appName,
            int timeoutSeconds) {

        int elapsed  = 0;
        int interval = 5; // vérifier toutes les 5s

        while (elapsed < timeoutSeconds) {
            try {
                Thread.sleep(interval * 1000L);
                elapsed += interval;

                String status =
                        knativeService.getKnativeServiceStatus(
                                namespace, appName);

                log.debug("⏳ Knative status [{}s] : {}",
                        elapsed, status);

                if ("RUNNING".equals(status)) {
                    return DeploymentStatus.RUNNING;
                }
                if ("FAILED".equals(status)) {
                    return DeploymentStatus.FAILED;
                }
                // BUILDING/PENDING → continuer

            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return DeploymentStatus.FAILED;
            } catch (Exception e) {
                log.error("Erreur check Knative : {}",
                        e.getMessage());
                return DeploymentStatus.FAILED;
            }
        }

        // Timeout → PENDING
        log.warn("⚠️ Timeout Knative pour : {}", appName);
        return DeploymentStatus.PENDING;
    }

    private int parsePort(String port) {
        try {
            return (port != null && !port.isBlank())
                    ? Integer.parseInt(port) : 8080;
        } catch (NumberFormatException e) {
            return 8080;
        }
    }

    private User getOwner(String keycloakId) {
        return userRepository
                .findByKeycloakId(keycloakId)
                .orElseThrow(() -> new RuntimeException(
                        "Utilisateur non trouvé"));
    }

    private Application getAppForOwner(
            Long appId, Long ownerId) {
        return applicationRepository
                .findByIdAndOwnerId(appId, ownerId)
                .orElseThrow(() -> new RuntimeException(
                        "Application non trouvée"));
    }

    // ── toResponse ────────────────────────────────────────
    private AppResponse toResponse(Application app) {
        Optional<Deployment> lastDeploy =
                deploymentRepository
                        .findTopByApplicationIdOrderByStartedAtDesc(
                                app.getId());

        String lastStatus = lastDeploy
                .map(d -> d.getStatus().name())
                .orElse("NONE");
        String deployedUrl = lastDeploy
                .map(Deployment::getDeployedUrl)
                .orElse(null);
        String podName = lastDeploy
                .map(Deployment::getPodName)
                .orElse(null);

        return AppResponse.builder()
                .id(String.valueOf(app.getId()))
                .name(app.getName())
                .dockerImage(app.getDockerImage())
                .description(app.getDescription())
                .port(app.getPort())
                .type(app.getType() != null
                        ? app.getType().name() : null)
                .ownerEmail(app.getOwner() != null
                        ? app.getOwner().getEmail() : null)
                .createdAt(app.getCreatedAt())
                .lastDeployStatus(lastStatus)
                .deployedUrl(deployedUrl)
                .podName(podName)
                .kafkaTopic(app.getKafkaTopic())
                .eventDriven(app.getKafkaTopic() != null
                        && !app.getKafkaTopic().isBlank())
                .build();
    }

    private DeploymentResponse toDeployResponse(
            Deployment d) {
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

    @SuppressWarnings("unchecked")
    private DeploymentResponse knativeServiceToResponse(
            Map<String, Object> svc, String namespace) {
        Map<String, Object> meta =
                (Map<String, Object>) svc.get("metadata");
        Map<String, Object> status =
                (Map<String, Object>) svc.get("status");

        String name = meta != null
                ? (String) meta.get("name") : "unknown";
        String url  = status != null
                ? (String) status.get("url") : null;

        String svcStatus =
                knativeService.getKnativeServiceStatus(
                        namespace, name);

        return DeploymentResponse.builder()
                .id(name)
                .appName(name)
                .status(svcStatus)
                .deployedUrl(url)
                .startedAt(LocalDateTime.now())
                .build();
    }
}
