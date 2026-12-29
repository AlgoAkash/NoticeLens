package com.noticelens.entity;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "deadlines")
public class Deadline {
    public enum Status { ACTIVE, SUPERSEDED, NEEDS_REVIEW }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "notice_id", nullable = false)
    private Notice notice;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_category_id", nullable = false)
    private StudentCategory studentCategory;

    @Column(name = "event_key", nullable = false, length = 150)
    private String eventKey;

    @Column(name = "deadline_date", nullable = false)
    private LocalDate deadlineDate;

    @Column(name = "source_page")
    private Integer sourcePage;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status = Status.NEEDS_REVIEW;

    @Column(name = "decision_reason", columnDefinition = "text")
    private String decisionReason;

    protected Deadline() {}

    public Deadline(Notice notice, StudentCategory studentCategory,
                    String eventKey, LocalDate deadlineDate, Integer sourcePage) {
        this.notice = notice;
        this.studentCategory = studentCategory;
        this.eventKey = eventKey;
        this.deadlineDate = deadlineDate;
        this.sourcePage = sourcePage;
    }

    public void setDecision(Status status, String reason) {
        this.status = status;
        this.decisionReason = reason;
    }

    public Long getId() { return id; }
    public Notice getNotice() { return notice; }
    public StudentCategory getStudentCategory() { return studentCategory; }
    public String getEventKey() { return eventKey; }
    public LocalDate getDeadlineDate() { return deadlineDate; }
    public Integer getSourcePage() { return sourcePage; }
    public Status getStatus() { return status; }
    public String getDecisionReason() { return decisionReason; }
}