package com.noticelens.controller;

import java.util.List;
import java.util.UUID;
import com.noticelens.revision.NoticeRevisionStore;
import com.noticelens.revision.NoticeRevisionStore.Revision;
import com.noticelens.revision.NoticeRevisionStore.DateRevision;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.ObjectMapper;

@RestController
public class NoticeRevisionController {
  private final NoticeRevisionStore revisions;

  public NoticeRevisionController(JdbcTemplate jdbc, ObjectMapper mapper) {
    this.revisions = new NoticeRevisionStore(jdbc, mapper);
  }

  @GetMapping("/api/reviewed-notices/revision-summary")
  public List<DateRevision> dateRevisions() throws Exception {
    return revisions.latestDateRevisions();
  }

  @GetMapping("/api/reviewed-notices/{id}/revisions")
  public List<Revision> history(@PathVariable UUID id) throws Exception {
    return revisions.list(id);
  }
}
