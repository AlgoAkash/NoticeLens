import test, { after } from 'node:test'
import assert from 'node:assert/strict'
import { createServer } from 'vite'
import { createElement } from 'react'
import { renderToStaticMarkup } from 'react-dom/server'

const server = await createServer({ server: { middlewareMode: true, hmr: false, ws: false }, appType: 'custom' })
after(() => server.close())

const { daysUntil, urgencyFor, sourceUrl } = await server.ssrLoadModule('/src/utils/dashboardDates.ts')
const { StudentDashboard } = await server.ssrLoadModule('/src/components/StudentDashboard.tsx')
const { NoticeReview } = await server.ssrLoadModule('/src/components/NoticeReview.tsx')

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
  assert.match(html, /https:\/\/example.edu\/notice/)
  assert.match(html, /#dashboard-source/)
  assert.match(html, /Exam/)
  assert.match(html, /Deadline/)
})

test('review flags ambiguous dates and offers explicit event types', () => {
  const html = renderToStaticMarkup(createElement(NoticeReview, {
    text: 'Deadline: 01/02/2027',
    source: 'Computer Science Office',
    dates: [],
    academicDetails: [{ label: 'Semester', value: '5' }],
    onConfirm() {},
  }))
  assert.match(html, /Ambiguous date: /)
  assert.match(html, /01\/02\/2027/)
  assert.match(html, /Semester/)
  assert.match(html, /Save reviewed notice/)
})
