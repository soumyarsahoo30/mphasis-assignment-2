package com.ledger.event.controller;

import com.ledger.event.dto.BalanceResponse;
import com.ledger.event.dto.EventRequest;
import com.ledger.event.dto.EventResponse;
import com.ledger.event.dto.EventResult;
import com.ledger.event.service.EventService;
import com.ledger.event.service.RequestMetrics;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@Slf4j
public class EventController {

    private final EventService eventService;
    private final RequestMetrics requestMetrics;


    public EventController(EventService eventService, RequestMetrics requestMetrics) {
        this.eventService = eventService;
        this.requestMetrics = requestMetrics;
    }

    @PostMapping("/events")
    public ResponseEntity<EventResponse> saveEvents(@Valid @RequestBody EventRequest eventRequest){
        log.info("Event Request received:: "+eventRequest);
        requestMetrics.increment("POST /events");
        EventResult eventResult = eventService.saveEvents(eventRequest);
        HttpStatus status = eventResult.isDuplicate() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(eventResult.getResponse());
    }

    @GetMapping("/events/{id}")
    public ResponseEntity<EventResponse> getEvent(@PathVariable String id) {
        requestMetrics.increment("GET /events/{id}");
        EventResponse response = eventService.getEventById(id);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/events")
    public ResponseEntity<List<EventResponse>> getEventsByAccount(@RequestParam String account) {
        requestMetrics.increment("GET /events");
        List<EventResponse> events = eventService.getEventsByAccount(account);
        return ResponseEntity.ok(events);
    }

    @GetMapping("/accounts/{accountId}/balance")
    public ResponseEntity<BalanceResponse> getBalance(@PathVariable String accountId) {
        requestMetrics.increment("GET /accounts/{accountId}/balance");
        BalanceResponse balance = eventService.getBalance(accountId);
        return ResponseEntity.ok(balance);
    }

    @GetMapping("/health")
    public ResponseEntity<Map<String, String>> health() {
        Map<String, String> status = new HashMap<>();
        status.put("status", "UP");
        status.put("service", "event-gateway");
        return ResponseEntity.ok(status);
    }

    // metrics endpoint - shows request counts per endpoint
    @GetMapping("/metrics")
    public ResponseEntity<Map<String, Object>> metrics() {
        return ResponseEntity.ok(Map.of("requestCounts", requestMetrics.getAll()));
    }

}
