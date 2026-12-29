import test, { after } from 'node:test'
import assert from 'node:assert/strict'
import { createServer } from 'vite'

const server = await createServer({ server: { middlewareMode: true, hmr: false, ws: false }, appType: 'custom' })
after(() => server.close())
const { compareNoticeDates } = await server.ssrLoadModule('/src/utils/revisionDates.ts')
const event = (date, kind = 'deadline') => ({ date, kind })

test('identifies a rescheduled deadline and ignores unchanged dates', () => {
  assert.deepEqual(compareNoticeDates(
    [event('2027-01-15'), event('2027-02-01', 'exam')],
    [event('2027-01-20'), event('2027-02-01', 'exam')],
  ), [{ kind: 'deadline', from: '2027-01-15', to: '2027-01-20' }])
})

test('keeps multiple changes and different kinds separate', () => {
  assert.deepEqual(compareNoticeDates(
    [event('2027-01-15'), event('2027-01-16')],
    [event('2027-01-20', 'exam')],
  ), [
    { kind: 'deadline', from: '2027-01-15', to: null },
    { kind: 'deadline', from: '2027-01-16', to: null },
    { kind: 'exam', from: null, to: '2027-01-20' },
  ])
  assert.deepEqual(compareNoticeDates([event('2027-01-15')], [event('2027-01-15')]), [])
})
