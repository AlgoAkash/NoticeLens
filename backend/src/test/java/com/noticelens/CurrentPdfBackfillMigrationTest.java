package com.noticelens;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import javax.sql.DataSource;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class CurrentPdfBackfillMigrationTest {
    @Autowired DataSource dataSource;
    @Autowired JdbcTemplate jdbc;

    private Flyway flyway(String schema, String target) {
        return Flyway.configure().dataSource(dataSource)
            .schemas(schema).defaultSchema(schema)
            .locations("classpath:db/migration").target(target).load();
    }

    @Test
    void backfillsCurrentPdfWithoutAddingAnEventRevisionOrDuplicatingVersions() {
        // The schema is isolated from the application and dropped after the test.
        String schema = "qa_pdf_" + UUID.randomUUID().toString().replace("-", "");
        UUID notice = UUID.randomUUID();
        UUID pdf = UUID.randomUUID();
        try {
            flyway(schema, "8").migrate();
            jdbc.update("INSERT INTO " + schema + ".notice_source_pdf VALUES (repeat('a',64), decode('255044462d31','hex')), (repeat('b',64), decode('255044462d32','hex'))");
            jdbc.update("INSERT INTO " + schema + ".reviewed_notice(id,payload) VALUES (?, jsonb_build_object('title','Example','sourcePdfId',repeat('b',64),'events','[]'::jsonb))", notice);
            jdbc.update("INSERT INTO " + schema + ".notice_revision(notice_id,revision_number,payload) VALUES (?,1,jsonb_build_object('title','Example','sourcePdfId',repeat('a',64),'events','[]'::jsonb))", notice);
            // State left by V7, which saw only the original revision.
            jdbc.update("INSERT INTO " + schema + ".document_pdf(id,sha256,content,size_bytes) VALUES (?,repeat('a',64),decode('255044462d31','hex'),6)", pdf);
            jdbc.update("INSERT INTO " + schema + ".document_series(id,title) VALUES (?, 'Example')", notice);
            jdbc.update("INSERT INTO " + schema + ".document_version(series_id,version_number,pdf_id,source_filename) VALUES (?,1,?,'original.pdf')", notice, pdf);

            flyway(schema, "9").migrate();
            flyway(schema, "9").migrate();
            var hashes = jdbc.queryForList("SELECT p.sha256 FROM " + schema + ".document_version v JOIN " +
                schema + ".document_pdf p ON p.id=v.pdf_id WHERE v.series_id=? ORDER BY v.version_number", String.class, notice);
            assertEquals(java.util.List.of("a".repeat(64), "b".repeat(64)), hashes);
            assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM " + schema +
                ".notice_revision WHERE notice_id=?", Integer.class, notice));
        } finally {
            jdbc.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
        }
    }
}
