package com.example.expenseportal.audit;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Append-only record of security-relevant actions. The app never updates or deletes rows
 * (there is no endpoint for it), so admins can answer "who did what, when".
 */
@Entity
@Table(name = "audit_event")
public class AuditEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Instant occurredAt;

    /** Username from the token, or null for anonymous requests. */
    private String actor;

    private String sourceIp;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private AuditAction action;

    @Column(length = 255)
    private String target;

    @Column(length = 500)
    private String details;

    protected AuditEvent() {
    }

    public AuditEvent(String actor, String sourceIp, AuditAction action, String target, String details) {
        this.occurredAt = Instant.now();
        this.actor = actor;
        this.sourceIp = sourceIp;
        this.action = action;
        this.target = truncate(target, 255);
        this.details = truncate(details, 500);
    }

    private static String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }

    public Long getId() { return id; }
    public Instant getOccurredAt() { return occurredAt; }
    public String getActor() { return actor; }
    public String getSourceIp() { return sourceIp; }
    public AuditAction getAction() { return action; }
    public String getTarget() { return target; }
    public String getDetails() { return details; }
}
