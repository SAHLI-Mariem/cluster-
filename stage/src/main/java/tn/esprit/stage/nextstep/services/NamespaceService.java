package tn.esprit.stage.nextstep.services;

import io.kubernetes.client.openapi.ApiException;
import io.kubernetes.client.openapi.apis.CoreV1Api;
import io.kubernetes.client.openapi.models.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Map;

/**
 * Gère la création et suppression des namespaces
 * Kubernetes dédiés à chaque utilisateur.
 * Pattern : dev-{username}
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NamespaceService {

    private final CoreV1Api coreV1Api;

    // ── Créer le namespace d'un user ──────────────────────
    public void provisionNamespace(String namespace) {
        try {
            // Vérifier si déjà existant
            coreV1Api.readNamespace(namespace, null);
            log.info("ℹ️ Namespace existe déjà : {}",
                    namespace);

        } catch (ApiException e) {
            if (e.getCode() == 404) {
                // Créer le namespace
                createNamespace(namespace);
            } else {
                throw new RuntimeException(
                        "Erreur vérification namespace : "
                                + e.getMessage());
            }
        }
    }

    private void createNamespace(String namespace) {
        try {
            V1Namespace ns = new V1Namespace()
                    .metadata(new V1ObjectMeta()
                            .name(namespace)
                            .labels(Map.of(
                                    "managed-by", "nextstep",
                                    "knative-serving", "enabled"
                            ))
                    );

            coreV1Api.createNamespace(
                    ns, null, null, null, null);

            log.info("✅ Namespace créé : {}", namespace);

        } catch (ApiException e) {
            throw new RuntimeException(
                    "Erreur création namespace : "
                            + e.getMessage());
        }
    }

    // ── Supprimer le namespace d'un user ─────────────────
    public void deleteNamespace(String namespace) {
        try {
            coreV1Api.deleteNamespace(
                    namespace, null, null,
                    null, null, null, null);
            log.info("✅ Namespace supprimé : {}",
                    namespace);
        } catch (ApiException e) {
            if (e.getCode() != 404) {
                log.warn("Erreur suppression namespace : {}",
                        e.getMessage());
            }
        }
    }

    // ── Vérifier si le namespace existe ──────────────────
    public boolean namespaceExists(String namespace) {
        try {
            coreV1Api.readNamespace(namespace, null);
            return true;
        } catch (ApiException e) {
            return false;
        }
    }
}