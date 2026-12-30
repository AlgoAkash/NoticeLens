# NoticeLens | Mixed Campus QA Pack

All documents are fictional, not official notices. Tests are proposed acceptance criteria; no NoticeLens execution is claimed. Use a clean test database/workspace; do not mix with real deadlines. Times are IST.

## Recommended run order

1. Upload 01, then 16 before the revision: confirm duplicate suppression. Upload 02 and compare with 01.
2. Upload 03 > 04, 05 > 06 and 07 > 08; check partial and full revisions separately.
3. Set profile to CSIT semester 5; upload 09. Compare dashboard, calendar, alerts and ICS export with the same filter.
4. Upload 10 and 11; confirm OCR or explicit partial/unsupported result.
5. Upload 12–15; check conflicts, ambiguity, no deadlines and date normalization.
6. For every event, open source, confirm the precise evidence page, save/reload and reset analysis without deleting saved notices.

## Expected results by file

### 01_placement_original.pdf
Reference: TPC/2027/014

| Event | Date | Time IST | Audience | Page | State |
|---|---|---|---|---|---|
| Registration | 2027-01-09 | 17:00 | CSE and CSIT, semester 7 | 1 | active |
| Assessment | 2027-01-12 | 10:00-11:00 | CSE and CSIT, semester 7 | 1 | active |
| Interviews | 2027-01-15 | 09:30-12:30 | CSE and CSIT, semester 7 | 1 | active |

- Extract three actionable events, not the issue date or historical orientation.
- Do not show this drive to CSIT semester 5.

### 02_placement_revised.pdf
Reference: TPC/2027/014-R1 | Full revision of 01

| Event | Date | Time IST | Audience | Page | State |
|---|---|---|---|---|---|
| Registration | 2027-01-10 | 17:00 | CSE and CSIT, semester 7; ECE, semester 7 | 1 | active |
| Assessment | 2027-01-12 | 14:00-15:00 | CSE and CSIT, semester 7; ECE, semester 7 | 1 | active |
| Interviews | 2027-01-15 | 09:30-12:30 | CSE and CSIT, semester 7; ECE, semester 7 | 1 | active |
| Document verification | 2027-01-14 | 11:00-12:00 | CSE and CSIT, semester 7; ECE, semester 7 | 1 | active |

- Registration date changed; assessment time and venue changed; interviews unchanged in date/time; verification added.
- Eligibility expands to ECE semester 7; preserve history.

### 03_scholarship_original.pdf
Reference: SWO/2027/005

| Event | Date | Time IST | Audience | Page | State |
|---|---|---|---|---|---|
| Applications close | 2027-01-20 | 23:59 | All branches, semesters 3 and 5 | 1 | active |
| Document submission | 2027-01-23 | 10:00-16:00 | All branches, semesters 3 and 5 | 1 | active |
| Provisional list | 2027-01-30 | — | All branches, semesters 3 and 5 | 1 | active |

- Identify three different milestones; date-only provisional list is not a timed deadline.

### 04_scholarship_addendum.pdf
Reference: SWO/2027/005-A | Partial amendment of 03; read together

| Event | Date | Time IST | Audience | Page | State |
|---|---|---|---|---|---|
| Applications close | 2027-01-27 | 23:59 | All branches, semesters 3 and 5 | 1 | active |
| Document submission | 2027-01-23 | 10:00-16:00 | All branches, semesters 3 and 5 | — | inherited |
| Provisional list | 2027-01-30 | — | All branches, semesters 3 and 5 | — | inherited |

- Detect a partial revision: application cutoff changes to Jan 27.
- Retain Jan 23 submission and Jan 30 provisional list; old cutoff is evidence, not an active event.
- Warn if document submission precedes revised application cutoff; humans should verify.

### 05_fee_original.pdf
Reference: ACC/2027/031

| Event | Date | Time IST | Audience | Page | State |
|---|---|---|---|---|---|
| Normal fee | 2027-02-02 | 23:59 | All branches; semesters 2, 4, 6, 8 | 1 | active |
| Late fee | 2027-02-05 | 23:59 | All branches; semesters 2, 4, 6, 8 | 1 | active |
| Course registration | 2027-02-07 | 18:00 | All branches; semesters 2, 4, 6, 8 | 1 | active |

- Three milestones; rupee amounts and year are not dates.

### 06_fee_revised.pdf
Reference: ACC/2027/031-R1 | Full revision of 05

| Event | Date | Time IST | Audience | Page | State |
|---|---|---|---|---|---|
| Normal fee | 2027-02-05 | 23:59 | All branches; semesters 2, 4, 6, 8 | 1 | active |
| Late fee | — | — | All branches; semesters 2, 4, 6, 8 | 1 | cancelled |
| Course registration | 2027-02-07 | 18:00 | All branches; semesters 2, 4, 6, 8 | 1 | active |

- One date change, one cancelled event, one unchanged event.
- Cancelled late fee must not trigger reminders; old Feb 2 date is historical.

### 07_department_submission_original.pdf
Reference: CSE/2027/019

| Event | Date | Time IST | Audience | Page | State |
|---|---|---|---|---|---|
| Abstract submission | 2027-01-19 | 16:00 | CSIT, semester 5 | 1 | active |
| Prototype review | 2027-01-22 | 10:00-11:30 | CSIT, semester 5 | 1 | active |
| Abstract submission | 2027-01-19 | 16:00 | CSE, semester 5 | 1 | active |
| Prototype review | 2027-01-22 | 10:00-11:30 | CSE, semester 5 | 1 | active |
| Abstract submission | 2027-01-19 | 16:00 | CSIT, semester 3 | 2 | active |
| Prototype review | 2027-01-22 | 12:00-13:00 | CSIT, semester 3 | 2 | active |

