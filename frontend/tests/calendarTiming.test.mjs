import test, { after } from 'node:test'
import assert from 'node:assert/strict'
import { createServer } from 'vite'
const server = await createServer({ optimizeDeps: { noDiscovery: true, include: [] }, server: { middlewareMode: true, hmr: false, ws: false }, appType: 'custom' })
after(() => server.close())
const { calendarFile, buildCampusAlerts } = await server.ssrLoadModule('/src/utils/academicCalendar.ts')
test('exports timed sessions in IST and includes time in reminders', () => {
  const event = { id: 'a', title: 'Prototype review', kind: 'deadline', category: 'Session',
    date: '2027-01-22', startTime: '11:00', endTime: '12:30', source: 'QA' }
  const ics = calendarFile([event])
  assert.match(ics, /DTSTART:20270122T053000Z/)
  assert.match(ics, /DTEND:20270122T070000Z/)
  const alerts = buildCampusAlerts([event], [], {}, new Date(2027, 0, 21))
  assert.match(alerts[0].message, /Session in 1 day.*11:00–12:30/)
})
