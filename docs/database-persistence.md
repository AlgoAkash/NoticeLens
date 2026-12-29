# Database and Persistence

NoticeLens stores reviewed college notices, deadlines, student audiences and revision history. This document describes Dilip's normalized PostgreSQL/JPA contribution and its integration checkpoint with the team's existing reviewed-notice APIs.

## Local setup (Windows / NexusCode)

Requirements: Java 21, Docker Desktop with Compose, PostgreSQL 17, and the included Maven wrapper. Open the repository in NexusCode. If .env does not exist, copy .env.example to .env and choose a local database password. Keep .env out of Git. Set JAVA_HOME to your Java 21 installation and ensure its bin directory is on PATH. Use a local development database only.

If you previously ran the normalized schema as Flyway V1 on the feature branch, do not reuse that database with the new V1-V3 migrations. Create a separate empty local database using the existing local PostgreSQL container and user; do not clean, repair or delete the original database. Dilip's local test database noticelens_integration_20261229 has already been created; noticelens_local remains intact. Other developers should use their own equivalent local database name.

From the repository root, in the NexusCode PowerShell terminal:

```powershell
docker compose up -d --wait postgres
Get-Content .env | ForEach-Object { if ($_ -match '^(POSTGRES_DB|POSTGRES_USER|POSTGRES_PASSWORD|POSTGRES_PORT|DB_HOST)=(.*)$') { [Environment]::SetEnvironmentVariable($Matches[1],$Matches[2],'Process') } }
$env:POSTGRES_DB='noticelens_integration_20261229'
$env:DB_HOST='127.0.0.1'
$env:JAVA_TOOL_OPTIONS='-Duser.timezone=Asia/Kolkata'
$env:SPRING_FLYWAY_ENABLED='true'
$env:SPRING_JPA_HIBERNATE_DDL_AUTO='validate'
cd backend
.\mvnw.cmd -B -ntp clean compile
.\mvnw.cmd spring-boot:run '-Dspring-boot.run.arguments=--server.address=127.0.0.1 --server.port=8082'
```

Use an existing local integration database with compatible migration history before running these commands. The clean build removes stale generated resources, not database contents. Flyway applies V1-V3; Hibernate validates mappings instead of generating or deleting tables. Stop the backend with Ctrl+C.

## Schema and relationships

| Table | Purpose | Key constraints |
| --- | --- | --- |
| student_categories | Branch, semester, and category | Unique audience tuple; semester 1-8 |
| notices | Reference, title, filename, source SHA-256, published date, extracted text, creation timestamp | Unique reference and 64-character source hash |
| deadlines | Notice, student audience, event identity, deadline date, page, status and decision reason | Foreign keys; required date; valid status; positive page if supplied; unique notice/audience/event |
| notice_revisions | Connect an old deadline to its replacement with reason and timestamp | Distinct old/new IDs; unique link on each side |

A notice and audience can each have many deadlines. Revision records preserve both versions instead of overwriting history. The partial unique index permits only one ACTIVE deadline for a given event and audience; ordinary indexes support date and audience queries. States: ACTIVE, SUPERSEDED, NEEDS_REVIEW (default).

Migration files in backend/src/main/resources/db/migration:

- V1__reviewed_notices.sql: team's reviewed_notice JSONB table.
- V2__create_notice_schema.sql: four normalized tables above, renamed from the original feature branch V1 to avoid a duplicate Flyway version.
- V3__notice_revisions.sql: team's notice_revision JSONB history (distinct from normalized notice_revisions).

Four JPA entities and repositories mirror the normalized tables. Repository operations support saving, retrieving by notice reference/hash, retrieving deadlines, and revision lookup. Before superseding, the review logic must normalize the event and audience, verify an explicit replacement, and confirm the later publication date. For a confirmed replacement, the integrating service should update and flush the old ACTIVE row before inserting the new ACTIVE row inside the same transaction, retaining the revision record. Business decisions belong to the review/API integration, not the filter specification.

## Search and filtering

