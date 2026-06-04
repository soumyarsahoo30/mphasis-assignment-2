package com.account.repo;

import com.account.model.AccountTransaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;

@Repository
public interface AccountRepository extends JpaRepository<AccountTransaction, String> {

    List<AccountTransaction> findByAccountIdOrderByAppliedAtDesc(String accountId);

    @Query("SELECT COALESCE(SUM(CASE WHEN t.type = 'CREDIT' THEN t.amount ELSE -t.amount END), 0) " +
            "FROM AccountTransaction t WHERE t.accountId = :accountId")
    BigDecimal computeBalance(@Param("accountId") String accountId);
}
