package uk.gov.defra.trade.imports.auth.configuration;

import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestTemplate;
import uk.gov.defra.trade.imports.auth.interceptor.TraceIdPropagationInterceptor;

/**
 * Builds the outbound HTTP clients on one JDK {@link HttpClient} that goes through the outbound
 * proxy, with a 10-second connect timeout, a 30-second read timeout and trace propagation.
 */
@Configuration
public class RestClientConfig {

  private final ClientHttpRequestFactory requestFactory;
  private final TraceIdPropagationInterceptor traceIdInterceptor;

  public RestClientConfig(
      TraceIdPropagationInterceptor traceIdInterceptor, ProxyConfig proxyConfig) {
    HttpClient httpClient = HttpClient.newBuilder()
        .proxy(proxyConfig.proxySelector())
        .connectTimeout(Duration.ofSeconds(10))
        .build();
    JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
    factory.setReadTimeout(Duration.ofSeconds(30));
    this.requestFactory = factory;
    this.traceIdInterceptor = traceIdInterceptor;
  }

  /** A RestClient.Builder on the proxied JDK client, with the trace-id interceptor. */
  @Bean
  public RestClient.Builder restClientBuilder() {
    return RestClient.builder()
        .requestFactory(requestFactory)
        .requestInterceptor(traceIdInterceptor);
  }

  /** A RestClient built from {@link #restClientBuilder()}. */
  @Bean
  public RestClient restClient(RestClient.Builder builder) {
    return builder.build();
  }

  /** A RestTemplateBuilder on the proxied JDK client, with the trace-id interceptor. */
  @Bean
  public RestTemplateBuilder restTemplateBuilder() {
    return new RestTemplateBuilder()
        .requestFactory(() -> requestFactory)
        .interceptors(traceIdInterceptor);
  }

  /** A RestTemplate built from {@link #restTemplateBuilder()}. */
  @Bean
  public RestTemplate restTemplate(RestTemplateBuilder builder) {
    return builder.build();
  }
}
