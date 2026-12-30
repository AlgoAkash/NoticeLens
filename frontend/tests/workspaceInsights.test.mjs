import test, { after } from 'node:test'
import assert from 'node:assert/strict'
import { createServer } from 'vite'
const server = await createServer({ optimizeDeps: { noDiscovery: true, include: [] }, server: { middlewareMode: true, hmr: false, ws: false }, appType: 'custom' })
after(() => server.close())
const { eventClass, searchEvents, eventOverlaps, weeklyEvents } = await server.ssrLoadModule('/src/utils/workspaceInsights.ts')
const base = { kind: 'exam', title: 'DBMS', date: '2027-02-08', branch: 'CSIT', semester: '5', startTime: '09:30', endTime: '12:30', source: 'University' }
test('classifies and searches across normalized event fields', () => {
  const events = [{ ...base, id: 'a', paperCode: 'BCS501' }, { ...base, id: 'b', kind: 'date', title: 'Technical interview' }]
  assert.equal(eventClass(events[1]), 'Interview')
  assert.equal(searchEvents(events, 'bcs501 csit', 'Exam').length, 1)
  assert.equal(searchEvents(events, 'technical', 'Exam').length, 0)
})
test('reports exact overlaps only for matching audiences', () => {
  const events = [{ ...base, id: 'a' }, { ...base, id: 'b', title: 'Algorithms', startTime: '11:00', endTime: '13:00' },
    { ...base, id: 'c', branch: 'CSE' }]
  const overlaps = eventOverlaps(events)
  assert.equal(overlaps.length, 1)
  assert.equal(overlaps[0].minutes, 90)
})
test('weekly digest uses a seven day window', () => {
  const events = [{ ...base, id: 'a' }, { ...base, id: 'b', date: '2027-02-15' }]
  assert.equal(weeklyEvents(events, new Date(2027, 1, 8)).upcoming.length, 1)
})
test('scheduled project demos participate in conflicts without becoming deadlines', () => {
  const events = [
    { ...base, id: 'exam' },
    { ...base, id: 'demo', kind: 'date', title: 'Project demo', category: 'Session', startTime: '11:30', endTime: '12:30' },
    { ...base, id: 'mentor', kind: 'date', title: 'Mentoring session', category: 'Session', startTime: '12:00', endTime: '13:00' },
    { ...base, id: 'result', kind: 'date', title: 'Final results', category: 'Results' },
  ]
  assert.equal(eventClass(events[1]), 'Scheduled')
  assert.equal(eventClass(events[3]), 'Other')
  assert.deepEqual(eventOverlaps(events).map(o => o.minutes), [60, 30, 30])
})
test('warns for submission cutoffs within an exam without requiring a duration', () => {
  const exam = { ...base, id: 'exam' }
  const deadline = { ...base, id: 'submission', kind: 'deadline', title: 'Lab submission',
    startTime: '11:00', endTime: undefined }
  const events = [exam, deadline, { ...deadline, id: 'end', startTime: '12:30' },
    { ...deadline, id: 'start', startTime: '09:30' }, { ...deadline, id: 'other', branch: 'ECE' },
    { ...deadline, id: 'unknown', startTime: undefined }, { ...deadline, id: 'all', branch: 'ALL' }]
  const conflicts = eventOverlaps(events)
  assert.deepEqual(conflicts.map(c => c.second.id), ['submission', 'start', 'all'])
  assert.ok(conflicts.every(c => c.type === 'deadline-during-exam'))
})
