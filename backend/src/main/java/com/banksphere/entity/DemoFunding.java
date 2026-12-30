package com.banksphere.entity;
import jakarta.persistence.*;
import java.math.BigDecimal;
@Entity @Table(name="demo_fundings")
public class DemoFunding {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
 @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="account_id") public BankAccount account;
 @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="admin_id") public AppUser admin;
 @Column(precision=19,scale=2) public BigDecimal amount;
}
