# Dashboard integration plan and regression report

Date: 30 December 2026
Base: main commit 39280c8 (includes UI update 42a4996)
Branch: dilip/dashboard-integration
Status: QA completed; integration proposal only, pending team coordination.

## Verified baseline

- PostgreSQL 17, Flyway V1-V3 and Hibernate schema validation succeeded in the isolated local integration database.
- Backend: 15/15 automated tests passed. Frontend: 10/10 automated tests passed.
- Dashboard and revision API returned HTTP 200. Previously saved DBMS exam (10 January 2027) appeared after refreshing the new UI.
- Live filters: CSIT, semester 5, Exam, DBMS and 10 January matched one notice; 9 January matched none. Event-level category overrides notice-level category.
- API rejected missing title, missing event date, invalid date and invalid event kind with HTTP 400.

## PDF and revision regression findings

All checks used fictional fixtures or clearly labeled synthetic records; no official college dates were used.

| Test | Expected | Observed |
| --- | --- | --- |
| Mini V1: 4 CSIT + 4 CSE exams | 8 structured exams | 5 unique generic dates, 0 structured exams |
| Mini V2 | 8 structured exams, changed dates/timings | 8 generic dates, 0 structured exams |
| 480-row V1 and V2 | 480 unique identities per version | 480 each; subject and date matched extracted source rows |
| 480-row revision | 15 date changes, 3 removed, 3 added | Current date-set comparison reported only two added dates (6 and 7 March) |
| Timing comparison | 8 timing changes, including 5 timing-only | Timing is absent from structured events |
| Same notice UUID retry | No extra revision | Pass; history remained one version |
| Identical content, different UUID | Detect duplicate source | Accepted as another notice; gap |
| Two exams on same date, move only one | Both exams preserved, accurate change | History preserved both; dashboard reported new date only |

The two larger datesheet files also extracted successfully (1046 and 1023 structured events respectively). Those counts are observations, not proof of full correctness or completeness. The 480-row comparison used branch, semester and paper code to match exam identities; the raw extracted text was checked separately for date, subject and timing. The mini fixture places subject and date on separate lines and repeats paper codes across branches.

## Proposed data mapping

Current reviewed_notice and notice_revision store reviewed JSONB payloads and their history. The normalized notices, deadlines, student_categories and notice_revisions from V2 are currently separate. DeadlineSpecification matches ACTIVE deadlines but is not connected to the live dashboard save/read path.

Keep reviewed JSONB as the canonical review/history data initially. Build a transactional, idempotent normalized search projection from confirmed events, linked to the reviewed notice UUID and revision number. Do not replace the existing read path until the projection is complete and verified.

- Notice: stable reviewed UUID plus revision identity, title, source reference, extracted text, publication date where known.
- Student category: canonical branch, valid semester and event category; use event fields first, then reviewed notice defaults. Leave incomplete audience data unresolved, never invent values.
- Deadline/event: stable identity scoped to the logical notice, branch, semester, paper code and kind (explicit identity/manual review where a paper code is absent); date, subject and timing where confirmed. Do not treat date as identity.
- Preserve old events and mark superseded/removed only after explicit confirmed revision. Keep unrelated same-day exams active and avoid automatic matching of ambiguous records.
- Publication date is optional in the existing UI; normalized schema currently requires it. Raw PDF SHA-256 is not carried through the reviewed API. Do not invent the date or mislabel a text/payload fingerprint as a PDF hash. Title length limits also differ (300 vs 255). Agree on field contracts and a forward-compatible V4 migration before implementation.
- Backfill existing reviewed records safely and verify counts/history. Missing or unstructured fields must remain visible in the current review path, not silently disappear from the dashboard.

## Implementation checklist (pending)

1. Coordinate the event identity, time fields, optional fields, source hash and storage/read contract with Akash. Confirm the latest branch before editing any shared files.
2. Add a new migration and separate mapping service; do not modify previously applied migrations V1-V3. Make normalized writes and revision history atomic and repeat-safe.
3. Add server-side filters for branch, semester, category, subject, keyword and inclusive date range. Preserve existing API response compatibility or agree on a versioned endpoint.
4. Test duplicate content, same-day exams, missing fields, ambiguous revisions, legacy data backfill, rollback and dashboard result parity. Rerun backend/frontend tests against an isolated database.
5. Review with Akash, commit modular changes to the feature branch, then open a PR. No merge or production migration without coordination.

AI assistance: AI helped analyze local extraction/API results, compare synthetic records and draft this report in NexusCode. Results are based on actual local executions; proposed integration has not been implemented.
