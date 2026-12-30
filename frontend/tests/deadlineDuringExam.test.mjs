import test, { after } from 'node:test'
import assert from 'node:assert/strict'
import { createServer } from 'vite'
const server = await createServer({ optimizeDeps: { noDiscovery: true, include: [] }, server: { middlewareMode: true, hmr: false, ws: false }, appType: 'custom' })
after(() => server.close())
const { deadlineDuringExam } = await server.ssrLoadModule('/src/utils/deadlineDuringExam.ts')

test('a cutoff inside an exam needs no duration and respects audience and boundaries', () => {
  const exam = { id: 'exam', kind: 'exam', date: '2027-02-08', startTime: '09:30', endTime: '12:30', branch: 'CSIT', semester: '5' }
  const deadline = { id: 'submission', kind: 'deadline', date: exam.date, startTime: '11:00', branch: 'CSIT', semester: '5' }
  const deadlines = [deadline, { ...deadline, id: 'start', startTime: '09:30' },
    { ...deadline, id: 'end', startTime: '12:30' }, { ...deadline, id: 'other', branch: 'ECE' },
    { ...deadline, id: 'unknown', startTime: undefined }, { ...deadline, id: 'all', branch: 'ALL' }]
  const conflicts = deadlineDuringExam([exam], deadlines)
  assert.deepEqual(conflicts.map(c => c.second.id), ['submission', 'start', 'all'])
  assert.ok(conflicts.every(c => c.type === 'deadline-during-exam' && c.minutes === 0))
})
