package tn.esprit.stage.nextstep.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@AllArgsConstructor
@Builder
public class AppResponse {
    private String id;
    private String name;
    private String dockerImage;
    private String description;
   // private String branch;
    private String port;
    private String type;
    private String ownerEmail;      // ← utile pour l'admin
    private LocalDateTime createdAt;
    private String lastDeployStatus; // ← dernier statut de déploiement
    private String deployedUrl;      // ← AJOUTER url du pod K8s
    private String podName;          // ← AJOUTER nom du pod


    //////
    private String        kafkaTopic;
    private boolean       eventDriven;
    private String        knativeUrl;
}