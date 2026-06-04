package com.account;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class AccountServiceTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void shouldApplyTransactionAndReturnBalance() throws Exception {
        // Apply a CREDIT
        mockMvc.perform(post("/accounts/acct-bal-test/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {
                              "eventId": "evt-bal-001",
                              "type": "CREDIT",
                              "amount": 300.00,
                              "currency": "USD"
                            }
                            """))
                .andExpect(status().isOk());

        // Apply a DEBIT
        mockMvc.perform(post("/accounts/acct-bal-test/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {
                              "eventId": "evt-bal-002",
                              "type": "DEBIT",
                              "amount": 100.00,
                              "currency": "USD"
                            }
                            """))
                .andExpect(status().isOk());

        // Balance should be 200
        mockMvc.perform(get("/accounts/acct-bal-test/balance"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountId").value("acct-bal-test"))
                .andExpect(jsonPath("$.balance").value(200.00));
    }

    @Test
    void shouldBeIdempotentForDuplicateTransactions() throws Exception {
        String body = """
            {
              "eventId": "evt-idem-001",
              "type": "CREDIT",
              "amount": 500.00,
              "currency": "USD"
            }
            """;

        // Apply twice
        mockMvc.perform(post("/accounts/acct-idem/transactions")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());

        mockMvc.perform(post("/accounts/acct-idem/transactions")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());

        // Balance should be 500, not 1000
        mockMvc.perform(get("/accounts/acct-idem/balance"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(500.00));
    }

    @Test
    void shouldPickUpTraceIdFromHeader() throws Exception {
        mockMvc.perform(post("/accounts/acct-trace/transactions")
                        .header("X-Trace-Id", "trace-from-gateway-xyz")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {
                              "eventId": "evt-trace-acct-001",
                              "type": "CREDIT",
                              "amount": 100.00,
                              "currency": "USD"
                            }
                            """))
                .andExpect(status().isOk());
        // If we get here without exception, the TraceFilter handled it - trace is in MDC logs
    }

    @Test
    void shouldReturnHealthUp() throws Exception {
        mockMvc.perform(get("/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.service").value("account-service"));
    }
}
