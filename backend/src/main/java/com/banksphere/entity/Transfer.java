package com.banksphere.entity;
import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
@Entity @Table(name="transfers")
public class Transfer {
 @Id public UUID id=UUID.randomUUID();
 @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="initiated_by") public AppUser initiatedBy;
 @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="source_account_id") public BankAccount source;
 @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="destination_account_id") public BankAccount destination;
 @Column(precision=19,scale=2,nullable=false) public BigDecimal amount;
 public String status="COMPLETED";
 @Column(name="idempotency_key",nullable=false) public String idempotencyKey;
 @CreationTimestamp @Column(name="created_at",nullable=false,updatable=false) public Instant createdAt;
}
