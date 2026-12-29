type EventDate = { date: string; kind: string }
export type DateChange = { kind: string; from: string | null; to: string | null }

export function compareNoticeDates(original: EventDate[], revised: EventDate[]): DateChange[] {
  const changes: DateChange[] = []
  const kinds = new Set([...original, ...revised].map(event => event.kind))
  for (const kind of kinds) {
    const before = new Set(original.filter(event => event.kind === kind).map(event => event.date))
    const after = new Set(revised.filter(event => event.kind === kind).map(event => event.date))
    const removed = [...before].filter(date => !after.has(date)).sort()
    const added = [...after].filter(date => !before.has(date)).sort()
    if (removed.length === 1 && added.length === 1) {
      changes.push({ kind, from: removed[0], to: added[0] })
      continue
    }
    removed.forEach(date => changes.push({ kind, from: date, to: null }))
    added.forEach(date => changes.push({ kind, from: null, to: date }))
  }
  return changes
}
