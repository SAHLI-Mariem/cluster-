package tn.esprit.stage.nextstep.services;

import io.kubernetes.client.openapi.ApiException;
import io.kubernetes.client.openapi.apis.CustomObjectsApi;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Service Knative — liaison avec le cluster :
 *
 * Ton cluster dispose de :
 *  - knative-serving  (activator, autoscaler, controller...)
 *  - knative-eventing (eventing-controller, eventing-webhook)
 *  - kafka            (my-cluster-kafka-pool-0/1/2, strimzi)
 *  - istio            (ingress/egress gateway)
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class KnativeService {

    private final CustomObjectsApi customObjectsApi;

    // ── API Groups ────────────────────────────────────────
    private static final String SERVING_GROUP   = "serving.knative.dev";
    private static final String SERVING_VERSION = "v1";
    private static final String SERVING_PLURAL  = "services";

    private static final String EVENTING_GROUP   = "eventing.knative.dev";
    private static final String EVENTING_VERSION = "v1";

    private static final String SOURCES_GROUP   = "sources.knative.dev";
    private static final String SOURCES_VERSION = "v1beta1";
    private static final String SOURCES_PLURAL  = "kafkasources";

    private static final String KAFKA_GROUP     = "kafka.strimzi.io";
    private static final String KAFKA_VERSION   = "v1beta2";
    // Namespace Kafka visible dans ta capture
    private static final String KAFKA_NS        = "kafka";

    // Bootstrap de ton cluster Kafka (my-cluster)
    private static final String KAFKA_BOOTSTRAP =
            "my-cluster-kafka-bootstrap.kafka.svc.cluster.local:9092";

    // ════════════════════════════════════════════════════
    //  KNATIVE SERVICE (Scale-to-zero)
    // ════════════════════════════════════════════════════

    public void createKnativeService(
            String namespace,
            String appName,
            String dockerImage,
            int port,
            String envVariables) {
        try {
            Map<String, Object> svc =
                    buildKnativeSpec(appName, dockerImage,
                            port, envVariables);

            customObjectsApi.createNamespacedCustomObject(
                    SERVING_GROUP, SERVING_VERSION,
                    namespace, SERVING_PLURAL,
                    svc, null, null, null);

            log.info("✅ Knative Service créé: {}/{}",
                    namespace, appName);

        } catch (ApiException e) {
            if (e.getCode() == 409) {
                updateKnativeService(namespace, appName,
                        dockerImage, port, envVariables);
            } else {
                log.error("❌ Knative create error: {} - {}",
                        e.getCode(), e.getResponseBody());
                throw new RuntimeException(
                        "Erreur création Knative: "
                                + e.getResponseBody());
            }
        }
    }

    public void updateKnativeService(
            String namespace, String appName,
            String dockerImage, int port,
            String envVariables) {
        try {
            // Récupérer l'objet existant
            Object existing = customObjectsApi.getNamespacedCustomObject(
                    SERVING_GROUP, SERVING_VERSION,
                    namespace, SERVING_PLURAL, appName);

            Map<String, Object> existingMap =
                    (Map<String, Object>) existing;
            Map<String, Object> existingMeta =
                    (Map<String, Object>) existingMap.get("metadata");

            // ✅ Récupérer UNIQUEMENT resourceVersion
            String rv = (String) existingMeta.get("resourceVersion");

            // Construire le nouvel objet
            Map<String, Object> svc =
                    buildKnativeSpec(appName, dockerImage, port, envVariables);

            // ✅ Récupérer les annotations existantes
            //    et supprimer celles qui sont immutables
            Map<String, Object> newMeta =
                    (Map<String, Object>) svc.get("metadata");
            newMeta.put("resourceVersion", rv);

            // ✅ Copier les annotations système existantes
            //    pour ne pas les écraser (creator, updater...)
            Map<String, Object> existingAnnotations =
                    (Map<String, Object>) existingMeta.getOrDefault(
                            "annotations", new HashMap<>());

            Map<String, Object> safeAnnotations = new HashMap<>(existingAnnotations);

            // ✅ Supprimer les annotations immutables
            //    avant de les remettre dans le nouvel objet
            List<String> immutableAnnotations = List.of(
                    "serving.knative.dev/creator",
                    "serving.knative.dev/lastModifier"
            );
            immutableAnnotations.forEach(safeAnnotations::remove);

            if (!safeAnnotations.isEmpty()) {
                newMeta.put("annotations", safeAnnotations);
            }

            customObjectsApi.replaceNamespacedCustomObject(
                    SERVING_GROUP, SERVING_VERSION,
                    namespace, SERVING_PLURAL,
                    appName, svc, null, null);

            log.info("✅ Knative Service mis à jour: {}/{}", namespace, appName);

        } catch (ApiException e) {
            throw new RuntimeException(
                    "Erreur update Knative: " + e.getResponseBody());
        }
    }

    public void deleteKnativeService(
            String namespace, String appName) {
        try {
            customObjectsApi.deleteNamespacedCustomObject(
                    SERVING_GROUP, SERVING_VERSION,
                    namespace, SERVING_PLURAL,
                    appName, null, null, null, null, null);
            log.info("✅ Knative Service supprimé: {}/{}",
                    namespace, appName);
        } catch (ApiException e) {
            if (e.getCode() != 404) {
                log.warn("Erreur delete Knative: {}",
                        e.getCode());
            }
        }
    }

    public String getKnativeServiceStatus(
            String namespace, String appName) {
        try {
            Object svcObj =
                    customObjectsApi.getNamespacedCustomObject(
                            SERVING_GROUP, SERVING_VERSION,
                            namespace, SERVING_PLURAL, appName);

            Map<String, Object> svc =
                    (Map<String, Object>) svcObj;
            Map<String, Object> status =
                    (Map<String, Object>) svc.get("status");

            if (status == null) return "PENDING";

            List<Map<String, Object>> conditions =
                    (List<Map<String, Object>>)
                            status.get("conditions");

            if (conditions != null) {
                for (var cond : conditions) {
                    if ("Ready".equals(cond.get("type"))) {
                        String ready =
                                (String) cond.get("status");
                        String reason =
                                (String) cond.get("reason");
                        if ("True".equals(ready))
                            return "RUNNING";
                        if ("False".equals(ready)) {
                            if (reason != null
                                    && (reason.contains("Error")
                                    || reason.contains("Fail")))
                                return "FAILED";
                            return "BUILDING";
                        }
                    }
                }
            }
            return "PENDING";

        } catch (ApiException e) {
            if (e.getCode() == 404) return "NOT_FOUND";
            return "FAILED";
        }
    }

    public String getKnativeServiceUrl(
            String namespace, String appName) {
        try {
            Object svcObj =
                    customObjectsApi.getNamespacedCustomObject(
                            SERVING_GROUP, SERVING_VERSION,
                            namespace, SERVING_PLURAL, appName);
            Map<String, Object> svc =
                    (Map<String, Object>) svcObj;
            Map<String, Object> status =
                    (Map<String, Object>) svc.get("status");
            return status != null
                    ? (String) status.get("url") : null;
        } catch (ApiException e) {
            return null;
        }
    }

    public List<Map<String, Object>> listKnativeServices(
            String namespace) {
        try {
            Object list =
                    customObjectsApi.listNamespacedCustomObject(
                            SERVING_GROUP,   // group
                            SERVING_VERSION, // version
                            namespace,       // namespace
                            SERVING_PLURAL,  // plural
                            null,  // pretty
                            null,  // allowWatchBookmarks
                            null,  // _continue
                            null,  // fieldSelector
                            null,  // labelSelector
                            null,  // limit
                            null,  // resourceVersion
                            null,  // resourceVersionMatch
                            null,  // sendInitialEvents
                            null   // watch

                    );
            Map<String, Object> listMap =
                    (Map<String, Object>) list;
            List<Map<String, Object>> items =
                    (List<Map<String, Object>>)
                            listMap.get("items");
            return items != null ? items : new ArrayList<>();
        } catch (ApiException e) {
            return new ArrayList<>();
        }
    }

    // ════════════════════════════════════════════════════
    //  KAFKA (Strimzi — my-cluster dans ton cluster)
    // ════════════════════════════════════════════════════

    public void createKafkaTopic(
            String topicName, int partitions) {
        try {
            customObjectsApi.createNamespacedCustomObject(
                    KAFKA_GROUP, KAFKA_VERSION,
                    KAFKA_NS, "kafkatopics",
                    buildKafkaTopic(topicName, partitions),
                    null, null, null);
            log.info("✅ Kafka Topic créé: {}", topicName);
        } catch (ApiException e) {
            if (e.getCode() != 409) {
                throw new RuntimeException(
                        "Erreur création KafkaTopic: "
                                + e.getResponseBody());
            }
        }
    }

    public void createKafkaSource(
            String namespace,
            String appName,
            String topicName) {
        try {
            customObjectsApi.createNamespacedCustomObject(
                    SOURCES_GROUP, SOURCES_VERSION,
                    namespace, SOURCES_PLURAL,
                    buildKafkaSource(
                            appName, topicName, namespace),
                    null, null, null);
            log.info("✅ KafkaSource créé: {}-source",
                    appName);
        } catch (ApiException e) {
            if (e.getCode() != 409) {
                throw new RuntimeException(
                        "Erreur création KafkaSource: "
                                + e.getResponseBody());
            }
        }
    }

    public void deleteKafkaSource(
            String namespace, String appName) {
        try {
            customObjectsApi.deleteNamespacedCustomObject(
                    SOURCES_GROUP, SOURCES_VERSION,
                    namespace, SOURCES_PLURAL,
                    appName + "-kafka-source",
                    null, null, null, null, null);
        } catch (ApiException e) {
            if (e.getCode() != 404)
                log.warn("Erreur delete KafkaSource: {}",
                        e.getCode());
        }
    }

    // ════════════════════════════════════════════════════
    //  BUILDERS
    // ════════════════════════════════════════════════════

    private Map<String, Object> buildKnativeSpec(
            String appName, String dockerImage,
            int port, String envVariables) {

        // Variables d'environnement
        List<Map<String, Object>> envList = new ArrayList<>();
        if (envVariables != null
                && !envVariables.isBlank()) {
            for (String env : envVariables.split(",")) {
                String[] p = env.trim().split("=", 2);
                if (p.length == 2)
                    envList.add(Map.of(
                            "name",  p[0].trim(),
                            "value", p[1].trim()));
            }
        }

        // Container
        Map<String, Object> container = new HashMap<>();
        container.put("image", dockerImage);
        container.put("ports",
                List.of(Map.of("containerPort", port)));
        container.put("resources", Map.of(
                "limits",   Map.of("cpu","500m","memory","512Mi"),
                "requests", Map.of("cpu","100m","memory","128Mi")
        ));
        if (!envList.isEmpty())
            container.put("env", envList);

        // ✅ Scale-to-zero (comme Azure Container Apps)
        // Compatible avec knative-serving de ton cluster
        Map<String, String> annotations = Map.of(
                "autoscaling.knative.dev/minScale",    "0",
                "autoscaling.knative.dev/maxScale",    "10",
                "autoscaling.knative.dev/target",      "100",
                "autoscaling.knative.dev/metric",
                "concurrency"
        );

        Map<String, Object> template = new HashMap<>();
        template.put("metadata",
                Map.of("annotations", annotations));
        template.put("spec", Map.of(
                "containers",          List.of(container),
                "timeoutSeconds",      300,
                "containerConcurrency", 100
        ));

        Map<String, Object> metadata = new HashMap<>();
        metadata.put("name", appName);

        Map<String, Object> svc = new HashMap<>();
        svc.put("apiVersion", "serving.knative.dev/v1");
        svc.put("kind",       "Service");
        svc.put("metadata",   metadata);
        svc.put("spec",       Map.of("template", template));

        return svc;
    }

    private Map<String, Object> buildKafkaTopic(
            String topicName, int partitions) {
        return Map.of(
                "apiVersion", "kafka.strimzi.io/v1beta2",
                "kind",       "KafkaTopic",
                "metadata",   Map.of(
                        "name",   topicName,
                        // ✅ Lié à my-cluster (visible dans ta capture)
                        "labels", Map.of(
                                "strimzi.io/cluster", "my-cluster")
                ),
                "spec", Map.of(
                        "partitions", partitions,
                        "replicas",   1,
                        "config", Map.of(
                                "retention.ms",   "86400000",
                                "cleanup.policy", "delete"
                        )
                )
        );
    }

    private Map<String, Object> buildKafkaSource(
            String appName, String topicName,
            String namespace) {
        return Map.of(
                "apiVersion",
                "sources.knative.dev/v1beta1",
                "kind",     "KafkaSource",
                "metadata", Map.of(
                        "name", appName + "-kafka-source"),
                "spec", Map.of(
                        // ✅ Bootstrap de my-cluster
                        "bootstrapServers", KAFKA_BOOTSTRAP,
                        "topics",           List.of(topicName),
                        "sink", Map.of(
                                "ref", Map.of(
                                        "apiVersion",
                                        "serving.knative.dev/v1",
                                        "kind",      "Service",
                                        "name",      appName,
                                        "namespace", namespace
                                )
                        )
                )
        );
    }
}