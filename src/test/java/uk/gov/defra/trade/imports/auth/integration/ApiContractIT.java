package uk.gov.defra.trade.imports.auth.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.yaml.snakeyaml.Yaml;

class ApiContractIT extends IntegrationBase {

  private static final Path LOCKED_CONTRACT = Path.of("docs/openapi/api-contract.locked.yaml");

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
  private static <T> Map<String, T> byPathAndMethod(
      Map<String, Object> doc, Function<Map<String, Object>, T> valueOfOperation) {
    Map<String, T> values = new TreeMap<>();
    mapAt(doc, "paths")
        .forEach(
            (path, operations) ->
                ((Map<String, Object>) operations)
                    .forEach(
                        (method, operation) ->
                            values.put(
                                method + " " + path,
                                valueOfOperation.apply((Map<String, Object>) operation))));
    return values;
  }

  @SuppressWarnings("unchecked")
  private static Set<String> tagNamesOf(Map<String, Object> doc) {
    Set<String> names = new TreeSet<>();
    List<Map<String, Object>> tags = (List<Map<String, Object>>) doc.get("tags");
    if (tags != null) {
      tags.forEach(tag -> names.add((String) tag.get("name")));
    }
    return names;
  }

  @SuppressWarnings("unchecked")
  private static Set<String> requiredOf(Map<String, Object> doc, String schema) {
    List<String> required =
        (List<String>) mapAt(doc, "components", "schemas", schema).get("required");
    return required == null ? Set.of() : new TreeSet<>(required);
  }

  @Test
  void liveApiDocs_shouldHaveTheLockedPathsMethodsAndOperationIds() throws Exception {
    Function<Map<String, Object>, Object> operationId = operation -> operation.get("operationId");

    assertThat(byPathAndMethod(liveApiDocs(), operationId))
        .isEqualTo(byPathAndMethod(lockedContract(), operationId));
  }

  @Test
  void liveApiDocs_shouldHaveTheLockedTags() throws Exception {
    Function<Map<String, Object>, Object> tags = operation -> operation.get("tags");
    Map<String, Object> live = liveApiDocs();
    Map<String, Object> locked = lockedContract();

    assertThat(tagNamesOf(live)).isEqualTo(tagNamesOf(locked));
    assertThat(byPathAndMethod(live, tags)).isEqualTo(byPathAndMethod(locked, tags));
  }

  @Test
  @SuppressWarnings("unchecked")
  void liveApiDocs_shouldHaveTheLockedResponseCodes() throws Exception {
    Function<Map<String, Object>, Set<String>> responseCodes =
        operation -> new TreeSet<>(((Map<String, Object>) operation.get("responses")).keySet());

    assertThat(byPathAndMethod(liveApiDocs(), responseCodes))
        .isEqualTo(byPathAndMethod(lockedContract(), responseCodes));
  }

  @SuppressWarnings("unchecked")
  private static Set<String> headerParametersAndWhetherRequiredOf(Map<String, Object> operation) {
    List<Map<String, Object>> parameters =
        (List<Map<String, Object>>) operation.getOrDefault("parameters", List.of());
    Set<String> labels = new TreeSet<>();
    parameters.stream()
        .filter(parameter -> "header".equals(parameter.get("in")))
        .forEach(parameter -> labels.add(headerParameterLabelOf(parameter)));
    return labels;
  }

  private static String headerParameterLabelOf(Map<String, Object> parameter) {
    String requirement = Boolean.TRUE.equals(parameter.get("required")) ? "required" : "optional";
    return parameter.get("name") + " " + requirement;
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> errorResponseSchemasOf(Map<String, Object> operation) {
    Map<String, Object> schemas = new TreeMap<>();
    ((Map<String, Object>) operation.get("responses"))
        .forEach(
            (status, response) -> {
              if (status.startsWith("4") || status.startsWith("5")) {
                schemas.putAll(schemasOfResponse(status, (Map<String, Object>) response));
              }
            });
    return schemas;
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> schemasOfResponse(String status, Map<String, Object> response) {
    Map<String, Object> schemas = new TreeMap<>();
    ((Map<String, Object>) response.get("content"))
        .forEach(
            (mediaType, media) ->
                schemas.put(
                    status + " " + mediaType,
                    mapAt((Map<String, Object>) media, "schema").get("$ref")));
    return schemas;
  }

  @Test
  void liveApiDocs_shouldHaveTheLockedHeaderParametersAndWhetherEachIsRequired() throws Exception {
    assertThat(byPathAndMethod(liveApiDocs(), ApiContractIT::headerParametersAndWhetherRequiredOf))
        .isEqualTo(
            byPathAndMethod(lockedContract(), ApiContractIT::headerParametersAndWhetherRequiredOf));
  }

  @Test
  void liveApiDocs_shouldDescribeEachErrorResponseWithTheLockedSchema() throws Exception {
    assertThat(byPathAndMethod(liveApiDocs(), ApiContractIT::errorResponseSchemasOf))
        .isEqualTo(byPathAndMethod(lockedContract(), ApiContractIT::errorResponseSchemasOf));
  }

  @Test
  @SuppressWarnings("unchecked")
  void liveApiDocs_shouldHaveTheLockedRefusalCodes() throws Exception {
    Function<Map<String, Object>, Set<String>> codes =
        doc ->
            new TreeSet<>(
                (List<String>)
                    mapAt(doc, "components", "schemas", "Problem", "properties", "code")
                        .get("enum"));

    assertThat(codes.apply(liveApiDocs())).isEqualTo(codes.apply(lockedContract()));
  }

  static Stream<String> lockedSchemaNames() {
    return Stream.of(
        "BeginSignInRequest",
        "BeginSignInResponse",
        "CompleteSignInRequest",
        "CompleteSignInResponse",
        "SessionCheckResponse",
        "Problem");
  }

  @ParameterizedTest
  @MethodSource("lockedSchemaNames")
  void liveApiDocs_shouldHaveTheLockedPropertyNames(String schema) throws Exception {
    Set<String> live =
        new TreeSet<>(mapAt(liveApiDocs(), "components", "schemas", schema, "properties").keySet());
    Set<String> locked =
        new TreeSet<>(
            mapAt(lockedContract(), "components", "schemas", schema, "properties").keySet());

    assertThat(live).isEqualTo(locked);
  }

  @ParameterizedTest
  @MethodSource("lockedSchemaNames")
  void liveApiDocs_shouldHaveTheLockedRequiredProperties(String schema) throws Exception {
    assertThat(requiredOf(liveApiDocs(), schema)).isEqualTo(requiredOf(lockedContract(), schema));
  }
}
