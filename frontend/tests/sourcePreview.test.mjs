import test, { after } from 'node:test'
import assert from 'node:assert/strict'
import { createServer } from 'vite'
import { createElement } from 'react'
import { renderToStaticMarkup } from 'react-dom/server'

const server = await createServer({ optimizeDeps: { noDiscovery: true, include: [] },
  server: { middlewareMode: true, hmr: false, ws: false }, appType: 'custom' })
after(() => server.close())
const { sourceExcerpt, sourcePageNumber, sourcePdfUrl } = await server.ssrLoadModule('/src/utils/sourcePreview.ts')
const { AlertsCalendar } = await server.ssrLoadModule('/src/components/AlertsCalendar.tsx')
const { calendarFile, buildCampusAlerts } = await server.ssrLoadModule('/src/utils/academicCalendar.ts')
const { filterDashboardForProfile } = await server.ssrLoadModule('/src/utils/studentProfile.ts')

test('shows the relevant evidence or page without dumping the document', () => {
  const text = ['page 1', 'page 2', 'DBMS row', 'x'.repeat(5000)].join('\f')
  assert.equal(sourceExcerpt({ text, sourcePage: '3', evidence: 'DBMS row' }), 'DBMS row')
  assert.equal(sourceExcerpt({ text, sourcePage: '3' }), 'DBMS row')
  assert.equal(sourceExcerpt({ text }), 'page 1')
  assert.equal(sourceExcerpt({ text, evidence: 'x'.repeat(5000) }).length, 4000)
  assert.equal(sourcePageNumber('0'), undefined)
  assert.equal(sourcePdfUrl('../bad', '3'), undefined)
  assert.equal(sourcePdfUrl('a'.repeat(64), '3'), '/api/notices/source-pdf/' + 'a'.repeat(64) + '#page=3')
})

test('calendar counts and selected events obey the student profile', () => {
  const now = new Date()
  const date = [now.getFullYear(), String(now.getMonth() + 1).padStart(2, '0'), String(now.getDate()).padStart(2, '0')].join('-')
  const base = { date, kind: 'exam', source: 'Office', text: '', semester: '5' }
  const notices = [
    { ...base, id: 'a', title: 'DBMS', subject: 'DBMS', branch: 'BT-CSIT' },
    { ...base, id: 'b', title: 'Other branch', subject: 'DBMS', branch: 'BT-CSE' },
    { ...base, id: 'c', title: 'Other subject', subject: 'Networks', branch: 'BT-CSIT' },
  ]
  const html = renderToStaticMarkup(createElement(AlertsCalendar, { notices, profile: { branch: 'CSIT', semester: '5', subjects: ['DBMS'] },
    revisions: [], titles: {}, revisionError: false }))
  assert.match(html, /1 events/)
  assert.match(html, /DBMS/)
  assert.doesNotMatch(html, /Other branch|Other subject/)
  const profile = { branch: 'CSIT', semester: '5', subjects: ['DBMS'] }
  const ics = calendarFile(filterDashboardForProfile(notices, profile), now)
  assert.equal((ics.match(/BEGIN:VEVENT/g) ?? []).length, 1)
  assert.match(ics, /SUMMARY:DBMS/)
  assert.doesNotMatch(ics, /Other branch|Other subject/)
  assert.deepEqual(buildCampusAlerts(notices, [], {}, now, profile).map(alert => alert.title), ['DBMS'])
})
