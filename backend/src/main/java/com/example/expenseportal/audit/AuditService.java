package com.example.expenseportal.audit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);

    private final AuditEventRepository repository;

    public AuditService(AuditEventRepository repository) {
        this.repository = repository;
    }

    /**
     * REQUIRES_NEW: the audit row is saved even if the business transaction around it rolls back.
     * Auditing must never break the request, so failures are only logged.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(String actor, String sourceIp, AuditAction action, String target, String details) {
        try {
            repository.save(new AuditEvent(actor, sourceIp, action, target, details));
            log.info("AUDIT action={} actor={} target={}", action, actor, target);
        } catch (RuntimeException e) {
            log.error("Could not write audit event {} for {}", action, actor, e);
        }
    }

    @Transactional(readOnly = true)
    public Page<AuditEvent> latest(Pageable pageable) {
        return repository.findAllByOrderByOccurredAtDesc(pageable);
    }
}
