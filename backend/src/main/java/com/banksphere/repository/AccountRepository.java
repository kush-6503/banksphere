package com.banksphere.repository;
import com.banksphere.entity.BankAccount;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.*;
public interface AccountRepository extends JpaRepository<BankAccount,Long> {
 List<BankAccount> findByOwnerIdOrderByIdAsc(Long ownerId);
 @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select a from BankAccount a where a.id = :id")
 Optional<BankAccount> lockAccount(@Param("id") Long id);
}
