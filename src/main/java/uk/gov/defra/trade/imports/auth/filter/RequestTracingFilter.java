package uk.gov.defra.trade.imports.auth.filter;

import static uk.gov.defra.trade.imports.auth.logging.LogFields.HTTP_REQUEST_METHOD;
import static uk.gov.defra.trade.imports.auth.logging.LogFields.HTTP_RESPONSE_STATUS_CODE;
import static uk.gov.defra.trade.imports.auth.logging.LogFields.TRACE_ID;
import static uk.gov.defra.trade.imports.auth.logging.LogFields.URL_FULL;

import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Servlet filter that populates MDC (Mapped Diagnostic Context) with request tracing information
 * for ECS (Elastic Common Schema) structured logging.
 *
 * Runs at HIGHEST_PRECEDENCE to ensure MDC is populated before any other filters or interceptors.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestTracingFilter implements Filter {

    

    @Value("${cdp.tracing.header-name}")
    private String header;
    
    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {

        if (!(request instanceof HttpServletRequest httpRequest)) {
            chain.doFilter(request, response);
            return;
        }

        try {
            // Extract trace ID from CDP request header (leave empty if not present)
            String traceId = httpRequest.getHeader(header);
            if (traceId != null && !traceId.isBlank()) {
                MDC.put(TRACE_ID, traceId);
            }

            // Populate request metadata
            MDC.put(HTTP_REQUEST_METHOD, httpRequest.getMethod());
            MDC.put(URL_FULL, httpRequest.getRequestURL().toString());

            // Execute filter chain
            chain.doFilter(request, response);

            // Capture response status after chain completes
            if (response instanceof HttpServletResponse httpResponse) {
                MDC.put(HTTP_RESPONSE_STATUS_CODE, String.valueOf(httpResponse.getStatus()));
            }

        } finally {
            // Critical: Clear MDC to prevent data leakage across requests in thread pool
            MDC.clear();
        }
    }
}
