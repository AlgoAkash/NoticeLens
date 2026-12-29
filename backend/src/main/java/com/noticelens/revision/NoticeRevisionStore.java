package com.noticelens.revision;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import com.noticelens.controller.ReviewedNoticeController.Notice;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.ObjectMapper;

public class NoticeRevisionStore {
  private final JdbcTemplate jdbc;
  private final ObjectMapper mapper;

  public record Revision(int number, String createdAt, Notice notice) {}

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
}
