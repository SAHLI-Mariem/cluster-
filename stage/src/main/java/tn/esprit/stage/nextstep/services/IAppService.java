package tn.esprit.stage.nextstep.services;

import tn.esprit.stage.nextstep.dto.AppRequest;
import tn.esprit.stage.nextstep.dto.AppResponse;
import tn.esprit.stage.nextstep.dto.DeploymentResponse ;

import java.util.List;

public interface IAppService {
    AppResponse createApp(AppRequest request, String keycloakId);
    List<AppResponse> getMyApps(String keycloakId);
    AppResponse getApp(Long appId, String userEmail);
    AppResponse updateApp(Long appId, AppRequest request, String keycloakId);

    void deleteApp(Long appId, String keycloakId);
    DeploymentResponse deployApp(Long appId, String keycloakId);

    void undeployApp(Long appId, String keycloakId);
    List<DeploymentResponse> getAppDeployments(Long appId, String keycloakId);

    List<AppResponse> getAllApps();
    AppResponse getAppByAdmin(Long appId);
    void deleteAppByAdmin(Long appId);

}
