package uk.gov.defra.trade.imports.auth.logging;

/** The keys of the MDC entries and key-value pairs a log line carries its context in. */
public final class LogFields {

  public static final String TENANT_ID = "tenant.id";
  public static final String TENANT_MESSAGE = "tenant.message";
  public static final String HTTP_REQUEST_METHOD = "http.request.method";
  public static final String HTTP_RESPONSE_STATUS_CODE = "http.response.status_code";
  public static final String URL_PATH = "url.path";
  public static final String URL_FULL = "url.full";
  public static final String SERVER_ADDRESS = "server.address";
  public static final String TRACE_ID = "trace.id";
  public static final String ERROR_TYPE = "error.type";
  public static final String ERROR_MESSAGE = "error.message";

  private LogFields() {}
}
