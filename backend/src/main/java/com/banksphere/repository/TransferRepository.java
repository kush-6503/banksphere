package com.banksphere.repository;

import com.banksphere.entity.Transfer;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.*;
import java.util.UUID;

public interface TransferRepository extends JpaRepository<Transfer, UUID>, JpaSpecificationExecutor<Transfer> {

    @Query("""
        SELECT t FROM Transfer t
        JOIN FETCH t.source
        JOIN FETCH t.destination
        WHERE t.initiatedBy.id = :userId
          AND t.idempotencyKey = :key
        """)
    Optional<Transfer> findByInitiatedByIdAndIdempotencyKey(
        @Param("userId") Long userId,
        @Param("key") String key
    );

    @Query("select t from Transfer t where t.source.id in :ids or t.destination.id in :ids")
    Page<Transfer> forAccounts(@Param("ids") Collection<Long> ids, Pageable pageable);
}