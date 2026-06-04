package com.ledger.event;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ledger.event.dto.EventRequest;
import com.ledger.event.service.AccountServiceClient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class EventGatewayTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    // Mock AccountServiceClient so tests don't need Account Service running
    @MockitoBean
    private AccountServiceClient accountServiceClient;

    // -------------------------------------------------------------------------
    // Helper
    // -------------------------------------------------------------------------

    private EventRequest buildRequest(String eventId, String accountId, String type,
                                      double amount, String timestamp) {
        EventRequest req = new EventRequest();
        req.setEventId(eventId);
        req.setAccountId(accountId);
        req.setType(type);
        req.setAmount(BigDecimal.valueOf(amount));
        req.setCurrency("USD");
        req.setEventTimestamp(timestamp);
        return req;
    }

    private void postEvent(EventRequest req) throws Exception {
        mockMvc.perform(post("/events")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)));
    }

    // -------------------------------------------------------------------------
    // Health check
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("GET /health returns 200 with status UP")
    void health_returnsUp() throws Exception {
        mockMvc.perform(get("/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.service").value("event-gateway"));
    }

    // -------------------------------------------------------------------------
    // Idempotency
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("First submission returns 201 Created")
    void firstSubmission_returns201() throws Exception {
        EventRequest req = buildRequest("idem-evt-101", "idem-acct-101", "CREDIT", 100.0, "2026-05-15T10:00:00Z");

        mockMvc.perform(post("/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.eventId").value("idem-evt-101"));
    }

    @Test
    @DisplayName("Duplicate submission returns 200 OK with the original event")
    void duplicateSubmission_returns200() throws Exception {
        EventRequest req = buildRequest("idem-evt-102", "idem-acct-102", "CREDIT", 100.0, "2026-05-15T10:00:00Z");

        postEvent(req);

        mockMvc.perform(post("/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eventId").value("idem-evt-102"))
                .andExpect(jsonPath("$.amount").value(100.0));
    }

    @Test
    @DisplayName("Account Service is called only once for duplicate submissions")
    void duplicateSubmission_accountServiceCalledOnlyOnce() throws Exception {
        EventRequest req = buildRequest("idem-evt-103", "idem-acct-103", "CREDIT", 100.0, "2026-05-15T10:00:00Z");

        postEvent(req);
        postEvent(req);
        postEvent(req);

        // Account Service should only be called once — on the first save
        verify(accountServiceClient, times(1))
                .applyTransaction(anyString(), eq("idem-evt-103"), anyString(), any(), anyString());
    }

    // -------------------------------------------------------------------------
    // Out-of-order arrival
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("Events are returned sorted by eventTimestamp regardless of arrival order")
    void getEventsByAccount_sortedByEventTimestamp() throws Exception {
        postEvent(buildRequest("sort-evt-103", "sort-acct-101", "CREDIT", 30.0, "2026-05-15T12:00:00Z"));
        postEvent(buildRequest("sort-evt-101", "sort-acct-101", "CREDIT", 10.0, "2026-05-15T10:00:00Z"));
        postEvent(buildRequest("sort-evt-102", "sort-acct-101", "CREDIT", 20.0, "2026-05-15T11:00:00Z"));

        mockMvc.perform(get("/events").param("account", "sort-acct-101"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[0].eventId").value("sort-evt-101"))
                .andExpect(jsonPath("$[1].eventId").value("sort-evt-102"))
                .andExpect(jsonPath("$[2].eventId").value("sort-evt-103"));
    }

    // -------------------------------------------------------------------------
    // Input validation
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("Missing eventId returns 400 with field error")
    void validation_missingEventId() throws Exception {
        EventRequest req = buildRequest(null, "val-acct-101", "CREDIT", 100.0, "2026-05-15T10:00:00Z");

        mockMvc.perform(post("/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details.eventId").value("eventId is required"));
    }

    @Test
    @DisplayName("Missing accountId returns 400 with field error")
    void validation_missingAccountId() throws Exception {
        EventRequest req = buildRequest("val-evt-101", null, "CREDIT", 100.0, "2026-05-15T10:00:00Z");

        mockMvc.perform(post("/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details.accountId").value("accountId is required"));
    }

    @Test
    @DisplayName("Invalid type returns 400 with field error")
    void validation_invalidType() throws Exception {
        EventRequest req = buildRequest("val-evt-102", "val-acct-102", "TRANSFER", 100.0, "2026-05-15T10:00:00Z");

        mockMvc.perform(post("/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details.type").value("type must be either CREDIT or DEBIT"));
    }

    @Test
    @DisplayName("Zero amount returns 400 with field error")
    void validation_zeroAmount() throws Exception {
        EventRequest req = buildRequest("val-evt-103", "val-acct-103", "CREDIT", 100.0, "2026-05-15T10:00:00Z");
        req.setAmount(BigDecimal.ZERO);

        mockMvc.perform(post("/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details.amount").value("amount must be greater than 0"));
    }

    @Test
    @DisplayName("Negative amount returns 400 with field error")
    void validation_negativeAmount() throws Exception {
        EventRequest req = buildRequest("val-evt-104", "val-acct-104", "CREDIT", 100.0, "2026-05-15T10:00:00Z");
        req.setAmount(BigDecimal.valueOf(-50.0));

        mockMvc.perform(post("/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details.amount").value("amount must be greater than 0"));
    }

    @Test
    @DisplayName("Missing currency returns 400 with field error")
    void validation_missingCurrency() throws Exception {
        EventRequest req = buildRequest("val-evt-105", "val-acct-105", "CREDIT", 100.0, "2026-05-15T10:00:00Z");
        req.setCurrency(null);

        mockMvc.perform(post("/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details.currency").value("currency is required"));
    }

    @Test
    @DisplayName("Missing eventTimestamp returns 400 with field error")
    void validation_missingTimestamp() throws Exception {
        EventRequest req = buildRequest("val-evt-106", "val-acct-106", "CREDIT", 100.0, null);

        mockMvc.perform(post("/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details.eventTimestamp").value("eventTimestamp is required"));
    }

    // -------------------------------------------------------------------------
    // GET /events/{id}
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("Get event by ID returns the saved event")
    void getEventById_returnsEvent() throws Exception {
        postEvent(buildRequest("get-evt-101", "get-acct-101", "DEBIT", 25.0, "2026-05-15T08:00:00Z"));

        mockMvc.perform(get("/events/get-evt-101"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eventId").value("get-evt-101"))
                .andExpect(jsonPath("$.type").value("DEBIT"))
                .andExpect(jsonPath("$.amount").value(25.0));
    }

    @Test
    @DisplayName("Get event by unknown ID returns 404 with error message")
    void getEventById_notFound_returns404() throws Exception {
        mockMvc.perform(get("/events/does-not-exist-xyz"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("EventId does-not-exist-xyz not Found"));
    }

    @Test
    @DisplayName("Get events for account with no events returns empty list")
    void getEventsByAccount_noEvents_returnsEmptyList() throws Exception {
        mockMvc.perform(get("/events").param("account", "empty-acct-999"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    // -------------------------------------------------------------------------
    // Trace propagation
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("Gateway generates X-Trace-Id if client does not send one")
    void trace_generatedIfNotProvided() throws Exception {
        EventRequest req = buildRequest("trace-evt-101", "trace-acct-101", "CREDIT", 50.0, "2026-05-15T10:00:00Z");

        mockMvc.perform(post("/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                // Gateway must return X-Trace-Id in response header
                .andExpect(header().exists("X-Trace-Id"));
    }

    @Test
    @DisplayName("Gateway reuses X-Trace-Id sent by client")
    void trace_reusedIfProvided() throws Exception {
        EventRequest req = buildRequest("trace-evt-102", "trace-acct-102", "CREDIT", 50.0, "2026-05-15T10:00:00Z");

        mockMvc.perform(post("/events")
                        .header("X-Trace-Id", "my-custom-trace-abc-123")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(header().string("X-Trace-Id", "my-custom-trace-abc-123"));
    }

    // -------------------------------------------------------------------------
    // Resiliency — Account Service down (circuit breaker)
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("Returns 503 when Account Service throws exception")
    void circuitBreaker_returns503WhenAccountServiceDown() throws Exception {
        // Make AccountServiceClient throw an exception (simulates Account Service being down)
        doThrow(new RuntimeException("Connection refused"))
                .when(accountServiceClient)
                .applyTransaction(anyString(), anyString(), anyString(), any(), anyString());

        EventRequest req = buildRequest("cb-evt-101", "cb-acct-101", "CREDIT", 100.0, "2026-05-15T10:00:00Z");

        mockMvc.perform(post("/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").exists());
    }

    @Test
    @DisplayName("GET /events/{id} still works when Account Service is down")
    void gracefulDegradation_getEventByIdWorksWhenAccountServiceDown() throws Exception {
        // Save event while Account Service is healthy
        postEvent(buildRequest("degrade-evt-101", "degrade-acct-101", "CREDIT", 100.0, "2026-05-15T10:00:00Z"));

        // Now Account Service goes down
        doThrow(new RuntimeException("Connection refused"))
                .when(accountServiceClient)
                .applyTransaction(anyString(), anyString(), anyString(), any(), anyString());

        // GET by ID should still work — reads from Gateway DB only
        mockMvc.perform(get("/events/degrade-evt-101"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eventId").value("degrade-evt-101"));
    }

    @Test
    @DisplayName("GET /events?account still works when Account Service is down")
    void gracefulDegradation_getEventsByAccountWorksWhenAccountServiceDown() throws Exception {
        // Save event while Account Service is healthy
        postEvent(buildRequest("degrade-evt-102", "degrade-acct-102", "CREDIT", 100.0, "2026-05-15T10:00:00Z"));

        // Now Account Service goes down
        doThrow(new RuntimeException("Connection refused"))
                .when(accountServiceClient)
                .applyTransaction(anyString(), anyString(), anyString(), any(), anyString());

        // GET events list should still work — reads from Gateway DB only
        mockMvc.perform(get("/events").param("account", "degrade-acct-102"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    @DisplayName("GET /accounts/{id}/balance returns 503 when Account Service is down")
    void gracefulDegradation_balanceReturns503WhenAccountServiceDown() throws Exception {
        doThrow(new RuntimeException("Connection refused"))
                .when(accountServiceClient)
                .getBalance(anyString());

        mockMvc.perform(get("/accounts/any-acct/balance"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").exists());
    }

    // -------------------------------------------------------------------------
    // Metrics endpoint
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("GET /metrics returns request counts")
    void metrics_returnsRequestCounts() throws Exception {
        postEvent(buildRequest("metrics-evt-101", "metrics-acct-101", "CREDIT", 10.0, "2026-05-15T10:00:00Z"));

        mockMvc.perform(get("/metrics"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requestCounts").exists());
    }
}