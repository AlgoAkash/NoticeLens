package com.noticelens.repository;

import com.noticelens.entity.Deadline;
import com.noticelens.entity.Notice;
import com.noticelens.entity.NoticeRevision;
import com.noticelens.entity.StudentCategory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {"spring.flyway.enabled=true", "spring.jpa.hibernate.ddl-auto=validate"})
@Transactional
class DeadlineSpecificationTest {
    @Autowired private DeadlineRepository deadlines;
    @Autowired private NoticeRepository notices;
    @Autowired private StudentCategoryRepository categories;
    @Autowired private NoticeRevisionRepository revisions;

    private final String branch = "TEST-" + token();
    private final LocalDate date = LocalDate.of(2027, 1, 10);

    @Test
    void combinesAudienceKeywordAndInclusiveDateFilters() {
        StudentCategory audience = audience(branch, 5, "General");
        Deadline expected = deadline(audience, "DBMS", "Database exam", date, Deadline.Status.ACTIVE);
        deadline(audience(branch + "X", 5, "General"), "DBMS", "Database exam", date, Deadline.Status.ACTIVE);
        deadline(audience(branch, 6, "General"), "DBMS", "Database exam", date, Deadline.Status.ACTIVE);
        deadline(audience(branch, 5, "Other"), "DBMS", "Database exam", date, Deadline.Status.ACTIVE);
        deadline(audience, "Networks", "Network exam", date, Deadline.Status.ACTIVE);
        deadline(audience, "DBMS-LATER", "Database exam", date.plusDays(1), Deadline.Status.ACTIVE);
        deadline(audience, "DBMS-PENDING", "Database exam", date, Deadline.Status.NEEDS_REVIEW);
        deadline(audience, "DBMS-OLD", "Database exam", date, Deadline.Status.SUPERSEDED);

        var matches = deadlines.findAll(DeadlineSpecification.matching(branch.toLowerCase(java.util.Locale.ROOT),
                (short) 5, " general ", "DATABASE", date, date));
        assertThat(matches).extracting(Deadline::getId).containsExactly(expected.getId());
    }

    @Test
    void treatsKeywordWildcardsLiterally() {
        StudentCategory audience = audience(branch, 5, "General");
        Deadline expected = deadline(audience, "DBMS", "Progress 90%_complete", date, Deadline.Status.ACTIVE);
        deadline(audience, "OTHER", "Progress 90XXcomplete", date, Deadline.Status.ACTIVE);
        var matches = deadlines.findAll(DeadlineSpecification.matching(branch, null, null, "%_", null, null));
        assertThat(matches).extracting(Deadline::getId).containsExactly(expected.getId());
    }

    @Test
    void keepsOldDeadlineAccessibleButShowsOnlyConfirmedRevision() {
        StudentCategory audience = audience(branch, 5, "General");
        Deadline old = deadline(audience, "DBMS", "Original notice", date.minusDays(2), Deadline.Status.ACTIVE);
        old.setDecision(Deadline.Status.SUPERSEDED, "Explicit replacement");
        deadlines.saveAndFlush(old);
        Deadline current = deadline(audience, "DBMS", "Revised notice", date, Deadline.Status.ACTIVE);
        revisions.saveAndFlush(new NoticeRevision(old, current, "Explicit replacement"));
        deadline(audience, "DBMS", "Unconfirmed notice", date.plusDays(1), Deadline.Status.NEEDS_REVIEW);

        var matches = deadlines.findAll(DeadlineSpecification.matching(branch, (short) 5,
                "General", "DBMS", null, null));
        assertThat(matches).extracting(Deadline::getId).containsExactly(current.getId());
        assertThat(deadlines.findById(old.getId()).orElseThrow().getStatus()).isEqualTo(Deadline.Status.SUPERSEDED);
        assertThat(revisions.findByOldDeadlineId(old.getId()).orElseThrow().getNewDeadline().getId())
                .isEqualTo(current.getId());
    }

    @Test
    void rejectsInvalidFilterInputs() {
        assertThatThrownBy(() -> DeadlineSpecification.matching(null, (short) 9, null, null, null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> DeadlineSpecification.matching(null, null, null, null, date, date.minusDays(1)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsDuplicateSourceHash() {
        String hash = token() + token();
        notices.saveAndFlush(new Notice("TEST-" + token(), "Original", "sample.pdf", hash, date, "text"));
        assertThatThrownBy(() -> notices.saveAndFlush(new Notice("TEST-" + token(), "Duplicate", "duplicate.pdf", hash, date, "text")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsMissingDeadlineDate() {
        StudentCategory audience = audience(branch, 5, "General");
        Notice notice = notice("Missing date");
        assertThatThrownBy(() -> deadlines.saveAndFlush(new Deadline(notice, audience, "DBMS", null, 1)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private StudentCategory audience(String branch, int semester, String category) {
        return categories.saveAndFlush(new StudentCategory(branch, (short) semester, category));
    }

    private Notice notice(String title) {
        return notices.saveAndFlush(new Notice("TEST-" + token(), title, "sample.pdf",
                token() + token(), date.minusDays(5), title));
    }

    private Deadline deadline(StudentCategory audience, String eventKey, String title, LocalDate deadlineDate, Deadline.Status status) {
        Deadline deadline = new Deadline(notice(title), audience, eventKey, deadlineDate, 1);
        deadline.setDecision(status, "Synthetic test fixture");
        return deadlines.saveAndFlush(deadline);
    }

    private static String token() {
        return UUID.randomUUID().toString().replace("-", "");
    }
}