package uk.gov.defra.trade.imports.auth.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.yaml.snakeyaml.Yaml;

/** The service's API matches its saved description, {@code docs/openapi/api-contract.locked.yaml}. */
class ApiContractIT extends IntegrationBase {

  private static final Path LOCKED_CONTRACT = Path.of("docs/openapi/api-contract.locked.yaml");

  @Autowired private ObjectMapper objectMapper;

  private static Map<String, Object> lockedContract() throws IOException {
    return new Yaml().load(Files.readString(LOCKED_CONTRACT));
  }

  @SuppressWarnings("unchecked")
  private Map<String, Object> liveApiDocs() throws Exception {
    String json =
        mockMvc
            .perform(get("/v3/api-docs"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return objectMapper.readValue(json, Map.class);
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> mapAt(Map<String, Object> root, String... keys) {
    Map<String, Object> current = root;
    for (String key : keys) {
      current = (Map<String, Object>) current.get(key);
      assertThat(current).as("%s in %s", key, String.join(".", keys)).isNotNull();
    }
    return current;
  }

  @SuppressWarnings("unchecked")
  private static Map<String, String> operationIdsByPathAndMethod(Map<String, Object> doc) {
    Map<String, String> operationIds = new TreeMap<>();
    mapAt(doc, "paths")
        .forEach(
            (path, operations) ->
                ((Map<String, Object>) operations)
                    .forEach(
                        (method, operation) ->
                            operationIds.put(
                                method + " " + path,
                                (String) ((Map<String, Object>) operation).get("operationId"))));
    return operationIds;
  }

  @Test
  void liveApiDocsHaveTheLockedPathsMethodsAndOperationIds() throws Exception {
    assertThat(operationIdsByPathAndMethod(liveApiDocs()))
        .isEqualTo(operationIdsByPathAndMethod(lockedContract()));
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "BeginSignInRequest",
        "BeginSignInResponse",
        "CompleteSignInRequest",
        "CompleteSignInResponse"
      })
  void liveApiDocsHaveTheLockedPropertyNames(String schema) throws Exception {
    Set<String> live =
        new TreeSet<>(mapAt(liveApiDocs(), "components", "schemas", schema, "properties").keySet());
    Set<String> locked =
        new TreeSet<>(
            mapAt(lockedContract(), "components", "schemas", schema, "properties").keySet());

    assertThat(live).isEqualTo(locked);
  }

  @Test
  void aRefusalIsAProblemCarryingItsCodeAndTheTraceId() throws Exception {
    mockMvc
        .perform(
            post("/sign-ins/completions")
                .header("x-cdp-request-id", "trace-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"state\":\"no-such-state\",\"code\":\"code-1\"}"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.type").exists())
        .andExpect(jsonPath("$.title").exists())
        .andExpect(jsonPath("$.status").value(404))
        .andExpect(jsonPath("$.code").value("sign-in-unknown"))
        .andExpect(jsonPath("$.traceId").value("trace-1"));
  }
}
