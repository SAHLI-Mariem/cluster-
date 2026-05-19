package tn.esprit.stage.nextstep.services;

import io.kubernetes.client.custom.IntOrString;
import io.kubernetes.client.openapi.ApiException;
import io.kubernetes.client.openapi.apis.AppsV1Api;
import io.kubernetes.client.openapi.apis.CoreV1Api;
import io.kubernetes.client.openapi.models.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import tn.esprit.stage.nextstep.dto.DeploymentResponse;
import tn.esprit.stage.nextstep.entities.DeploymentStatus;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class KubernetesService {

    private final CoreV1Api coreV1Api;
    private final AppsV1Api appsV1Api;

    // ── Récupérer tous les deployments d'un namespace ────
    public List<DeploymentResponse> getDeployments(
            String namespace) {
        List<DeploymentResponse> result = new ArrayList<>();
        try {
            V1DeploymentList deploymentList =
                    appsV1Api.listNamespacedDeployment(
                            namespace,
                            null, null, null, null,
                            null, null, null, null,
                            true, null, true
                    );

            for (V1Deployment deployment
                    : deploymentList.getItems()) {

                String name = deployment.getMetadata() != null
                        ? deployment.getMetadata().getName()
                        : "unknown";

                // ✅ Utilise la méthode privée
                // qui prend V1Deployment directement
                DeploymentStatus status =
                        extractStatusFromDeployment(deployment);

                result.add(DeploymentResponse.builder()
                        .id(name)
                        .appName(name)
                        .status(status.name())
                        .podName(getPodName(namespace, name))
                        .startedAt(LocalDateTime.now())
                        .build());
            }
        } catch (ApiException e) {
            // ✅ Si namespace n'existe pas → retourner liste vide
            if (e.getCode() == 404) {
                return result;
            }
            throw new RuntimeException(
                    "Erreur Kubernetes : " + e.getMessage());
        }
        return result;
    }

    // ── Statut réel depuis namespace + appName ────────────
    // Utilisé par waitForDeploymentStatus()
    public DeploymentStatus getDeploymentStatus(
            String namespace, String appName) {
        try {
            V1Deployment deployment = appsV1Api
                    .readNamespacedDeployment(
                            appName, namespace, null);

            return extractStatusFromDeployment(deployment);

        } catch (ApiException e) {
            if (e.getCode() == 404) {
                return DeploymentStatus.STOPPED;
            }
            return DeploymentStatus.FAILED;
        }
    }

    // ── Méthode privée — extraire statut depuis objet ────
    // ✅ Utilisée par getDeployments() et getDeploymentStatus()
    private DeploymentStatus extractStatusFromDeployment(
            V1Deployment deployment) {

        if (deployment == null
                || deployment.getStatus() == null) {
            return DeploymentStatus.PENDING;
        }

        Integer ready    = deployment.getStatus()
                .getReadyReplicas();
        Integer desired  = deployment.getSpec() != null
                ? deployment.getSpec().getReplicas() : 1;
        Integer available = deployment.getStatus()
                .getAvailableReplicas();

        // Vérifier les conditions d'erreur
        List<V1DeploymentCondition> conditions =
                deployment.getStatus().getConditions();

        if (conditions != null) {
            for (V1DeploymentCondition condition
                    : conditions) {
                if ("ReplicaFailure".equals(
                        condition.getType())
                        && "True".equals(
                        condition.getStatus())) {
                    return DeploymentStatus.FAILED;
                }
            }
        }

        // Tous les pods prêts → RUNNING
        if (ready != null
                && desired != null
                && ready >= desired
                && ready > 0) {
            return DeploymentStatus.RUNNING;
        }

        // Pods en cours → BUILDING
        if (available != null && available > 0) {
            return DeploymentStatus.BUILDING;
        }

        return DeploymentStatus.PENDING;
    }

    // ── Récupérer les pods d'une application ─────────────
    public List<String> getPodsForApp(
            String namespace, String appName) {
        List<String> pods = new ArrayList<>();
        try {
            V1PodList podList = coreV1Api
                    .listNamespacedPod(
                            namespace,
                            null, null, null,
                            "app=" + appName,
                            null, null, null,
                            null, null, null, null
                    );

            for (V1Pod pod : podList.getItems()) {
                if (pod.getMetadata() != null) {
                    pods.add(pod.getMetadata().getName());
                }
            }
        } catch (ApiException e) {
            // ✅ Retourner liste vide si erreur
            return pods;
        }
        return pods;
    }

    // ── Récupérer les logs d'un pod ───────────────────────
    public String getPodLogs(
            String namespace, String podName) {
        try {
            return coreV1Api.readNamespacedPodLog(
                    podName, namespace,
                    null, null, null, null,
                    null, null, null, 100, null
            );
        } catch (ApiException e) {
            return "Logs non disponibles : "
                    + e.getMessage();
        }
    }

    // ── Nom du premier pod d'une app ──────────────────────
    private String getPodName(
            String namespace, String appName) {
        List<String> pods = getPodsForApp(
                namespace, appName);
        return pods.isEmpty() ? "N/A" : pods.get(0);
    }

    // ── Créer un deployment Kubernetes ───────────────────
    public void createDeployment(String namespace,
                                 String appName,
                                 String dockerImage,
                                 int port) {
        try {
            V1Deployment deployment = new V1Deployment()
                    .metadata(new V1ObjectMeta()
                            .name(appName)
                            .namespace(namespace))
                    .spec(new V1DeploymentSpec()
                            .replicas(1)
                            .selector(new V1LabelSelector()
                                    .putMatchLabelsItem("app", appName))
                            .template(new V1PodTemplateSpec()
                                    .metadata(new V1ObjectMeta()
                                            .putLabelsItem("app", appName))
                                    .spec(new V1PodSpec()
                                            .addContainersItem(
                                                    new V1Container()
                                                            .name(appName)
                                                            .image(dockerImage)
                                                            .addPortsItem(
                                                                    new V1ContainerPort()
                                                                            .containerPort(port)
                                                            )
                                            )
                                    )
                            )
                    );

            appsV1Api.createNamespacedDeployment(
                    namespace, deployment,
                    null, null, null, null
            );

        } catch (ApiException e) {
            throw new RuntimeException(
                    "Erreur création deployment : "
                            + e.getMessage());
        }
    }


    // ── Provisionner MySQL pour une app utilisateur ───────
    public void provisionUserDatabase(String namespace,
                                      String appName) {
        // Vérifier si MySQL existe déjà
        try {
            coreV1Api.readNamespacedService(
                    "mysql-service", namespace, null);
            log.info("✅ MySQL déjà existant dans : {}", namespace);
            return; // déjà provisionné
        } catch (ApiException e) {
            if (e.getCode() != 404) return; // autre erreur → skip
        }

        try {
            // 1. Créer le Deployment MySQL
            V1Deployment mysql = new V1Deployment()
                    .metadata(new V1ObjectMeta()
                            .name("mysql-service")
                            .namespace(namespace))
                    .spec(new V1DeploymentSpec()
                            .replicas(1)
                            .selector(new V1LabelSelector()
                                    .putMatchLabelsItem("app", "mysql-service"))
                            .template(new V1PodTemplateSpec()
                                    .metadata(new V1ObjectMeta()
                                            .putLabelsItem("app", "mysql-service"))
                                    .spec(new V1PodSpec()
                                            .addContainersItem(new V1Container()
                                                    .name("mysql")
                                                    .image("mysql:8.0")
                                                    .args(List.of(
                                                            "--default-authentication-plugin=mysql_native_password"))
                                                    .addPortsItem(new V1ContainerPort()
                                                            .containerPort(3306))
                                                    .addEnvItem(new V1EnvVar()
                                                            .name("MYSQL_ROOT_PASSWORD")
                                                            .value("rootpassword"))
                                                    .addEnvItem(new V1EnvVar()
                                                            .name("MYSQL_DATABASE")
                                                            .value("appdb"))
                                                    .addEnvItem(new V1EnvVar()
                                                            .name("MYSQL_USER")
                                                            .value("appuser"))
                                                    .addEnvItem(new V1EnvVar()
                                                            .name("MYSQL_PASSWORD")
                                                            .value("apppassword"))
                                            )
                                    )
                            )
                    );

            appsV1Api.createNamespacedDeployment(
                    namespace, mysql, null, null, null, null);

            // 2. Créer le Service MySQL
            V1Service svc = new V1Service()
                    .metadata(new V1ObjectMeta()
                            .name("mysql-service")
                            .namespace(namespace))
                    .spec(new V1ServiceSpec()
                            .selector(Map.of("app", "mysql-service"))
                            .addPortsItem(new V1ServicePort()
                                    .port(3306)
                                    .targetPort(new IntOrString(3306)))
                    );

            coreV1Api.createNamespacedService(
                    namespace, svc, null, null, null, null);

            log.info("✅ MySQL provisionné dans : {}", namespace);

        } catch (ApiException e) {
            if (e.getCode() == 409) {
                log.info("MySQL déjà existant");
            } else {
                log.warn("⚠️ Impossible de provisionner MySQL : {}",
                        e.getMessage());
            }
        }
    }



    // ── Supprimer un deployment ───────────────────────────
    public void deleteDeployment(
            String namespace, String appName) {
        try {
            appsV1Api.deleteNamespacedDeployment(
                    appName, namespace,
                    null, null, null,
                    null, null, null
            );
        } catch (ApiException e) {
            // ✅ Ignorer si deployment n'existe pas
            if (e.getCode() != 404) {
                throw new RuntimeException(
                        "Erreur suppression deployment : "
                                + e.getMessage());
            }
        }
    }
}