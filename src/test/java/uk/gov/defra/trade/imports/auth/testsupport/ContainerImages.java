package uk.gov.defra.trade.imports.auth.testsupport;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.mockserver.client.MockServerClient;
import org.testcontainers.utility.DockerImageName;

public final class ContainerImages {

  private static final String FROM = "FROM ";

  private ContainerImages() {
  }

  /**
   * The image named on the one {@code FROM} line of
   * {@code src/test/resources/containers/<imageName>.Dockerfile}.
   */
  public static DockerImageName named(String imageName) {
    String resource = "/containers/" + imageName + ".Dockerfile";
    List<String> fromLines = dockerfileLines(resource).stream()
        .map(String::strip)
        .filter(line -> line.startsWith(FROM))
        .toList();
    if (fromLines.size() != 1) {
      throw new IllegalStateException("Expected one FROM line in " + resource);
    }
    return DockerImageName.parse(fromLines.getFirst().substring(FROM.length()).strip());
  }

  /**
   * The MockServer image of the release the declared {@code mockserver-client-java} is from, so
   * the client and the server it talks to are always one release.
   */
  public static DockerImageName mockServerOfClientRelease() {
    String clientRelease = MockServerClient.class.getPackage().getImplementationVersion();
    if (clientRelease == null) {
      throw new IllegalStateException("mockserver-client-java names no release in its manifest");
    }
    return DockerImageName.parse("mockserver/mockserver").withTag("mockserver-" + clientRelease);
  }

  private static List<String> dockerfileLines(String resource) {
    try (InputStream in = ContainerImages.class.getResourceAsStream(resource)) {
      if (in == null) {
        throw new IllegalArgumentException("No container image file: " + resource);
      }
      return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
