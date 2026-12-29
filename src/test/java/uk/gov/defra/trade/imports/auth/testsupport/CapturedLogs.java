package uk.gov.defra.trade.imports.auth.testsupport;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import org.slf4j.LoggerFactory;
import uk.gov.defra.trade.imports.auth.logging.EcsEventEncoder;

public final class CapturedLogs {

  private static final ObjectMapper JSON = new ObjectMapper();

  private CapturedLogs() {}

  @FunctionalInterface
  public interface ThrowingRunnable {
    void run() throws Exception;
  }

  public static List<ILoggingEvent> loggedBy(Class<?> loggerOwner, ThrowingRunnable action) {
    Logger logger = (Logger) LoggerFactory.getLogger(loggerOwner);
    ListAppender<ILoggingEvent> appender =
        new ListAppender<>() {
          @Override
          protected void append(ILoggingEvent event) {
            event.prepareForDeferredProcessing();
            super.append(event);
          }
        };
    appender.start();
    logger.addAppender(appender);
    try {
      action.run();
    } catch (RuntimeException e) {
      throw e;
    } catch (Exception e) {
      throw new IllegalStateException(e);
    } finally {
      logger.detachAppender(appender);
    }
    return appender.list;
  }

  public static EcsEventEncoder startedEcsEncoder() {
    EcsEventEncoder encoder = new EcsEventEncoder();
    encoder.setContext(new LoggerContext());
    encoder.setServiceName("trade-imports-auth");
    encoder.start();
    return encoder;
  }

  public static JsonNode encodedBy(EcsEventEncoder encoder, ILoggingEvent event) {
    try {
      return JSON.readTree(encoder.encode(event));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
