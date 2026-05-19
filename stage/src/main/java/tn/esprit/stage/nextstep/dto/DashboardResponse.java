package tn.esprit.stage.nextstep.dto;


import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;

@Data
    @AllArgsConstructor
    @Builder
    public class DashboardResponse {
        private long totalUsers;
        private long totalApps;
        private long totalDeployments;
        private long successDeployments;
        private long failedDeployments;
        private long runningDeployments;
    }

