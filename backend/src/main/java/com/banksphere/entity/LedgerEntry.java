package com.banksphere.entity;
import jakarta.persistence.*;
import java.math.BigDecimal;
@Entity @Table(name="ledger_entries")
public class LedgerEntry {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
 @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="transfer_id") public Transfer transfer;
 @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="account_id") public BankAccount account;
 @Column(name="entry_type") public String entryType;
 @Column(name="signed_amount",precision=19,scale=2) public BigDecimal signedAmount;
}
