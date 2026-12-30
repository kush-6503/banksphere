
package com.banksphere.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "users")
public class AppUser {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(name = "full_name", nullable = false)
    public String fullName;

    @Column(nullable = false, unique = true)
    public String email;

    @Column(name = "password_hash", nullable = false)
    public String passwordHash;

    @Column(nullable = false)
    public String role = "CUSTOMER";

    @Column(name = "created_at", insertable = false, updatable = false)
    public Instant createdAt;

    // Hibernate-safe ID access
    public Long getId() {
        return id;
    }

    // Hibernate-safe email access
    public String getEmail() {
        return email;
    }
}
