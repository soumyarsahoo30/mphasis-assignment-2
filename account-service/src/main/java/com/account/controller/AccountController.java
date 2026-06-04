package com.account.controller;

import com.account.dto.BalanceResponse;
import com.account.dto.TransactionRequest;
import com.account.dto.TransactionResponse;
import com.account.service.AccountService;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@Slf4j
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    /**
     * Called by Gateway when a new event is saved.
     * Applies the transaction to this account's ledger.
     */
    @PostMapping("/accounts/{accountId}/transactions")
    public ResponseEntity<Void> applyTransaction(@PathVariable String accountId,
                                                  @Valid @RequestBody TransactionRequest request) {
        log.info("Applying transaction: accountId={}, eventId={}, type={}", accountId, request.getEventId(), request.getType());
        accountService.applyTransaction(accountId, request);
        return ResponseEntity.ok().build();
    }

    /**
     * Returns current net balance for the account.
     * Balance = sum of CREDITs - sum of DEBITs.
     */
    @GetMapping("/accounts/{accountId}/balance")
    public ResponseEntity<BalanceResponse> getBalance(@PathVariable String accountId) {
        return ResponseEntity.ok(accountService.getBalance(accountId));
    }

    /**
     * Returns account details (recent transactions).
     */
    @GetMapping("/accounts/{accountId}")
    public ResponseEntity<Map<String, Object>> getAccountDetails(@PathVariable String accountId) {
        BalanceResponse balance = accountService.getBalance(accountId);
        List<TransactionResponse> transactions = accountService.getRecentTransactions(accountId);

        Map<String, Object> response = new HashMap<>();
        response.put("accountId", accountId);
        response.put("balance", balance.getBalance());
        response.put("recentTransactions", transactions);
        return ResponseEntity.ok(response);
    }

    /**
     * Health check for the Account Service.
     */
    @GetMapping("/health")
    public ResponseEntity<Map<String, String>> health() {
        Map<String, String> status = new HashMap<>();
        status.put("status", "UP");
        status.put("service", "account-service");
        return ResponseEntity.ok(status);
    }
}
