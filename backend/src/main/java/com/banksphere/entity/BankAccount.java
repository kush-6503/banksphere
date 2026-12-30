
package com.banksphere.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "accounts")
public class BankAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    public AppUser owner;

    @Column(name = "account_number", nullable = false, unique = true)
    public String accountNumber;

    @Column(name = "account_type", nullable = false)
    public String accountType;

    public String currency = "USD";

    @Column(precision = 19, scale = 2, nullable = false)
    public BigDecimal balance = BigDecimal.ZERO.setScale(2);

    public String status = "ACTIVE";

    @Version
    public Long version;

    @Column(name = "created_at", insertable = false, updatable = false)
    public Instant createdAt;

    // Hibernate-safe ID access
    public Long getId() {
        return id;
    }

    // Hibernate-safe owner access
    public AppUser getOwner() {
        return owner;
    }
}
