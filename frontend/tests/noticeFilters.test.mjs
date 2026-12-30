import test, { after } from 'node:test'
import assert from 'node:assert/strict'
import { createServer } from 'vite'
import { createElement } from 'react'
import { renderToStaticMarkup } from 'react-dom/server'

const server = await createServer({ optimizeDeps: { noDiscovery: true, include: [] }, server: { middlewareMode: true, hmr: false, ws: false }, appType: 'custom' })
after(() => server.close())
const { filterNotices, NoticeFilters } = await server.ssrLoadModule('/src/components/NoticeFilters.tsx')
const empty = { query: '', branch: '', semester: '', category: '', from: '', to: '' }
const notices = [
  { id: '1', title: 'Database exam', source: 'CS office', text: 'Final examination', details: [{ label: 'Department', value: 'Computer Science' }, { label: 'Semester', value: '5' }, { label: 'Category', value: 'Academic' }], events: [{ date: '2027-02-10', kind: 'exam' }], unresolvedDates: [] },
  { id: '2', title: 'Project submission', source: 'EE office', text: 'Submit report', details: [{ label: 'Branch', value: 'Electrical' }, { label: 'Semester', value: '3' }], events: [{ date: '2027-02-12', kind: 'deadline' }], unresolvedDates: [] },
]

test('combines text, branch, semester, category and inclusive date filters', () => {
  assert.deepEqual(filterNotices(notices, { ...empty, query: ' DATABASE ', branch: 'computer science', semester: '5', category: 'academic', from: '2027-02-10', to: '2027-02-10' }).map(n => n.id), ['1'])
  assert.equal(filterNotices(notices, { ...empty, branch: 'Electrical', semester: '5' }).length, 0)
})

test('uses event kind as category when no category was reviewed', () => {
  assert.deepEqual(filterNotices(notices, { ...empty, category: 'Deadline' }).map(n => n.id), ['2'])
  assert.equal(filterNotices(notices, { ...empty, from: '2027-02-11', to: '2027-02-11' }).length, 0)
  assert.equal(filterNotices(notices, empty).length, 2)
})

test('renders accessible filter controls and result count', () => {
  const html = renderToStaticMarkup(createElement(NoticeFilters, { notices, children: visible => createElement('p', null, visible.length) }))
  for (const label of ['Search notices', 'branch', 'semester', 'category', 'From date', 'To date', 'Clear filters', '2 of 2 notices']) assert.ok(html.includes(label))
})

test('combines subject and academic filters on the same event', () => {
  const multi = [{ id: '3', title: 'Schedule', source: 'Office', text: '', details: [], unresolvedDates: [], events: [
    { date: '2027-02-10', kind: 'exam', subject: 'Database Systems', branch: 'CSIT', semester: '5', category: 'Exam' },
    { date: '2027-02-11', kind: 'deadline', subject: 'Exam form', branch: 'ECE', semester: '3', category: 'Exam form' },
  ] }]
  assert.equal(filterNotices(multi, { ...empty, branch: 'CSIT', semester: '5', category: 'Exam', subject: 'Database Systems' }).length, 1)
  assert.equal(filterNotices(multi, { ...empty, branch: 'CSIT', category: 'Exam form' }).length, 0)
  assert.equal(filterNotices(multi, { ...empty, branch: 'ECE', from: '2027-02-10', to: '2027-02-10' }).length, 0)
})

test('does not borrow another audience from notice metadata for a structured event', () => {
  const notice = { id:'4', title:'Mixed', source:'Office', text:'', details:[{label:'Branch',value:'CSIT'}],
    unresolvedDates:[], events:[{eventKey:'series|exam|unknown',date:'2027-02-10',kind:'exam',subject:'DBMS'}] }
  assert.equal(filterNotices([notice], {...empty,branch:'CSIT'}).length,0)
})
