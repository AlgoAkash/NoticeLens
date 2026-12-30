import test, { after } from 'node:test'
import assert from 'node:assert/strict'
import { createServer } from 'vite'
const server = await createServer({ optimizeDeps: { noDiscovery: true, include: [] }, server: { middlewareMode: true, hmr: false, ws: false }, appType: 'custom' })
after(() => server.close())
const { eventOverlaps } = await server.ssrLoadModule('/src/utils/workspaceInsights.ts')
const { searchCards, conflictCards, profileQuery } = await server.ssrLoadModule('/src/utils/workspaceApi.ts')

test('search and conflicts retain source evidence and match the exact notice event', () => {
  const card = { id: 'n:exam', eventKey: 'exam', title: 'DBMS', source: 'PDF', text: 'evidence', date: '2027-01-08', kind: 'exam', sourcePage: '3' }
  const cutoff = { ...card, id: 'm:cutoff', eventKey: 'cutoff', kind: 'deadline' }
  assert.equal(searchCards([{ noticeId: 'n', canonicalEventKey: 'exam' }], [card])[0], card)
  const conflict = { first: { noticeId: 'n', eventKey: 'exam' }, second: { noticeId: 'm', eventKey: 'cutoff' }, overlapMinutes: 0, type: 'deadline-during-exam', overlapStart: '2027-01-08T11:00:00', overlapEnd: '2027-01-08T11:00:00' }
  assert.equal(conflictCards([conflict], [card, cutoff])[0].type, 'deadline-during-exam')
  assert.deepEqual(conflictCards([conflict], [card]), [])
  assert.equal(profileQuery({ branch: 'CSIT', semester: '5', subjects: [] }).toString(), 'branch=CSIT&semester=5')
})

test('duplicate exam sittings and multi-day cutoffs produce one warning', () => {
  const exam = { id: 'a', title: 'DBMS', kind: 'exam', paperCode: 'BCS501', examType: 'Theory',
    branch: 'CSIT', semester: '5', date: '2027-01-09', startDate: '2027-01-08', startTime: '23:00', endTime: '02:00' }
  const duplicate = { ...exam, id: 'b' }
  const cutoff = { id: 'c', title: 'Submission', kind: 'deadline', branch: 'CSIT', semester: '5', date: '2027-01-09', startTime: '01:00' }
  const conflicts = eventOverlaps([exam, duplicate, cutoff])
  assert.equal(conflicts.length, 1)
  assert.equal(conflicts[0].type, 'deadline-during-exam')
})
