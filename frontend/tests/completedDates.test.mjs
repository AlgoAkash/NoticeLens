import test, { after } from 'node:test'
import assert from 'node:assert/strict'
import { createServer } from 'vite'

const server = await createServer({ optimizeDeps: { noDiscovery: true, include: [] },
  server: { middlewareMode: true, hmr: false, ws: false }, appType: 'custom' })
after(() => server.close())
const { completionKey, groupDashboardDates, readCompletedDates, writeCompletedDates, completedDatesStorageKey } =
  await server.ssrLoadModule('/src/utils/completedDates.ts')

test('completed upcoming exams stay visible after every matching card is checked', () => {
  const exams = Array.from({ length: 6 }, (_, i) => ({ id: 'exam-' + i, date: '2099-02-08' }))
  const keys = []
  for (const exam of exams) {
    keys.push(completionKey(exam))
    const group = groupDashboardDates(exams, keys)
    assert.equal(group.upcoming.length, 6)
    assert.equal(group.upcoming.filter(group.isCompleted).length, keys.length)
  }
  const restored = groupDashboardDates(exams, keys.slice(1))
  assert.equal(restored.isCompleted(exams[0]), false)
  assert.equal(restored.upcoming.length, 6)
})

test('completion distinguishes exams on the same date and rescheduled events', () => {
  const exam = { id: 'notice:exam-a', date: '2027-02-08' }
  assert.notEqual(completionKey(exam), completionKey({ ...exam, id: 'notice:exam-b' }))
  assert.notEqual(completionKey(exam), completionKey({ ...exam, date: '2027-02-09' }))
})

test('completion persists safely and handles unavailable storage', () => {
  const storage = new Map()
  globalThis.window = { localStorage: {
    getItem: key => storage.get(key) ?? null,
    setItem: (key, value) => storage.set(key, value),
  } }
  try {
    assert.deepEqual(readCompletedDates(), [])
    assert.equal(writeCompletedDates(['a']), true)
    assert.deepEqual(readCompletedDates(), ['a'])
    storage.set(completedDatesStorageKey, '{bad')
    assert.deepEqual(readCompletedDates(), [])
    window.localStorage.setItem = () => { throw new Error('Unavailable') }
    assert.equal(writeCompletedDates(['b']), false)
  } finally { delete globalThis.window }
})
