package com.noticelens.revision;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import com.noticelens.controller.ReviewedNoticeController.Notice;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.ObjectMapper;

public class NoticeRevisionStore {
  private final JdbcTemplate jdbc;
  private final ObjectMapper mapper;

  public record Revision(int number, String createdAt, Notice notice) {}
  public record DateRevision(UUID noticeId, int number, List<Map<String, String>> previousEvents,
                             List<Map<String, String>> currentEvents) {}

  public NoticeRevisionStore(JdbcTemplate jdbc, ObjectMapper mapper) {
    this.jdbc = jdbc;
    this.mapper = mapper;
  }

  public void appendIfChanged(UUID id, String payload) {
    Boolean unchanged = jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM notice_revision WHERE notice_id = ? AND revision_number = (SELECT MAX(revision_number) FROM notice_revision WHERE notice_id = ?) AND payload = CAST(? AS jsonb))", Boolean.class, id, id, payload);
    if (Boolean.TRUE.equals(unchanged)) return;
    jdbc.update("INSERT INTO notice_revision (notice_id, revision_number, payload) SELECT ?, COALESCE(MAX(revision_number), 0) + 1, CAST(? AS jsonb) FROM notice_revision WHERE notice_id = ?", id, payload, id);
  }

  public List<Revision> list(UUID id) throws Exception {
    var revisions = new ArrayList<Revision>();
    for (var row : jdbc.queryForList("SELECT revision_number, created_at::text AS created_at, payload::text AS payload FROM notice_revision WHERE notice_id = ? ORDER BY revision_number DESC", id)) {
      revisions.add(new Revision(((Number) row.get("revision_number")).intValue(), (String) row.get("created_at"), mapper.readValue((String) row.get("payload"), Notice.class)));
    }
    return revisions;
  }

  public List<DateRevision> latestDateRevisions() throws Exception {
    var revisions = new ArrayList<DateRevision>();
    String sql = """
        SELECT latest.notice_id, latest.revision_number, latest.payload::text AS current_payload,
               previous.payload::text AS previous_payload
        FROM (
          SELECT DISTINCT ON (notice_id) * FROM notice_revision
          ORDER BY notice_id, revision_number DESC
        ) latest
        JOIN notice_revision previous ON previous.notice_id = latest.notice_id
          AND previous.revision_number = latest.revision_number - 1
        """;
    for (var row : jdbc.queryForList(sql)) {
      Notice current = mapper.readValue((String) row.get("current_payload"), Notice.class);
      Notice previous = mapper.readValue((String) row.get("previous_payload"), Notice.class);
      revisions.add(new DateRevision((UUID) row.get("notice_id"),
          ((Number) row.get("revision_number")).intValue(), previous.events(), current.events()));
    }
    return revisions;
  }
}
