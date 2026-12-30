package com.noticelens.service;

import com.noticelens.controller.ReviewedNoticeController.Notice;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.DateTimeException;
import java.util.*;

@Service
public class NormalizedNoticeProjectionService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    public NormalizedNoticeProjectionService(JdbcTemplate jdbc, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    public record ProjectionResult(int revision, int projected, int skipped) {}

    private record Snapshot(int number, String payload) {}

    @Transactional(rollbackFor = Exception.class)
    public ProjectionResult project(UUID noticeId) throws Exception {
        var current = jdbc.queryForList("""
            SELECT payload::text FROM reviewed_notice
            WHERE id = ? FOR UPDATE
            """, String.class, noticeId);
        if (current.isEmpty()) {
            throw new IllegalArgumentException("Unknown reviewed notice");
        }

        var snapshots = jdbc.query("""
            SELECT revision_number, payload::text AS payload
            FROM notice_revision WHERE notice_id = ?
            ORDER BY revision_number
            """, (rs, row) -> new Snapshot(rs.getInt("revision_number"),
                rs.getString("payload")), noticeId);
        if (snapshots.isEmpty()) {
            throw new IllegalStateException("Revision history missing");
        }

        int latest = snapshots.getLast().number();
        jdbc.update("""
            UPDATE deadlines SET status = 'SUPERSEDED',
                decision_reason = 'Historical reviewed snapshot'
            WHERE status = 'ACTIVE' AND notice_id IN (
                SELECT id FROM notices WHERE reviewed_notice_id = ?)
            """, noticeId);

        int projected = 0;
        int skipped = 0;
        for (Snapshot snapshot : snapshots) {
            boolean active = snapshot.number() == latest;
            Notice notice = mapper.readValue(active ? current.getFirst()
                : snapshot.payload(), Notice.class);
            long rowId = upsertNotice(noticeId, snapshot.number(), notice);
            var counts = new HashMap<String, Integer>();
            for (var event : notice.events()) {
                counts.merge(value(event, "eventKey"), 1, Integer::sum);
            }
            for (var event : notice.events()) {
                String key = value(event, "eventKey");
                var audiences = counts.get(key) == 1 ? mapAudiences(event) : List.<Event>of();
                if (audiences.isEmpty()) {
                    if (active) skipped++;
                    continue;
                }
                for (Event mapped : audiences) upsertEvent(rowId, noticeId, mapped, active);
                if (active) projected++;
            }
        }
        linkRevisions(noticeId);
        return new ProjectionResult(latest, projected, skipped);
    }

        private long upsertNotice(UUID id, int revision, Notice notice) {
        return jdbc.queryForObject("""
            INSERT INTO notices (notice_ref, title, source_reference,
                reviewed_notice_id, reviewed_revision_number, extracted_text)
            VALUES (?, ?, ?, ?, ?, ?)
            ON CONFLICT (reviewed_notice_id, reviewed_revision_number)
            DO UPDATE SET title = EXCLUDED.title,
                source_reference = EXCLUDED.source_reference,
                extracted_text = EXCLUDED.extracted_text
            RETURNING id
            """, Long.class, "projection:" + id + ":" + revision,
            notice.title(), notice.source(), id, revision, notice.text());
    }

    private void upsertEvent(long noticeRowId, UUID noticeId, Event e,
                             boolean active) {
        long categoryId = jdbc.queryForObject("""
            INSERT INTO student_categories (branch, semester, category)
            VALUES (?, ?, ?)
            ON CONFLICT (branch, semester, category)
            DO UPDATE SET category = EXCLUDED.category
            RETURNING id
            """, Long.class, e.branch(), e.semester(), e.category());

        jdbc.update("""
            INSERT INTO deadlines (notice_id, student_category_id,
                event_key, deadline_date, source_page, canonical_event_key,
                subject, paper_code, event_kind, exam_type, reporting_time,
                start_time, end_time, venue, start_date, status, decision_reason)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (notice_id, student_category_id, event_key)
            DO UPDATE SET status = EXCLUDED.status,
                decision_reason = EXCLUDED.decision_reason,
                source_page = EXCLUDED.source_page,
                deadline_date = EXCLUDED.deadline_date,
                subject = EXCLUDED.subject,
                reporting_time = EXCLUDED.reporting_time,
                start_time = EXCLUDED.start_time,
                end_time = EXCLUDED.end_time, venue = EXCLUDED.venue,
                start_date = EXCLUDED.start_date
            """, noticeRowId, categoryId, scopedKey(noticeId, e.key()),
            e.date(), e.sourcePage(), e.key(), e.subject(), e.paperCode(),
            e.kind(), e.examType(), e.reportingTime(), e.startTime(),
            e.endTime(), e.venue(), e.startDate(), active ? "ACTIVE" : "SUPERSEDED",
            active ? "Confirmed reviewed event" : "Historical reviewed snapshot");
    }

    private void linkRevisions(UUID noticeId) {
        jdbc.update("""
            INSERT INTO notice_revisions (old_deadline_id, new_deadline_id, reason)
            SELECT d1.id, d2.id, 'Confirmed event change between revisions'
            FROM notices n1 JOIN notices n2
                ON n2.reviewed_notice_id = n1.reviewed_notice_id
                AND n2.reviewed_revision_number = n1.reviewed_revision_number + 1
            JOIN deadlines d1 ON d1.notice_id = n1.id
            JOIN deadlines d2 ON d2.notice_id = n2.id
                AND d2.event_key = d1.event_key
                AND d2.student_category_id = d1.student_category_id
            WHERE n1.reviewed_notice_id = ?
                AND (d1.deadline_date, d1.start_date, d1.start_time, d1.end_time,
                     d1.reporting_time, d1.venue, d1.student_category_id)
                IS DISTINCT FROM
                    (d2.deadline_date, d2.start_date, d2.start_time, d2.end_time,
                     d2.reporting_time, d2.venue, d2.student_category_id)
            ON CONFLICT DO NOTHING
            """, noticeId);
    }
        private record Event(String key, String branch, short semester,
                         String category, String subject, String paperCode,
                         String kind, String examType, LocalDate date, LocalDate startDate,
                         LocalTime reportingTime, LocalTime startTime,
                         LocalTime endTime, Integer sourcePage, String venue) {}

    private List<Event> mapAudiences(Map<String, String> event) {
        String branch = value(event, "branch");
        String semester = value(event, "semester");
        if ("exam".equals(value(event, "kind")) && (branch.isEmpty() || semester.isEmpty()))
            return List.of();
        String[] branches = branch.isEmpty() ? new String[]{"ALL"} : branch.split("[,|]");
        String[] semesters = semester.isEmpty() ? new String[]{"1","2","3","4","5","6","7","8"}
            : semester.replaceFirst("(?i)^SEM(?:ESTER)?\\s*", "").split("[,|]");
        var result = new ArrayList<Event>();
        for (String b : new LinkedHashSet<>(Arrays.asList(branches))) {
            for (String s : new LinkedHashSet<>(Arrays.asList(semesters))) {
                var scoped = new HashMap<>(event);
                scoped.put("branch", b.strip());
                scoped.put("semester", s.strip());
                Event mapped = mapEvent(scoped);
                if (mapped != null) result.add(mapped);
            }
        }
        return result;
    }

    private Event mapEvent(Map<String, String> event) {
        String key = value(event, "eventKey");
        String branch = value(event, "branch").toUpperCase(Locale.ROOT);
        String semester = value(event, "semester");
        String kind = value(event, "kind");
        String subject = value(event, "subject");
        String paperCode = value(event, "paperCode");
        String examType = value(event, "examType");
        String category = value(event, "category");
        if (category.isEmpty()) category = kind;
        category = category.toUpperCase(Locale.ROOT);

        if (key.isEmpty() || key.startsWith("legacy|")
            || key.startsWith("review|") || !value(event, "reviewIssue").isEmpty()
            || branch.isEmpty() || branch.length() > 50
            || !semester.matches("[1-8]") || category.length() > 100
            || subject.isEmpty() || !Set.of("date", "exam", "deadline").contains(kind)
            || (kind.equals("exam") && (paperCode.isEmpty() || examType.isEmpty()))) {
            return null;
        }

        try {
            LocalDate date = LocalDate.parse(value(event, "date"));
            LocalDate startDate = value(event, "startDate").isEmpty() ? null : LocalDate.parse(value(event, "startDate"));
            if (startDate != null && startDate.isAfter(date)) return null;
            LocalTime reporting = optionalTime(value(event, "reportingTime"));
            LocalTime start = optionalTime(value(event, "startTime"));
            LocalTime end = optionalTime(value(event, "endTime"));
            if (start != null && end != null && (startDate == null || startDate.equals(date)) && !start.isBefore(end)) return null;
            String pageText = value(event, "sourcePage");
            Integer page = pageText.isEmpty() ? null : Integer.valueOf(pageText);
            if (page != null && page < 1) return null;
            return new Event(key, branch, Short.parseShort(semester), category,
                subject, paperCode, kind, examType, date, startDate, reporting, start,
                end, page, value(event, "venue"));
        } catch (DateTimeException | NumberFormatException ex) {
            return null;
        }
    }

    private static LocalTime optionalTime(String text) {
        return text.isEmpty() ? null : LocalTime.parse(text);
    }

    private static String value(Map<String, String> event, String field) {
        if (event == null || event.get(field) == null) return "";
        return event.get(field).strip();
    }

    private static String scopedKey(UUID id, String eventKey) {
        try {
            byte[] bytes = (id + "|" + eventKey).getBytes(StandardCharsets.UTF_8);
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
