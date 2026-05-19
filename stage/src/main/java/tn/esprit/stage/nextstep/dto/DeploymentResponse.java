package tn.esprit.stage.nextstep.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@AllArgsConstructor
@Builder
public class DeploymentResponse {
    private String id;
    private String appName;
    private String status;
    private String deployedUrl;
    private String logs;
    private String podName;
    private LocalDateTime startedAt;
    private LocalDateTime finishedAt;
}