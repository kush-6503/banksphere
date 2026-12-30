package com.banksphere.repository;
import com.banksphere.entity.LedgerEntry;
import org.springframework.data.jpa.repository.JpaRepository;
public interface LedgerRepository extends JpaRepository<LedgerEntry,Long> {}