DeadlineRepository extends JpaSpecificationExecutor. DeadlineSpecification.matching(branch, semester, category, keyword, from, to) combines optional audience, literal case-insensitive keyword (event key, notice title or text) and inclusive date-range filters. Null or blank text means no corresponding filter; null date bounds are open. Semester must be 1-8; reversed date range is rejected. Only ACTIVE deadlines are returned, avoiding unconfirmed or superseded records when this query is used. For upcoming deadlines, pass today's LocalDate as from.

Example repository usage inside a read-only transactional service (illustrative; not a REST endpoint):

```java
var matches = deadlineRepository.findAll(
    DeadlineSpecification.matching("CSIT", (short) 5, "General", "DBMS",
        LocalDate.now(), null),
    Sort.by("deadlineDate").ascending());
```

Use a DTO for the API response; related entities are lazy-loaded and open-in-view is disabled. Coordinate the DTO and controller contract with Akash before modifying shared APIs.

## Integration tests and verified result

With PostgreSQL running and the environment above loaded, stop the backend if running and execute from backend:

```powershell
.\mvnw.cmd -B -ntp clean test
```

Verified 29 Dec 2026, 19:31 IST on the combined search branch: **12 tests run, 0 failures, 0 errors, 0 skipped**. The suite comprises 4 PdfExtractionTest, 2 TextExtractionControllerTest and 6 DeadlineSpecificationTest tests. All three Flyway migrations succeeded on the isolated integration database and Hibernate schema validation succeeded.

Dilip's six repository tests use synthetic unique fixture identifiers and transactional rollback, without deleting existing notices. Tests cover combined audience/keyword/date filters, literal wildcard search, preserving old revisions while only showing the active replacement, invalid semester/date range, duplicate source hash, and missing deadline date. Expected constraint-violation logs during negative tests do not indicate a failed build. See DeadlineSpecificationTest.java for reproducible fixture logic and assertions.

## Synthetic demo scenarios (not real college notices)

| Ref | Audience | Event | Deadline | Expected result |
| --- | --- | --- | --- | --- |
| SAMPLE-101 | CSIT, sem 5, General | BCS501 DBMS exam | 2027-01-08 | Initially ACTIVE; later SUPERSEDED by explicit revision |
| SAMPLE-106 | CSIT, sem 5, General | BCS501 DBMS exam | 2027-01-10 | ACTIVE after review explicitly replaces SAMPLE-101 |
| SAMPLE-105 | CSIT, sem 5, General | BCS501 DBMS exam | 2027-01-11 | NEEDS_REVIEW without explicit replacement reference |
| SAMPLE-104 | CSE, sem 5, General | BCS501 DBMS exam | 2027-01-09 | Independent audience; excluded by CSIT filter |

A duplicate PDF hash or missing required deadline date must be rejected. Demo dates are invented and do not represent actual college schedules. End-to-end upload/review/revision behavior must be validated after API integration; DB tests validate storage constraints and filtering, not PDF extraction.

## Integration checkpoint and AI assistance

The initial database foundation is commit 7d78e9b on dilip/database-setup. Akash renumbered the normalized migration in commit 9b236bf and merged PR #1 in 7ebb6a3. Dilip pushed search/test and documentation commits a0b3ca5 and 633f8f3 on dilip/search-filtering. Main commit d1c2ad1 was merged locally into that feature branch in 163e346 and the combined backend tests passed on a new integration database. The older local database was preserved.

The normalized repository filter is not yet wired into Akash's live reviewed_notice JSONB saving/dashboard API. Coordinate the API contract and final end-to-end demo with Akash; do not alter shared APIs or merge the search branch into main without review.

Dilip used AI assistance from NexusCode AI and ChatGPT for schema, Java entity/repository, filter, test and documentation drafts and this documentation update. Changes were reviewed in NexusCode; verified results include compilation, schema validation, prior backend startup, the six local repository tests and the subsequent full 12-test backend suite. Final API integration, demo and submission remain pending team coordination.
