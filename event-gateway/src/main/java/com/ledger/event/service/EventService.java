package com.ledger.event.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ledger.event.dto.BalanceResponse;
import com.ledger.event.dto.EventRequest;
import com.ledger.event.dto.EventResponse;
import com.ledger.event.dto.EventResult;
import com.ledger.event.exception.EventNotFoundException;
import com.ledger.event.exception.ServiceUnavailableException;
import com.ledger.event.model.TransactionEvent;
import com.ledger.event.repo.EventRepository;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@Slf4j
public class EventService {

    private final EventRepository eventRepository;
    private final ObjectMapper objectMapper;
    private final AccountServiceClient accountServiceClient;

    public EventService(EventRepository eventRepository, ObjectMapper objectMapper, AccountServiceClient accountServiceClient) {
        this.eventRepository = eventRepository;
        this.objectMapper = objectMapper;
        this.accountServiceClient = accountServiceClient;
    }

    @CircuitBreaker(name = "accountService", fallbackMethod = "saveEventsFallback")
    public EventResult saveEvents(EventRequest eventRequest) {

        Optional<TransactionEvent> existing = eventRepository.findById(eventRequest.getEventId());

        if(existing.isPresent()){
            log.info("Duplicate event detected, returning existing: eventId={}", eventRequest.getEventId());
            return new EventResult(mapToResponse(existing.get()), true);
        }else{
            TransactionEvent event = mapToEntity(eventRequest);
            eventRepository.save(event);
            log.info("Event saved to Gateway DB: eventId={}", event.getEventId());

            // Call Account Service to update the account balance
            accountServiceClient.applyTransaction(
                    event.getAccountId(),
                    event.getEventId(),
                    event.getType(),
                    event.getAmount(),
                    event.getCurrency()
            );

            return new EventResult(mapToResponse(event), false);
        }
    }

    /**
     * when Account Service is unreachable or circuit is open.
     * We throw a ServiceUnavailableException which the GlobalExceptionHandler maps to 503.
     * The event is NOT saved — we reject the request cleanly.
     */
    public EventResult saveEventsFallback(EventRequest eventRequest, Exception ex) {
        log.error("Account Service unavailable. Circuit breaker triggered for eventId={}. Cause: {}",
                eventRequest.getEventId(), ex.getMessage());
        throw new ServiceUnavailableException("Account Service is currently unavailable. Please try again later.");
    }


    public EventResponse getEventById(String eventId) {
        TransactionEvent event = eventRepository.findById(eventId)
                .orElseThrow(() -> new EventNotFoundException("EventId "+eventId+" not Found"));
        return mapToResponse(event);
    }

    public List<EventResponse> getEventsByAccount(String accountId) {
        return eventRepository.findByAccountIdOrderByEventTimestampAsc(accountId)
                .stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }
    @CircuitBreaker(name = "accountService", fallbackMethod = "getBalanceFallback")
    public BalanceResponse getBalance(String accountId) {
        return accountServiceClient.getBalance(accountId);
    }

    public BalanceResponse getBalanceFallback(String accountId, Exception ex) {
        log.error("Account Service unavailable when fetching balance for accountId={}. Cause: {}", accountId, ex.getMessage());
        throw new ServiceUnavailableException("Account Service is currently unavailable. Balance cannot be retrieved.");
    }

    private EventResponse mapToResponse(TransactionEvent event) {
        EventResponse response = new EventResponse();
        response.setEventId(event.getEventId());
        response.setAccountId(event.getAccountId());
        response.setType(event.getType());
        response.setAmount(event.getAmount());
        response.setCurrency(event.getCurrency());
        response.setEventTimestamp(event.getEventTimestamp().toString());

        if (event.getMetadata() != null) {
            try {
                response.setMetadata(objectMapper.readValue(event.getMetadata(), Map.class));
            } catch (JsonProcessingException e) {

            }
        }
        return response;
    }
    private TransactionEvent mapToEntity(EventRequest request) {
        TransactionEvent event = new TransactionEvent();
        event.setEventId(request.getEventId());
        event.setAccountId(request.getAccountId());
        event.setType(request.getType());
        event.setAmount(request.getAmount());
        event.setCurrency(request.getCurrency());
        event.setEventTimestamp(Instant.parse(request.getEventTimestamp()));

        if (request.getMetadata() != null) {
            try {
                event.setMetadata(objectMapper.writeValueAsString(request.getMetadata()));
            } catch (JsonProcessingException e) {
                throw new IllegalArgumentException("Invalid metadata format");
            }
        }
        return event;
    }
}
