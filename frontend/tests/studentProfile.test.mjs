import test, { after } from 'node:test'
import assert from 'node:assert/strict'
import { createServer } from 'vite'

const server = await createServer({ optimizeDeps: { noDiscovery: true, include: [] },
  server: { middlewareMode: true, hmr: false, ws: false }, appType: 'custom' })
after(() => server.close())
const { validateProfile, matchesStudentProfile, filterDashboardForProfile, revisionEventMatchesProfile,
  readStudentProfile, profileStorageKey, profileSubjectOptions, searchProfileSubjects,
  resolveProfileSubject, subjectOptionValue } = await server.ssrLoadModule('/src/utils/studentProfile.ts')
const { buildCampusAlerts } = await server.ssrLoadModule('/src/utils/academicCalendar.ts')
const profile = { branch: 'BT-CSIT', semester: '5', subjects: ['Database Systems'] }
const exam = { id: 'a', title: 'Database Systems', subject: 'Database Systems', paperCode: 'BCS501',
  branch: 'BT-CSIT', semester: '5', kind: 'exam', date: '2027-03-02', source: 'Office', text: '' }

test('validates and deduplicates profile data', () => {
  assert.deepEqual(validateProfile({ branch: ' BT-CSIT ', semester: '5', subjects: [' DBMS ', 'dbms'] }),
    { branch: 'BT-CSIT', semester: '5', subjects: ['dbms'] })
  assert.equal(validateProfile({ ...profile, semester: '9' }), null)
  assert.equal(validateProfile({ ...profile, branch: '' }), null)
  assert.equal(validateProfile({ ...profile, subjects: [null] }), null)
})

test('filters by audience and subject while retaining general deadlines', () => {
  assert.equal(matchesStudentProfile(exam, profile), true)
  assert.equal(matchesStudentProfile({ ...exam, branch: 'BT-CSE' }, profile), false)
  assert.equal(matchesStudentProfile({ ...exam, semester: '3' }, profile), false)
  assert.equal(matchesStudentProfile({ ...exam, subject: 'Algorithms' }, profile), false)
  assert.equal(matchesStudentProfile(exam, { ...profile, subjects: ['bcs501'] }), true)
  assert.equal(matchesStudentProfile({ ...exam, branch: '' }, profile), false)
  assert.equal(matchesStudentProfile({ kind: 'deadline' }, profile), true)
  assert.equal(matchesStudentProfile(exam, { ...profile, subjects: [] }), true)
  assert.equal(filterDashboardForProfile([{ ...exam, sample: true }, exam], profile).length, 1)
  assert.equal(filterDashboardForProfile([{ ...exam, sample: true }], null).length, 1)
  assert.equal(matchesStudentProfile(exam, { ...profile, branch: 'CSIT', subjects: ['database systems'] }), true)
  assert.equal(matchesStudentProfile({ ...exam, semester: 'Semester 5' }, profile), true)
  assert.equal(matchesStudentProfile(exam, { ...profile, branch: 'CSE' }), false)
})

test('revision alerts use both versions without changing comparison identities', () => {
  const previous = { ...exam, eventKey: 'key', date: '2027-03-01' }
  const revised = { ...previous, date: '2027-03-02' }
  const revision = { noticeId: 'n', number: 2, previousEvents: [previous], currentEvents: [revised] }
  assert.equal(revisionEventMatchesProfile(revised, profile), true)
  const today = new Date(2027, 1, 27)
  assert.equal(buildCampusAlerts([], [revision], {}, today, profile).length, 1)
  assert.equal(buildCampusAlerts([], [revision], {}, today, { ...profile, branch: 'BT-CSE' }).length, 0)
})

test('subject names, codes and DBMS resolve to the same scoped exam', () => {
  const dbms = { ...exam, subject: 'Database Management System' }
  const catalog = profileSubjectOptions([dbms, { ...dbms, branch: 'BT-CSE', paperCode: 'BCS999' },
    { ...dbms, semester: '3', paperCode: 'BCS333' }, dbms], 'CSIT', '5')
  assert.equal(catalog.length, 1)
  for (const query of ['Database Management System', 'BCS501', 'BCS 501', 'DBMS']) {
    assert.equal(searchProfileSubjects(catalog, query).length, 1)
    const option = resolveProfileSubject(catalog, query)
    assert.equal(subjectOptionValue(option), 'BCS501')
    assert.equal(matchesStudentProfile(dbms, { ...profile, subjects: [subjectOptionValue(option)] }), true)
  }
  assert.equal(searchProfileSubjects(catalog, 'database').length, 1)
  assert.equal(resolveProfileSubject(catalog, 'database'), undefined)
  assert.equal(matchesStudentProfile(dbms, { ...profile, subjects: ['DBMS'] }), true)
  assert.equal(matchesStudentProfile({ ...dbms, branch: 'CSE' }, { ...profile, subjects: ['BCS501'] }), false)
})

test('general notices respect multiple branches, semesters and eligibility restrictions', () => {
  const student = { branch: 'BT-CSIT', semester: '5', subjects: ['BCS501'] }
  assert.equal(matchesStudentProfile({ kind: 'deadline', branch: 'CSE,CSIT', semester: '3,5' }, student), true)
  assert.equal(matchesStudentProfile({ kind: 'deadline', branch: 'ALL', semester: '3,5' }, student), true)
  assert.equal(matchesStudentProfile({ kind: 'deadline', branch: 'ALL', semester: '2,4' }, student), false)
  assert.equal(matchesStudentProfile({ kind: 'deadline', eligibility: 'Existing hostel residents' }, student), false)
})

test('subject suggestions work before scope selection and for multi-audience exams', () => {
  const shared = { ...exam, branch: 'BT-CSIT,BT-CSE', semester: 'Semester 3,5' }
  const deadline = { ...exam, kind: 'deadline', subject: 'Registration', paperCode: '' }
  for (const [branch, semester] of [['', ''], ['CSIT', ''], ['', '5'], ['CSE', '5'], ['BT-CSIT', '3']]) {
    const options = profileSubjectOptions([shared, deadline], branch, semester)
    assert.equal(options.length, 1)
    assert.equal(searchProfileSubjects(options, 'database').length, 1)
    assert.equal(searchProfileSubjects(options, 'BCS 501').length, 1)
  }
  assert.equal(profileSubjectOptions([shared], 'IT', '5').length, 0)
  assert.equal(profileSubjectOptions([shared], 'CSIT', '7').length, 0)
})

test('invalid or unavailable browser storage falls back to no profile', () => {
  globalThis.window = { localStorage: { getItem: key => key === profileStorageKey ? JSON.stringify(profile) : null } }
  try {
    assert.deepEqual(readStudentProfile(), profile)
    window.localStorage.getItem = () => '{invalid'
    assert.equal(readStudentProfile(), null)
    window.localStorage.getItem = () => { throw new Error('Storage unavailable') }
    assert.equal(readStudentProfile(), null)
  } finally { delete globalThis.window }
})
