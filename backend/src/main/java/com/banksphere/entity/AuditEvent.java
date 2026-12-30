package com.banksphere.entity;
import jakarta.persistence.*;
import java.time.Instant;
@Entity @Table(name="audit_events")
public class AuditEvent {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
 @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="actor_id") public AppUser actor;
 public String action;
 @Column(name="resource_type") public String resourceType;
 @Column(name="resource_id") public String resourceId;
 @Column(name="created_at",insertable=false,updatable=false) public Instant createdAt;
}
