package com.noticelens.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "notices")
public class Notice {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "notice_ref", nullable = false, unique = true, length = 150)
    private String noticeRef;

    @Column(nullable = false, length = 300)
    private String title;

    @Column(name = "source_filename", columnDefinition = "text")
    private String sourceFilename;

    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.CHAR)
    @Column(name = "source_sha256", unique = true, columnDefinition = "char(64)")
    private String sourceSha256;

    @Column(name = "published_on")
    private LocalDate publishedOn;

    @Column(name = "source_reference", columnDefinition = "text")
    private String sourceReference;

    @Column(name = "reviewed_notice_id")
    private UUID reviewedNoticeId;

    @Column(name = "reviewed_revision_number")
    private Integer reviewedRevisionNumber;

    @Column(name = "extracted_text", nullable = false, columnDefinition = "text")
    private String extractedText;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected Notice() {}

    public Notice(String noticeRef, String title, String sourceFilename,
                  String sourceSha256, LocalDate publishedOn, String extractedText) {
        this.noticeRef = noticeRef;
        this.title = title;
        this.sourceFilename = sourceFilename;
        this.sourceSha256 = sourceSha256;
        this.publishedOn = publishedOn;
        this.extractedText = extractedText;
    }

    public Long getId() { return id; }
    public String getNoticeRef() { return noticeRef; }
    public String getTitle() { return title; }
    public String getSourceFilename() { return sourceFilename; }
    public String getSourceSha256() { return sourceSha256; }
    public LocalDate getPublishedOn() { return publishedOn; }
    public String getSourceReference() { return sourceReference; }
    public UUID getReviewedNoticeId() { return reviewedNoticeId; }
    public Integer getReviewedRevisionNumber() { return reviewedRevisionNumber; }
    public String getExtractedText() { return extractedText; }
    public Instant getCreatedAt() { return createdAt; }
}
