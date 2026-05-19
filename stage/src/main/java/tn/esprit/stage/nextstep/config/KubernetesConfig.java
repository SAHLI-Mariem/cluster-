package tn.esprit.stage.nextstep.config;

import io.kubernetes.client.openapi.ApiClient;
import io.kubernetes.client.openapi.apis.AppsV1Api;
import io.kubernetes.client.openapi.apis.CoreV1Api;
import io.kubernetes.client.openapi.apis.CustomObjectsApi;
import io.kubernetes.client.util.Config;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;

@Configuration
public class KubernetesConfig {

    @Value("${kubernetes.master-url}")
    private String masterUrl;

    @Value("${kubernetes.token}")
    private String token;

    @Bean
    public ApiClient apiClient() throws IOException {
        ApiClient client = Config.fromToken(
                masterUrl, token, false);


        ///////
        client.setConnectTimeout(30_000);
        client.setReadTimeout(60_000);
        io.kubernetes.client.openapi.Configuration
                .setDefaultApiClient(client);
        return client;
    }

    @Bean
    public CoreV1Api coreV1Api(ApiClient apiClient) {
        return new CoreV1Api(apiClient);
    }

    @Bean
    public AppsV1Api appsV1Api(ApiClient apiClient) {
        return new AppsV1Api(apiClient);
    }

///////
    // pour gerer les crd custom resources (les ressources personnlalisé ex : knative service , kafkatopic , eventing ....)
@Bean
public CustomObjectsApi customObjectsApi(
        ApiClient client) {
    return new CustomObjectsApi(client);
}


}