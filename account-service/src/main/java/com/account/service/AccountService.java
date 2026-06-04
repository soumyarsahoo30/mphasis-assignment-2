package com.account.service;

import com.account.dto.BalanceResponse;
import com.account.dto.TransactionRequest;
import com.account.dto.TransactionResponse;
import com.account.model.AccountTransaction;
import com.account.repo.AccountRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@Slf4j
public class AccountService {

    private final AccountRepository accountRepository;

    public AccountService(AccountRepository accountRepository) {
        this.accountRepository = accountRepository;
    }

    /**
     * Applies a transaction to the account.
     * Idempotent: if the same eventId already exists, we skip it silently.
     * This handles the case where Gateway retries after a transient error.
     */
    public void applyTransaction(String accountId, TransactionRequest request) {
        Optional<AccountTransaction> existing = accountRepository.findById(request.getEventId());
        if (existing.isPresent()) {
            log.info("Transaction already applied, skipping: eventId={}", request.getEventId());
            return;
        }

        AccountTransaction tx = new AccountTransaction();
        tx.setEventId(request.getEventId());
        tx.setAccountId(accountId);
        tx.setType(request.getType());
        tx.setAmount(request.getAmount());
        tx.setCurrency(request.getCurrency());
        tx.setAppliedAt(Instant.now());

        accountRepository.save(tx);
        log.info("Transaction applied: eventId={}, accountId={}, type={}, amount={}",
                tx.getEventId(), accountId, tx.getType(), tx.getAmount());
    }

    public BalanceResponse getBalance(String accountId) {
        BigDecimal balance = accountRepository.computeBalance(accountId);
        return new BalanceResponse(accountId, balance);
    }

    public List<TransactionResponse> getRecentTransactions(String accountId) {
        return accountRepository.findByAccountIdOrderByAppliedAtDesc(accountId)
                .stream()
                .map(tx -> new TransactionResponse(
                        tx.getEventId(),
                        tx.getAccountId(),
                        tx.getType(),
                        tx.getAmount(),
                        tx.getCurrency(),
                        tx.getAppliedAt().toString()))
                .collect(Collectors.toList());
    }
}
