package com.noticelens.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "notice_revisions")
public class NoticeRevision {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "old_deadline_id", nullable = false, unique = true)
    private Deadline oldDeadline;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "new_deadline_id", nullable = false, unique = true)
    private Deadline newDeadline;

    @Column(nullable = false, columnDefinition = "text")
    private String reason;

    @Column(name = "revised_at", nullable = false)
    private Instant revisedAt = Instant.now();

    protected NoticeRevision() {}

    public NoticeRevision(Deadline oldDeadline, Deadline newDeadline, String reason) {
        this.oldDeadline = oldDeadline;
        this.newDeadline = newDeadline;
        this.reason = reason;
    }

    public Long getId() { return id; }
    public Deadline getOldDeadline() { return oldDeadline; }
    public Deadline getNewDeadline() { return newDeadline; }
    public String getReason() { return reason; }
    public Instant getRevisedAt() { return revisedAt; }
}
