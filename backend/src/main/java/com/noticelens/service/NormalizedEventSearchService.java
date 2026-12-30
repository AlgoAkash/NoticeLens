package com.noticelens.service;

import org.springframework.jdbc.core.namedparam.*;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;
import java.time.*;
import java.util.*;

@Service
public class NormalizedEventSearchService {
    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper mapper;

    public NormalizedEventSearchService(NamedParameterJdbcTemplate jdbc, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    public record Audience(String branch, int semester, String category) {}

    public record Event(UUID noticeId, int revision, String eventId,
        String canonicalEventKey, String title, String subject,
        String paperCode, String kind, String examType, LocalDate date,
        LocalTime reportingTime, LocalTime startTime, LocalTime endTime,
        String venue, Integer sourcePage, String sourceReference,
        String sourcePdfId, List<Audience> audiences, LocalDate startDate) {}

    public List<Event> search(String branch, Integer semester,
            String category, String subject, String keyword,
            LocalDate from, LocalDate to) {
        if (semester != null && (semester < 1 || semester > 8))
            throw new IllegalArgumentException("Invalid semester");
        if (from != null && to != null && from.isAfter(to))
            throw new IllegalArgumentException("Invalid date range");

        var params = new MapSqlParameterSource()
            .addValue("branch", normalizedBranch(branch))
            .addValue("semester", semester)
            .addValue("category", normalized(category))
            .addValue("subject", normalized(subject))
            .addValue("keyword", normalized(keyword))
            .addValue("fromDate", from)
            .addValue("toDate", to);

        return jdbc.query("""
            SELECT e.*, n.payload->>'title' AS title,
                COALESCE((SELECT j->>'sourcePdfId'
                 FROM jsonb_array_elements(n.payload->'events') j
                 WHERE j->>'eventKey' = e.canonical_event_key
                 LIMIT 1), n.payload->>'sourcePdfId') AS source_pdf_id
            FROM normalized_active_events e
            JOIN reviewed_notice n ON n.id = e.notice_id
            WHERE EXISTS (
                SELECT 1 FROM jsonb_array_elements(e.audiences) a
                WHERE (:branch = '' OR regexp_replace(regexp_replace(upper(a->>'branch'), '^BT[ -]+', ''), '[ -]+', '', 'g') IN (:branch, 'ALL'))
                  AND (CAST(:semester AS integer) IS NULL
                       OR (a->>'semester')::integer = :semester)
                  AND (:category = '' OR upper(a->>'category') = :category)
            )
            AND (:subject = '' OR upper(e.subject) = :subject
                OR upper(e.paper_code) = :subject)
            AND (:keyword = '' OR strpos(upper(concat_ws(' ', e.subject,
                e.paper_code, e.source_reference, n.payload->>'title',
                n.payload->>'text')), :keyword) > 0)
            AND (CAST(:fromDate AS date) IS NULL OR e.deadline_date >= :fromDate)
            AND (CAST(:toDate AS date) IS NULL OR COALESCE(e.start_date, e.deadline_date) <= :toDate)
            ORDER BY e.deadline_date, e.start_time, e.event_id
            """, params, (r, i) -> new Event(
                r.getObject("notice_id", UUID.class), r.getInt("revision"),
                r.getString("event_id"), r.getString("canonical_event_key"),
                r.getString("title"), r.getString("subject"),
                r.getString("paper_code"), r.getString("event_kind"),
                r.getString("exam_type"), r.getObject("deadline_date", LocalDate.class),
                r.getObject("reporting_time", LocalTime.class),
                r.getObject("start_time", LocalTime.class),
                r.getObject("end_time", LocalTime.class), r.getString("venue"),
                r.getObject("source_page", Integer.class),
                r.getString("source_reference"), r.getString("source_pdf_id"),
                List.of(mapper.readValue(r.getString("audiences"), Audience[].class)),
                r.getObject("start_date", LocalDate.class)
            ));
    }

    private String normalizedBranch(String value) {
        return normalized(value).replaceFirst("^BT[ -]+", "").replaceAll("[ -]+", "");
    }

    private String normalized(String value) {
        return value == null ? "" : value.strip().toUpperCase(Locale.ROOT);
    }
}