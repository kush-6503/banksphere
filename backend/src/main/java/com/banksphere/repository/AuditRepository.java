package com.banksphere.repository;
import com.banksphere.entity.AuditEvent;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.JpaRepository;
public interface AuditRepository extends JpaRepository<AuditEvent,Long> {Page<AuditEvent> findAllByOrderByIdDesc(Pageable page);}
