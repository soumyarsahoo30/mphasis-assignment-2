package com.account.model;

import jakarta.persistence.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "ACCOUNT_TRANSACTIONS")
@Data
public class AccountTransaction {

    @Id
    @Column(name = "EVENT_ID", nullable = false)
    private String eventId;

    @Column(name = "ACCOUNT_ID", nullable = false)
    private String accountId;

    @Column(name = "TYPE", nullable = false)
    private String type;

    @Column(name = "AMOUNT", nullable = false, precision = 12, scale = 4)
    private BigDecimal amount;

    @Column(name = "CURRENCY", nullable = false)
    private String currency;

    @Column(name = "APPLIED_AT", nullable = false)
    private Instant appliedAt;
}
