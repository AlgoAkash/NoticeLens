# Synthetic Demo Notices

**DEMONSTRATION ONLY.** All references, dates and text below are fictional test fixtures, not actual notices from any college. These AI-assisted examples are for NoticeLens development and testing in the local integration database. They must not be used as real academic announcements.

Paste one fenced notice block at a time into NoticeLens's text extraction/review workflow, or export one block per PDF for testing the upload workflow. Manually review extraction candidates before saving; distinguish the publication date from the event deadline. Expected results are acceptance criteria for the integrated product, not claims that the live dashboard already passes each case. Use a test database, not shared or production data.

## 1. SAMPLE-101 — original CSIT deadline

```text
SYNTHETIC DEMO NOTICE — NOT OFFICIAL
Notice reference: SAMPLE-101
Publication date: 29 December 2026
Branch: CSIT
Semester: 5
Category: General
Subject code: BCS501
Subject: Database Management Systems (DBMS)
Event: DBMS exam
Exam date: 8 January 2027
This notice schedules the DBMS examination for CSIT semester 5 students.
```

Expected: after review, save a notice and one ACTIVE deadline dated 2027-01-08. Verify CSIT, semester 5, General, BCS501 and DBMS in the extracted details.

## 2. SAMPLE-106 — explicit revision

```text
SYNTHETIC DEMO NOTICE — NOT OFFICIAL
Notice reference: SAMPLE-106
Publication date: 30 December 2026
Branch: CSIT
Semester: 5
Category: General
Subject code: BCS501
Subject: Database Management Systems (DBMS)
Event: DBMS exam
Revised exam date: 10 January 2027
This notice explicitly replaces SAMPLE-101. The earlier exam date of 8 January 2027 is superseded. The new exam date is 10 January 2027.
```

Expected: after confirmation of the same event/audience and explicit replacement, keep SAMPLE-101 accessible as SUPERSEDED, link the revision, and show only 2027-01-10 as ACTIVE. The original date should remain visible in revision history, not as a second active deadline.

## 3. SAMPLE-105 — ambiguous change, no reference

```text
SYNTHETIC DEMO NOTICE — NOT OFFICIAL
Notice reference: SAMPLE-105
Publication date: 31 December 2026
Branch: CSIT
Semester: 5
Category: General
Subject code: BCS501
Subject: Database Management Systems (DBMS)
Event: DBMS exam
Proposed exam date: 11 January 2027
The department is considering this date. No earlier notice is identified as replaced, and the revised date is not confirmed.
```

Expected: flag NEEDS_REVIEW. The previous confirmed deadline (2027-01-10) remains active. Do not automatically revise based solely on a later publication date or similar subject.

## 4. SAMPLE-104 — independent CSE audience

```text
SYNTHETIC DEMO NOTICE — NOT OFFICIAL
Notice reference: SAMPLE-104
Publication date: 29 December 2026
Branch: CSE
Semester: 5
Category: General
Subject code: BCS501
Subject: Database Management Systems (DBMS)
Event: DBMS exam
Exam date: 9 January 2027
This notice is for CSE semester 5 students only.
```

Expected: after review, save a separate ACTIVE deadline dated 2027-01-09; filtering CSIT semester 5 must not include this notice, even though the event and subject code are the same.

## 5. SAMPLE-107 — missing required date

```text
SYNTHETIC DEMO NOTICE — NOT OFFICIAL
Notice reference: SAMPLE-107
Publication date: 31 December 2026
Branch: CSIT
Semester: 5
Category: General
Subject code: BCS501
Subject: Database Management Systems (DBMS)
Event: DBMS lab submission
Submission deadline: To be announced.
```

Expected: do not confuse the publication date with a deadline. Leave unresolved for review and reject saving a normalized deadline with a null required date.

## Demo checklist

| Test | Action | Expected outcome |
| --- | --- | --- |
| Extract | Upload/paste SAMPLE-101; review dates and academic details | Correct branch, subject, semester and exam deadline |
| Revise | Review and confirm SAMPLE-106 explicitly replacing SAMPLE-101 | One active CSIT deadline; old date preserved |
| Ambiguity | Review SAMPLE-105 | Requires review; active deadline unchanged |
| Audience isolation | Add SAMPLE-104; select CSIT and semester 5 | CSE notice excluded |
| Keyword | Search DBMS; narrow range to 10 Jan 2027 | Confirmed CSIT deadline matches |
| Missing date | Review SAMPLE-107 | No fabricated deadline |
| Duplicate PDF | Upload the exact same PDF bytes twice (if testing PDF workflow) | Duplicate source hash rejected in normalized persistence |
| Persistence | Restart backend against the same integration database | Saved records remain accessible |

The six normalized repository tests and 12-test combined backend suite passed on 29 Dec 2026. Demonstrate these acceptance scenarios manually after the final API and dashboard integration with Akash; note any functionality that remains unintegrated. Keep the demo database separate from actual data.
