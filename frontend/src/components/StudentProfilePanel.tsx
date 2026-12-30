import { useState, type FormEvent } from 'react'
import { GraduationCap } from 'lucide-react'
import type { DashboardNotice } from '../types/dashboard'
import { profileSubjectOptions, resolveProfileSubject, searchProfileSubjects, subjectOptionValue, validateProfile, type StudentProfile } from '../utils/studentProfile'
import { buttonStyles } from './ui/buttonStyles'

export function StudentProfilePanel({ profile, notices, onSave }: {
  profile: StudentProfile | null
  notices: DashboardNotice[]
  onSave: (profile: StudentProfile | null) => boolean
}) {
  const [editing, setEditing] = useState(false)
  const [branch, setBranch] = useState('')
  const [semester, setSemester] = useState('')
  const [subjects, setSubjects] = useState<string[]>([])
  const [subjectInput, setSubjectInput] = useState('')
  const [message, setMessage] = useState('')
  const branches = [...new Set(notices.map(n => n.branch).filter((s): s is string => Boolean(s)))].sort()
  const options = profileSubjectOptions(notices, branch, semester)
  const suggestions = searchProfileSubjects(options, subjectInput)
  function subjectLabel(value: string, catalog = options) {
    const option = resolveProfileSubject(catalog, value)
    return option ? [option.name, option.code].filter(Boolean).join(' · ') : value
  }
  function canonicalSubject(value: string) {
    const option = resolveProfileSubject(options, value)
    return option ? subjectOptionValue(option) : value.trim()
  }

  function edit() {
    setBranch(profile?.branch ?? '')
    setSemester(profile?.semester ?? '')
    setSubjects(profile?.subjects ?? [])
    setSubjectInput('')
    setMessage('')
    setEditing(true)
  }

  function addSubject(input = subjectInput) {
    const value = canonicalSubject(input)
    if (!value) return
    if (value.length > 160 || subjects.length >= 100) {
      setMessage('Use up to 100 subjects, each at most 160 characters.')
      return
    }
    if (!subjects.some(s => canonicalSubject(s).toUpperCase() === value.toUpperCase())) setSubjects(old => [...old, value])
    setSubjectInput('')
    setMessage('')
  }

  function save(event: FormEvent) {
    event.preventDefault()
    const pending = subjectInput.trim()
    const next = validateProfile({ branch, semester, subjects: [...subjects, ...(pending ? [pending] : [])].map(canonicalSubject) })
    if (!next) { setMessage('Enter a branch and semester, and check the subject names.'); return }
    const persisted = onSave(next)
    setEditing(false)
    setMessage(persisted ? 'Student profile saved.' : 'Profile applied for this session. Browser storage is unavailable.')
  }

  return (
    <section id="student-profile" aria-labelledby="student-profile-title" className="workspace-panel mb-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-2">
          <GraduationCap aria-hidden="true" className="text-indigo-700" size={22} />
          <div>
            <h2 id="student-profile-title" className="text-lg font-semibold">Student profile</h2>
            <p className="text-sm text-slate-600">{profile
              ? `${profile.branch} · Semester ${profile.semester} · ${profile.subjects.length ? profile.subjects.length + ' selected subjects' : 'All subjects'}`
              : 'Personalize your dashboard and campus alerts.'}</p>
          </div>
        </div>
        {!editing && <button type="button" className={buttonStyles(profile ? 'secondary' : 'primary')} onClick={edit}>
          {profile ? 'Edit profile' : 'Set up profile'}
        </button>}
      </div>
      {editing && <form onSubmit={save} className="mt-4 space-y-4">
        <div className="grid gap-3 sm:grid-cols-2">
          <label>Branch
            <input required maxLength={80} list="profile-branches" value={branch} onChange={e => setBranch(e.target.value)}
              placeholder="e.g. BT-CSIT" className="block w-full rounded border p-2" />
            <datalist id="profile-branches">{branches.map(b => <option key={b} value={b} />)}</datalist>
          </label>
          <label>Semester
            <select required value={semester} onChange={e => setSemester(e.target.value)} className="block w-full rounded border p-2">
              <option value="">Select semester</option>
              {Array.from({ length: 8 }, (_, i) => <option key={i + 1} value={String(i + 1)}>Semester {i + 1}</option>)}
            </select>
          </label>
        </div>
        <div>
          <label>Subject name or paper code
            <input maxLength={160} value={subjectInput} onChange={e => setSubjectInput(e.target.value)}
              onKeyDown={e => { if (e.key === 'Enter') { e.preventDefault(); addSubject() } }}
              className="block w-full rounded border p-2" placeholder="Add a subject" />
          </label>
          <p className="mt-1 text-sm text-slate-600">Search saved exam subjects by name, abbreviation or paper code. Select a branch and semester to narrow the suggestions.</p>
          {subjectInput.trim() && suggestions.length > 0 && <ul aria-label="Matching subjects" className="mt-2 max-h-48 overflow-auto space-y-1">
            {suggestions.slice(0, 20).map(option => <li key={subjectOptionValue(option)}>
              <button type="button" className={buttonStyles('text')} onClick={() => addSubject(subjectOptionValue(option))}>
                {option.name} {option.code && '· ' + option.code}
              </button>
            </li>)}
          </ul>}
          {subjectInput.trim() && suggestions.length === 0 && <p role="status" className="text-sm">No matching saved exam subjects for the current filters. Check the branch and semester, or add the name or code manually.</p>}
          <button type="button" className={buttonStyles('secondary', 'mt-2')} onClick={() => addSubject()}>Add subject</button>
          <ul className="mt-2 flex flex-wrap gap-2">
            {subjects.map(subject => <li key={subject} className="flex items-center gap-1 rounded-lg border border-slate-300 px-2">
              {subjectLabel(subject)}<button type="button" className={buttonStyles('text')} aria-label={'Remove ' + subject}
                onClick={() => setSubjects(old => old.filter(s => s !== subject))}>×</button>
            </li>)}
          </ul>
          <p className="mt-1 text-sm text-slate-600">Leave subjects empty to include all subjects in your branch and semester. General campus deadlines remain visible.</p>
        </div>
        <div className="flex flex-wrap gap-2">
          <button type="submit" className={buttonStyles('primary')}>Save profile</button>
          <button type="button" className={buttonStyles('secondary')} onClick={() => { setEditing(false); setMessage('') }}>Cancel</button>
          {profile && <button type="button" className={buttonStyles('text')} onClick={() => {
            const persisted = onSave(null)
            setEditing(false)
            setMessage(persisted ? 'Profile cleared. Showing all notices.' : 'Profile cleared for this session only.')
          }}>Clear profile</button>}
        </div>
        <p className="text-xs text-slate-600">Your profile is saved in this browser.</p>
      </form>}
      {message && <p role="status" className="mt-2 text-sm text-slate-600">{message}</p>}
    </section>
  )
}