- Six independent events despite repeated dates and titles.
- CSIT semester 5 sees exactly two; source page 1. CSIT semester 3 sees exactly two; source page 2.

### 08_department_submission_revised.pdf
Reference: CSE/2027/019-R1 | Full revision of 07

| Event | Date | Time IST | Audience | Page | State |
|---|---|---|---|---|---|
| Abstract submission | 2027-01-19 | 16:00 | CSE, semester 5 | 1 | active |
| Prototype review | 2027-01-22 | 10:00-11:30 | CSE, semester 5 | 1 | active |
| Abstract submission | 2027-01-20 | 16:00 | CSIT, semester 5 | 1 | active |
| Prototype review | 2027-01-22 | 11:00-12:30 | CSIT, semester 5 | 1 | active |
| Abstract submission | 2027-01-19 | 16:00 | CSIT, semester 3 | 2 | active |
| Prototype review | 2027-01-22 | 12:00-13:00 | CSIT, semester 3 | 2 | active |

- Exactly two modified events (CSIT sem 5), four unchanged.
- Reordering branch sections must not produce false additions/removals.

### 09_workshop_conflicts.pdf
Reference: IEC/2027/017

| Event | Date | Time IST | Audience | Page | State |
|---|---|---|---|---|---|
| Industry skills workshop | 2027-01-22 | 11:30-13:00 | CSIT, semester 5 | 1 | active |
| Mentor session | 2027-01-22 | 13:00-14:00 | CSIT, semester 5 | 1 | active |
| Electronics workshop | 2027-01-22 | 11:30-13:00 | ECE, semester 3 | 1 | active |
| Career talk | 2027-01-23 | 10:00-11:00 | CSIT, semester 5 | 1 | active |

- After 08 is active, CSIT sem 5 prototype review 11:00-12:30 conflicts with industry workshop 11:30-13:00 (60 minutes).
- 13:00 mentor session exactly touches workshop end: no overlap.
- ECE session must not be a personal conflict for CSIT profile.

### 10_hostel_scanned.pdf
Reference: HST/2027/008

| Event | Date | Time IST | Audience | Page | State |
|---|---|---|---|---|---|
| Renewal form | 2027-02-03 | 18:00 | Existing hostel residents | 1 | active |
| Room allotment | 2027-02-06 | — | Existing hostel residents | 1 | active |
| Key collection | 2027-02-08 | 09:00-12:00 | Existing hostel residents | 1 | active |

- Image-only PDF: OCR should recover three milestones; if unavailable, clearly report scan and do not fabricate results.
- Hostel-resident condition must remain visible; do not imply every student is eligible.

### 11_hybrid_library_notice.pdf
Reference: LIB/2027/012

| Event | Date | Time IST | Audience | Page | State |
|---|---|---|---|---|---|
| Book return | 2027-02-09 | 16:00 | All branches, semester 8 | 1 | active |
| No-dues collection | 2027-02-12 | 10:00-15:00 | All branches, semester 8 | 2 | active |
| Dispute resolution | 2027-02-13 | 11:00-14:00 | All branches, semester 8 | 2 | active |

- Page 1 is selectable text; page 2 needs OCR.
- Target three events across both pages. Without OCR, explicitly indicate incomplete extraction for page 2.

### 12_conflicting_notice.pdf
Reference: OSA/2027/020

| Event | Date | Time IST | Audience | Page | State |
|---|---|---|---|---|---|
| Registration | — | 18:00 | All students | 1 | needs_review |
| Orientation | 2027-01-28 | 10:00 | All students | 1 | active |

- Do not pick a registration deadline silently. Flag conflicting Jan 24/26 as one unresolved event; orientation remains valid.

### 13_relative_and_missing_dates.pdf
Reference: IRO/2027/003

| Event | Date | Time IST | Audience | Page | State |
|---|---|---|---|---|---|
| Information session | 2027-01-18 | 15:00-16:00 | All branches, semesters 5 and 7 | 1 | active |
| Expression of interest | — | — | All branches, semesters 5 and 7 | 1 | needs_review |
| Interviews | — | — | All branches, semesters 5 and 7 | 1 | TBD |

- One explicit scheduled event; relative cutoff needs review (do not invent working-day calendar).
- Interviews TBD should not become a dated alert.

### 14_policy_no_deadlines.pdf
Reference: REG/2027/002

- Zero actionable dated events. Publication/background dates, fees and phone extensions must not become calendar entries.

### 15_undated_multiformat.pdf
Reference: SPC/2027/006

| Event | Date | Time IST | Audience | Page | State |
|---|---|---|---|---|---|
| Basketball trials | 2027-02-15 | 09:00-10:30 | All branches, semesters 3 and 5 | 1 | active |
| Badminton trials | 2027-02-16 | 14:00-15:30 | All branches, semesters 3 and 5 | 1 | active |
| Table tennis trials | 2027-02-17 | 11:00-12:00 | All branches, semesters 3 and 5 | 1 | active |

- Three formats should normalize consistently. Missing publication date must remain null, not today or an event date.

### 16_duplicate_placement_renamed.pdf
Reference: TPC/2027/014 | Exact byte-for-byte copy of 01, different filename

- Upload after 01. Reject or reuse existing notice without creating duplicate events.
- Do not mistake filename changes for revisions.

## Record results
For each check, record PASS / FAIL / NOT IMPLEMENTED, actual result, screenshot, module and Git commit. A missing future feature is not a regression; unexpected dates, wrong student audience, lost evidence and incorrect revisions are high-priority defects.
