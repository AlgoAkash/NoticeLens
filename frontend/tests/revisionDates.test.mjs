import test, { after } from 'node:test'
import assert from 'node:assert/strict'
import { createServer } from 'vite'
const server = await createServer({ optimizeDeps: { noDiscovery: true, include: [] }, server: { middlewareMode: true, hmr: false, ws: false }, appType: 'custom' })
after(() => server.close())
const { compareNoticeEvents, describeEvent } = await server.ssrLoadModule('/src/utils/revisionDates.ts')
const event = (eventKey, fields = {}) => ({ eventKey, subject: 'DBMS', kind: 'exam', date: '2027-03-01', startTime: '09:30', endTime: '12:30', ...fields })

test('matches unique placement actions when eligibility expands', () => {
  const before = ['Registration', 'Online assessment', 'Technical interviews'].map(subject =>
    event('old-' + subject, { kind: 'deadline', subject, branch: 'CSE,CSIT', semester: '7' }))
  const after = before.map(e => ({ ...e, eventKey: 'new-' + e.subject, branch: 'CSE,CSIT,ECE' }))
  after.push(event('verification', { kind: 'deadline', subject: 'Document verification' }))
  const changes = compareNoticeEvents(before, after)
  assert.equal(changes.filter(c => c.status === 'modified').length, 3)
  assert.equal(changes.filter(c => c.status === 'added').length, 1)
})

test('matches by key across reorder, shared dates and repeated paper codes', () => {
  const a = event('CSIT|5|BCS501'), b = event('CSE|5|BCS501')
  const changes = compareNoticeEvents([a,b], [b,a])
  assert.deepEqual(changes.map(c => c.status), ['unchanged','unchanged'])
})
test('classifies date, shift, reporting and venue changes without pairing by date', () => {
  const before = [event('a'),event('b'),event('c'),event('removed')]
  const after = [event('a',{date:'2027-03-02'}), event('b',{startTime:'14:00',endTime:'17:00'}),
    event('c',{date:'2027-03-02',reportingTime:'13:30',venue:'Hall B'}),event('added')]
  const changes = compareNoticeEvents(before,after)
  assert.deepEqual(changes.map(c=>c.status), ['modified','modified','modified','removed','added'])
  assert.deepEqual(changes[2].fields, ['date','reportingTime','venue'])
  assert.match(describeEvent(after[2]), /Hall B/)
})
test('does not silently match ambiguous, duplicate or legacy identities', () => {
  const changes = compareNoticeEvents([event('x'),event('x'),{date:'2027-01-01',kind:'exam'}],
    [event('x'),event('y',{reviewIssue:'Uncertain identity'})])
  assert.equal(changes.filter(c=>c.status==='review').length,3)
  assert.equal(changes.filter(c=>c.status==='modified').length,0)
})
test('handles hundreds of individual exams', () => {
  const a = Array.from({length:480},(_,i)=>event('key-'+i))
  const b = a.slice(0,477).map((e,i)=>i<12?{...e,date:'2027-03-02'}:i<17?{...e,startTime:'10:00'}:i<20?{...e,date:'2027-03-02',startTime:'10:00'}:e)
  b.push(...[480,481,482].map(i=>event('key-'+i)))
  const changes = compareNoticeEvents(a,b)
  assert.equal(changes.filter(c=>c.status==='modified').length,20)
  assert.equal(changes.filter(c=>c.status==='unchanged').length,457)
  assert.equal(changes.filter(c=>c.status==='added').length,3)
  assert.equal(changes.filter(c=>c.status==='removed').length,3)
})
test('flags a possible exam-type identity change for review', () => {
  const common = {branch:'CSIT',semester:'5',paperCode:'BCS501'}
  const changes = compareNoticeEvents([event('regular', {...common,examType:'Regular'})],
    [event('carry', {...common,examType:'Carry over'})])
  assert.equal(changes.length, 1)
  assert.equal(changes[0].status, 'review')
})
