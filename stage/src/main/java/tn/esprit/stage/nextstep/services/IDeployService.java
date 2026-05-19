package tn.esprit.stage.nextstep.services;

import tn.esprit.stage.nextstep.dto.DeploymentResponse;

import java.util.List;

public interface IDeployService {

    List<DeploymentResponse> getMyDeployments(Long appId, String keycloakId);

    List<DeploymentResponse> getAllDeployments();
    List<DeploymentResponse> getDeploymentsByStatus(String status);

}
