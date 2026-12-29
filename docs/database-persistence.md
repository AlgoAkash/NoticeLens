# Database and Persistence

NoticeLens stores reviewed college notices, deadlines, student audiences and revision history. This document describes Dilip's normalized PostgreSQL/JPA feature-branch implementation, not the final merged API.

## Local setup (Windows / NexusCode)

Requirements: Java 21, Docker Desktop with Compose, PostgreSQL 17 container, and the included Maven wrapper. Open the repository in NexusCode. If .env does not exist, copy .env.example to .env and choose a local database password. Keep .env out of Git. Set JAVA_HOME to your Java 21 installation and ensure its bin directory is on PATH. Use a local development database only, not a shared or production database.

From the repository root, in the NexusCode PowerShell terminal:

```powershell
docker compose up -d --wait postgres
Get-Content .env | ForEach-Object { if ($_ -match '^(POSTGRES_DB|POSTGRES_USER|POSTGRES_PASSWORD|POSTGRES_PORT|DB_HOST)=(.*)$') { [Environment]::SetEnvironmentVariable($Matches[1],$Matches[2],'Process') } }
$env:DB_HOST='127.0.0.1'
$env:JAVA_TOOL_OPTIONS='-Duser.timezone=Asia/Kolkata'
$env:SPRING_FLYWAY_ENABLED='true'
$env:SPRING_JPA_HIBERNATE_DDL_AUTO='validate'
cd backend
.\mvnw.cmd -B -ntp compile
.\mvnw.cmd spring-boot:run '-Dspring-boot.run.arguments=--server.address=127.0.0.1 --server.port=8082'
```

Flyway applies the feature branch's V1 migration. Hibernate validates the mappings instead of generating or deleting tables. If the database already has a different migration history, stop and coordinate before proceeding; do not blindly clean or repair Flyway. Stop the backend with Ctrl+C.

## Schema and relationships

| Table | Purpose | Key constraints |
| --- | --- | --- |
| student_categories | Branch, semester, and category | Unique audience tuple; semester 1–8 |
| notices | Reference, title, filename, source SHA-256, published date, extracted text, creation timestamp | Unique reference and 64-character source hash |
| deadlines | Notice, student audience, event identity, deadline date, page, status and decision reason | Foreign keys; required date; valid status; positive page if supplied; unique notice/audience/event |
| notice_revisions | Connect an old deadline to its replacement with reason and timestamp | Distinct old/new IDs; unique link on each side |

A notice and audience can each have many deadlines. Revision records preserve both versions instead of overwriting history. The partial unique index on active deadlines permits only one ACTIVE deadline for a given event and audience; ordinary indexes support deadline-date and audience queries. States: ACTIVE, SUPERSEDED, NEEDS_REVIEW (default).

The migration lives at backend/src/main/resources/db/migration/V1__create_notice_schema.sql. Four JPA entities and repositories mirror these tables. Repository operations support saving, retrieving by notice reference/hash, retrieving deadlines, and revision lookup. The comparison and review logic must normalize the event and audience, verify an explicit replacement, and confirm the later publication date before superseding a deadline. When a replacement is confirmed, the integrating service should update and flush the old ACTIVE row before inserting the new ACTIVE row inside the same transaction; keep the revision record. Those business decisions belong to the review/API integration, not the filter specification.

## Search and filtering

DeadlineRepository extends JpaSpecificationExecutor. DeadlineSpecification.matching(branch, semester, category, keyword, from, to) combines optional audience, literal case-insensitive keyword (event key, notice title or text) and inclusive date-range filters. Null or blank text means no corresponding filter; null date bounds are open. Semester must be 1–8; reversed date range is rejected. Only ACTIVE deadlines are returned, avoiding unconfirmed or superseded records on the student dashboard. To show upcoming deadlines, pass today's LocalDate as from.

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
.\mvnw.cmd -B -ntp '-Dtest=DeadlineSpecificationTest' test
```

Verified 29 Dec 2026: 6 tests run, 0 failures, 0 errors, 0 skipped. Tests use synthetic unique fixture identifiers and transactional rollback, without deleting existing notices. Tests cover combined audience/keyword/date filters, literal wildcard search, preserving old revisions while only showing the active replacement, invalid semester/date range, duplicate source hash, and missing deadline date. Expected constraint-violation logs during negative tests do not indicate a failed build. See DeadlineSpecificationTest.java for the reproducible fixture logic and assertions.

## Synthetic demo scenarios (not real college notices)

| Ref | Audience | Event | Deadline | Expected result |
| --- | --- | --- | --- | --- |
| SAMPLE-101 | CSIT, sem 5, General | BCS501 DBMS exam | 2027-01-08 | Initially ACTIVE; later SUPERSEDED by explicit revision |
| SAMPLE-106 | CSIT, sem 5, General | BCS501 DBMS exam | 2027-01-10 | ACTIVE after review explicitly replaces SAMPLE-101 |
| SAMPLE-105 | CSIT, sem 5, General | BCS501 DBMS exam | 2027-01-11 | NEEDS_REVIEW without explicit replacement reference |
| SAMPLE-104 | CSE, sem 5, General | BCS501 DBMS exam | 2027-01-09 | Independent audience; excluded by CSIT filter |

A duplicate PDF hash or missing required deadline date must be rejected. Demo dates are invented and do not represent actual college schedules. End-to-end upload/review/revision behavior must be validated after API integration; DB tests validate storage constraints and filtering, not the PDF extraction algorithm.

## Integration checkpoint and AI assistance

The initial database foundation is commit 7d78e9b on dilip/database-setup, published for review in PR #1. Search and tests are isolated on dilip/search-filtering. As checked against main commit a02c6e8, the main branch has its own V1__reviewed_notices.sql and reviewed_notice JSONB API. Both V1 migrations cannot run together. Agree on a forward migration and persistence/API strategy with Akash before merging or modifying shared files, retaining existing records and revision history. Do not merge until the migration conflict is resolved and the combined workflow is tested.

Dilip used AI assistance from NexusCode AI and ChatGPT for schema, Java entity/repository, filter, test and documentation drafts. Changes were reviewed inside NexusCode; compilation, schema validation, startup and the six local integration tests were verified. Cross-branch integration, final demo and submission remain pending team review.

