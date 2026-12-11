package uk.gov.defra.trade.imports.auth.exceptions;

import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponses;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Describes every error answer in the API description as a {@link Problem}. */
@Configuration
public class ProblemResponses {

  @Bean
  OpenApiCustomizer describeErrorAnswersAsProblems() {
    return openApi -> {
      addProblemSchema(openApi);
      openApi.getPaths().values().stream()
          .flatMap(path -> path.readOperations().stream())
          .forEach(operation -> describeErrorAnswers(operation.getResponses()));
    };
  }

  private static void addProblemSchema(OpenAPI openApi) {
    ModelConverters.getInstance().read(Problem.class).forEach(openApi.getComponents()::addSchemas);
  }

  private static void describeErrorAnswers(ApiResponses responses) {
    responses.forEach(
        (status, response) -> {
          if (status.startsWith("4") || status.startsWith("5")) {
            response.setContent(problemContent());
          }
        });
  }

  private static Content problemContent() {
    return new Content()
        .addMediaType(
            org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            new MediaType().schema(new Schema<>().$ref("#/components/schemas/Problem")));
  }
}
