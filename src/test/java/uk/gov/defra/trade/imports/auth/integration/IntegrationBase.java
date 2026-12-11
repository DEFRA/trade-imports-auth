package uk.gov.defra.trade.imports.auth.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.testcontainers.utility.DockerImageName.parse;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.AfterEach;
import org.mockserver.client.MockServerClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.lifecycle.Startables;
import org.testcontainers.mockserver.MockServerContainer;
import org.testcontainers.mongodb.MongoDBContainer;
import org.testcontainers.utility.DockerImageName;

@Slf4j
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@ActiveProfiles("integration-test")
abstract class IntegrationBase {

  @Autowired protected MockMvc mockMvc;

  @Autowired protected ObjectMapper objectMapper;

  private MockServerClient mockServerClient;

  static final MockServerContainer MOCK_SERVER_CONTAINER = new MockServerContainer(
      parse("mockserver/mockserver").withTag(
          "mockserver-" + MockServerClient.class.getPackage().getImplementationVersion()));

  static MongoDBContainer MONGO_CONTAINER = new MongoDBContainer(
      DockerImageName.parse("mongo:7.0")).withExposedPorts(27017);

  static {
    Startables.deepStart(
        MONGO_CONTAINER, MOCK_SERVER_CONTAINER
    ).join();
  }

  @DynamicPropertySource
  static void setProperties(DynamicPropertyRegistry registry) {
    registry.add("idm.discovery-url",
        () -> MOCK_SERVER_CONTAINER.getEndpoint() + IdmStub.DISCOVERY_PATH);
    registry.add("idm.client-id", () -> IdmStub.CLIENT_ID);
    registry.add("idm.client-secret", () -> IdmStub.CLIENT_SECRET);
    registry.add("spring.data.mongodb.uri", MONGO_CONTAINER::getReplicaSetUrl);
    registry.add("spring.data.mongodb.ssl.enabled", () -> "false");
  }

  MockServerClient usingStub() {
    if (mockServerClient == null) {
      mockServerClient = new MockServerClient(MOCK_SERVER_CONTAINER.getHost(),
          MOCK_SERVER_CONTAINER.getServerPort());
      log.info(
          "You should be able to find the dashboard here : http://{}:{}/mockserver/dashboard",
          MOCK_SERVER_CONTAINER.getHost(), MOCK_SERVER_CONTAINER.getServerPort());
    }
    return mockServerClient;
  }

  JsonNode beginSignIn(String body) throws Exception {
    String answer =
        mockMvc
            .perform(post("/sign-ins").contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return objectMapper.readTree(answer);
  }

  @AfterEach
  void tearDown() {
    usingStub().reset();
  }

}
