import test, { after } from 'node:test'
import assert from 'node:assert/strict'
import { createServer } from 'vite'
import { createElement } from 'react'
import { renderToStaticMarkup } from 'react-dom/server'

const server = await createServer({ optimizeDeps: { noDiscovery: true, include: [] }, server: { middlewareMode: true, hmr: false, ws: false }, appType: 'custom' })
after(() => server.close())

const { daysUntil, urgencyFor, sourceUrl } = await server.ssrLoadModule('/src/utils/dashboardDates.ts')
const { StudentDashboard } = await server.ssrLoadModule('/src/components/StudentDashboard.tsx')
const { NoticeReview } = await server.ssrLoadModule('/src/components/NoticeReview.tsx')
const { NoticeUpload } = await server.ssrLoadModule('/src/components/NoticeUpload.tsx')
const { MultiStepLoader } = await server.ssrLoadModule('/src/components/ui/multi-step-loader.tsx')

test('analysis loader identifies the active step and exposes cancellation', () => {
  const props = { loadingStates: [{ text: 'Validate input' }, { text: 'Extract details' }],
    activeStep: 1, onCancel: () => {} }
  const html = renderToStaticMarkup(createElement(MultiStepLoader, { ...props, loading: true }))
  assert.match(html, /role="dialog"/)
  assert.match(html, /aria-current="step"/)
  assert.match(html, /Cancel analysis/)
  assert.match(html, /Extract details/)
  assert.doesNotMatch(renderToStaticMarkup(createElement(MultiStepLoader, { ...props, loading: false })), /role="dialog"/)
})

test('upload provides a reset control that explains saved notices are preserved', () => {
  const html = renderToStaticMarkup(createElement(NoticeUpload))
  assert.match(html, /type="button"[^>]*>Reset analysis workspace<\/button>/)
  assert.match(html, /Saved notices remain unchanged/)
})

test('calendar days and urgency boundaries', () => {
  const today = new Date(2027, 0, 15, 12)
  assert.equal(daysUntil('2027-01-14', today), -1)
  assert.equal(daysUntil('2027-01-15', today), 0)
  assert.equal(daysUntil('2027-01-18', today), 3)
  assert.deepEqual([-1, 0, 3, 4, 7, 8].map(days => urgencyFor(days).label),
    ['Past', 'Today', 'Urgent', 'Soon', 'Soon', 'Upcoming'])
})

test('only web URLs are used as external sources', () => {
  assert.equal(sourceUrl('https://example.edu/notice'), 'https://example.edu/notice')
  assert.equal(sourceUrl('javascript:alert(1)'), undefined)
  assert.equal(sourceUrl('Computer Science Office'), undefined)
})

test('dashboard renders sorted cards and source links', () => {
  const date = new Date()
  const year = date.getFullYear()
  const notices = [
    { id: 'b', title: 'Exam', date: `${year}-12-31`, kind: 'exam', source: 'https://example.edu/notice', text: 'Exam notice' },
    { id: 'a', title: 'Deadline', date: `${year}-01-01`, kind: 'deadline', source: 'Office', text: 'Deadline notice' },
  ]
  const html = renderToStaticMarkup(createElement(StudentDashboard, { notices }))
  assert.match(html, /Student dashboard/)
  assert.match(html, /View source/)
  assert.match(html, /#dashboard-source/)
  assert.match(html, /Exam/)
  assert.match(html, /Deadline/)
})

test('review flags ambiguous dates and offers explicit event types', () => {
  const html = renderToStaticMarkup(createElement(NoticeReview, {
    text: 'Deadline: 01/02/2027',
    source: 'Computer Science Office',
    academicEvents: [{ date: '', kind: 'deadline', reviewIssue: 'Ambiguous numeric date' }],
    issues: ['Ambiguous date: 01/02/2027'],
    academicDetails: [{ label: 'Semester', value: '5' }],
  }))
  assert.match(html, /Ambiguous date: /)
  assert.match(html, /01\/02\/2027/)
  assert.match(html, /Semester/)
  assert.match(html, /Save reviewed notice/)
})

test('structured exam summaries expose academic identity and shift', () => {
  const html = renderToStaticMarkup(createElement(NoticeReview, {
    text: 'Exam notice', source: 'Office', issues: [], academicDetails: [],
    academicEvents: [{ subject: 'Database Systems', paperCode: 'BCS501', branch: 'CSIT',
      semester: '5', date: '2027-03-01', kind: 'exam', startTime: '09:30' }],
  }))
  assert.match(html, /<details open=""/)
  for (const value of ['Database Systems', 'BCS501', 'CSIT', 'Sem 5', '2027-03-01', '09:30']) {
    assert.ok(html.includes(value), value)
  }
})

test('OCR review links the original PDF and requires confirmation before saving', () => {
  const html = renderToStaticMarkup(createElement(NoticeReview, {
    text: 'Exam date: 2027-02-08', source: 'Office', sourcePdfId: 'a'.repeat(64), ocrPages: [3],
    academicEvents: [{ subject: 'Database Management System', date: '2027-02-08', kind: 'exam', sourcePage: '3' }],
    academicDetails: [], issues: [],
  }))
  assert.match(html, /OCR was used on 1 page/)
  assert.match(html, /#page=3/)
  assert.match(html, /Preview source page/)
  assert.match(html, /disabled=""[^>]*>Save reviewed notice/)
})
