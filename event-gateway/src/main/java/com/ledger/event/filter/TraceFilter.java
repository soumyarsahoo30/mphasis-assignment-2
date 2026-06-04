package com.ledger.event.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

/**
 * Generates a traceId for every incoming request.
 * - If the client sends X-Trace-Id header, we reuse it (useful for tests).
 * - Adds traceId to MDC so every log line in this request contains it.
 * - Adds traceId to the response header so clients can correlate.
 */
@Component
public class TraceFilter  extends OncePerRequestFilter {

    public static final String TRACE_ID_HEADER = "X-Trace-Id";
    public static final String MDC_TRACE_KEY = "traceId";

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {

        String traceId = request.getHeader(TRACE_ID_HEADER);
        if (traceId == null || traceId.isBlank()) {
            traceId = UUID.randomUUID().toString();
        }

        // Put in MDC — this makes traceId appear in every log line for this request
        MDC.put(MDC_TRACE_KEY, traceId);
        // Echo back to client
        response.setHeader(TRACE_ID_HEADER, traceId);

        try {
            filterChain.doFilter(request, response);
        } finally {
            // Always clear MDC to avoid leaking into thread pool's next request
            MDC.clear();
        }
    }


}
