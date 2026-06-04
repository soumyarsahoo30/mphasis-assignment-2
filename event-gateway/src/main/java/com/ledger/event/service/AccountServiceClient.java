package com.ledger.event.service;

import com.ledger.event.dto.BalanceResponse;
import com.ledger.event.dto.TransactionRequest;
import com.ledger.event.filter.TraceFilter;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.reactive.function.client.WebClient;

import java.math.BigDecimal;

@Component
@Slf4j
public class AccountServiceClient {

    private final WebClient webClient;
    private final String accountServiceBaseUrl;

    public AccountServiceClient(WebClient webClient,
                                @Value("${account-service.base-url}") String accountServiceBaseUrl) {
        this.webClient = webClient;
        this.accountServiceBaseUrl = accountServiceBaseUrl;
    }

    /**
     * Calls POST /accounts/{accountId}/transactions on the Account Service.
     * This is called whenever a new (non-duplicate) event is saved in the Gateway.
     */
    public void applyTransaction(String accountId, String eventId, String type, BigDecimal amount, String currency) {
        TransactionRequest request = new TransactionRequest(eventId, type, amount, currency);

        log.info("Calling Account Service to apply transaction: eventId={}, accountId={}", eventId, accountId);

        webClient.post()
                .uri(accountServiceBaseUrl + "/accounts/{accountId}/transactions", accountId)
                .header(TraceFilter.TRACE_ID_HEADER, getTraceId())
                .bodyValue(request)
                .retrieve()
                .toBodilessEntity()
                .block();
    }

    /**
     * Calls GET /accounts/{accountId}/balance on the Account Service.
     */
    public BalanceResponse getBalance(String accountId) {
        log.info("Calling Account Service for balance: accountId={}", accountId);

        return webClient.get()
                .uri(accountServiceBaseUrl + "/accounts/{accountId}/balance", accountId)
                .header(TraceFilter.TRACE_ID_HEADER, getTraceId())
                .retrieve()
                .bodyToMono(BalanceResponse.class)
                .block();
    }

    private String getTraceId() {
        String traceId = MDC.get(TraceFilter.MDC_TRACE_KEY);
        return traceId != null ? traceId : "";
    }
}

