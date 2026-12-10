import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { FileText, RefreshCw } from 'lucide-react'
import {
  PageHeader,
  StatusBadge,
  Modal,
  Field,
  useToast,
  LoadingState,
  EmptyState
} from '../../components/common/ui'
import { apiRequest } from '../../api'

const formatDate = value => {
  if (!value) return '—'
  return new Date(value).toLocaleDateString('en-IN')
}

const titleCase = value => {
  if (!value) return 'Unknown'
  return value.charAt(0).toUpperCase() + value.slice(1).toLowerCase()
}

export function MyResults() {
  const toast = useToast()
  const [results, setResults] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  const [selectedResult, setSelectedResult] = useState(null)
  const [reason, setReason] = useState('')
  const [reasonError, setReasonError] = useState('')
  const [submitting, setSubmitting] = useState(false)
  const [requested, setRequested] = useState([])

  async function loadResults() {
    setLoading(true)
    setError('')

    try {
      const data = await apiRequest('/api/v1/student/results')
      setResults(Array.isArray(data) ? data.map(item => ({
        ...item,
        submissionId: item.submissionId ?? item.submission_id,
        examId: item.examId ?? item.exam_id,
        examTitle: item.examTitle ?? item.exam_title,
        examDate: item.examDate ?? item.exam_date,
        maxMarks: item.maxMarks ?? item.max_marks,
        submissionStatus: item.submissionStatus ?? item.submission_status,
        resultId: item.resultId ?? item.result_id,
        totalMarks: item.totalMarks ?? item.total_marks,
        publishedAt: item.publishedAt ?? item.published_at
      })) : [])
    } catch (err) {
      setError(err.message || 'Unable to load results.')
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    loadResults()
  }, [])

  async function submitReevaluation() {
    if (reason.trim().length < 10) {
      setReasonError('Please give at least 10 characters.')
      return
    }

    setSubmitting(true)
    setReasonError('')

    try {
      await apiRequest(
        `/api/v1/student/results/${selectedResult.resultId}/reevaluation`,
        {
          method: 'POST',
          body: JSON.stringify({ reason: reason.trim() })
        }
      )

      setRequested(previous => [...previous, selectedResult.resultId])
      setSelectedResult(null)
      setReason('')
      toast('Re-evaluation request submitted successfully.')
    } catch (err) {
      toast(err.message || 'Could not submit request.', 'error')
    } finally {
      setSubmitting(false)
    }
  }

  return <>
    <PageHeader title="My Exam Results" sub="Your examination records" />

    {loading ? <LoadingState text="Loading your results..." /> :
      error ? <div className="card">
        <p className="err">{error}</p>
        <button className="btn primary" onClick={loadResults}>Retry</button>
      </div> :
      results.length === 0 ? <EmptyState title="No exam results available yet." /> :
      <div className="grid g2">
        {results.map(item => {
          const published = item.resultId != null
          const percentage = published && item.maxMarks > 0
            ? (Math.floor((item.totalMarks / item.maxMarks) * 100 * 100) / 100).toFixed(2)
            : null

          return <div className="card" key={item.submissionId}>
            <div className="row" style={{ justifyContent: 'space-between', gap: 12 }}>
              <div>
                <h3 style={{ margin: 0 }}>{item.examTitle}</h3>
                <span className="muted">{item.subject}</span>
              </div>
              <StatusBadge status={published ? 'Completed' : titleCase(item.submissionStatus)} />
            </div>

            <p className="muted">
              Exam date: {formatDate(item.examDate)}
            </p>

            {published ? <>
              <div className="grid g2" style={{ margin: '14px 0' }}>
                <div>
                  <small className="muted">Total marks</small>
                  <h2 style={{ margin: 0 }}>
                    {Number(item.totalMarks).toFixed(2)} / {Number(item.maxMarks).toFixed(2)}
                  </h2>
                </div>
                <div>
                  <small className="muted">Percentage</small>
                  <h2 style={{ margin: 0 }}>{percentage}%</h2>
                </div>

              </div>

              <p className="muted">
                Result version: {item.version ?? '—'}
                {' · '}
                Published: {formatDate(item.publishedAt)}
              </p>

              <button
                className="btn ghost"
                disabled={requested.includes(item.resultId)}
                onClick={() => {
                  setSelectedResult(item)
                  setReason('')
                  setReasonError('')
                }}
              >
                <RefreshCw size={15} />
                {requested.includes(item.resultId)
                  ? 'Re-evaluation requested'
                  : 'Request Re-evaluation'}
              </button>
            </> : <>
              <p className="muted">
                Your result has not been published yet.
              </p>
              <p>Maximum marks: {item.maxMarks}</p>
            </>}
          </div>
        })}
      </div>
    }

    {selectedResult && <Modal
      title="Re-evaluation Request"
      onClose={() => !submitting && setSelectedResult(null)}
      footer={<>
        <button
          className="btn ghost"
          disabled={submitting}
          onClick={() => setSelectedResult(null)}
        >
          Cancel
        </button>
        <button
          className="btn primary"
          disabled={submitting}
          onClick={submitReevaluation}
        >
          {submitting ? 'Submitting...' : 'Submit Request'}
        </button>
      </>}
    >
      <p>
        Exam: <b>{selectedResult.examTitle}</b>
      </p>
      <Field label="Reason" error={reasonError}>
        <textarea
          rows={4}
          maxLength={2000}
          value={reason}
          onChange={e => setReason(e.target.value)}
          placeholder="Explain why you want your result to be re-evaluated..."
        />
      </Field>
      <small className="muted">{reason.length}/2000 characters</small>
    </Modal>}
  </>
}

export function Profile() {
  const [profile, setProfile] = useState(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  async function loadProfile() {
    setLoading(true)
    setError('')

    try {
      const data = await apiRequest('/api/v1/student/profile')
      setProfile(data)
    } catch (err) {
      setError(err.message || 'Unable to load profile.')
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    loadProfile()
  }, [])

  return <>
    <PageHeader title="My Profile" />

    {loading ? <LoadingState text="Loading your profile..." /> :
      error ? <div className="card">
        <p className="err">{error}</p>
        <button className="btn primary" onClick={loadProfile}>Retry</button>
      </div> :
      profile && <div className="grid g2">
        <div className="card">
          <div className="row">
            <span
              className="avatar"
              style={{
                width: 60,
                height: 60,
                fontSize: 26,
                color: '#fff'
              }}
            >
              {(profile.fullName || 'S').charAt(0).toUpperCase()}
            </span>
            <div>
              <h2 style={{ margin: 0 }}>{profile.fullName}</h2>
              <span className="muted">
                Roll No: {profile.enrollmentNo || '—'}
              </span>
            </div>
          </div>

          <ul className="steps" style={{ marginTop: 14 }}>
            {[
              ['Email', profile.email],
              ['Department', profile.department],
              ['Program', profile.program],
              ['Program Code', profile.programCode],
              ['Semester', profile.semester]
            ].map(([label, value]) => (
              <li key={label}>
                <span className="muted">{label}</span>
                <b>{value ?? '—'}</b>
              </li>
            ))}
          </ul>
        </div>

        <div className="card">
          <h3>Actions</h3>
          <div
            className="row"
            style={{
              flexDirection: 'column',
              alignItems: 'stretch'
            }}
          >
            <Link className="btn ghost" to="/my-results">
              <FileText size={16} />
              My Results
            </Link>
          </div>
        </div>
      </div>
    }
  </>
}


export function StudentExams() {
  const [exams, setExams] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  async function loadExams() {
    setLoading(true)
    setError('')

    try {
      const data = await apiRequest('/api/v1/student/exams')
      setExams(Array.isArray(data) ? data : [])
    } catch (err) {
      setError(err.message || 'Unable to load scheduled exams.')
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    loadExams()
  }, [])

  return <>
    <PageHeader
      title="Available Exams"
      sub="Scheduled examinations for your program and semester"
    />

    {loading ? <LoadingState text="Loading scheduled exams..." /> :
      error ? <div className="card">
        <p className="err">{error}</p>
        <button className="btn primary" onClick={loadExams}>
          Retry
        </button>
      </div> :
      exams.length === 0 ? <EmptyState title="No scheduled exams available." /> :
      <div className="grid g2">
        {exams.map(exam => {
          const submitted = Boolean(exam.submission_status)

          return <div className="card" key={exam.id}>
            <div className="row" style={{ justifyContent: 'space-between', gap: 12 }}>
              <div>
                <h3 style={{ margin: 0 }}>{exam.title}</h3>
                <span className="muted">{exam.subject}</span>
              </div>
              <StatusBadge status={submitted ? titleCase(exam.submission_status) : 'Available'} />
            </div>

            <ul className="steps" style={{ marginTop: 14 }}>
              <li>
                <span className="muted">Exam date</span>
                <b>{formatDate(exam.exam_date)}</b>
              </li>
              <li>
                <span className="muted">Session</span>
                <b>{exam.session || '—'}</b>
              </li>
              <li>
                <span className="muted">Maximum marks</span>
                <b>{exam.max_marks ?? '—'}</b>
              </li>
              <li>
                <span className="muted">Duration</span>
                <b>{exam.duration_minutes ? `${exam.duration_minutes} minutes` : '—'}</b>
              </li>
            </ul>

            {submitted ? <>
              <p className="muted">
                Your answer sheet has been received by the university.
              </p>
              {exam.submitted_at && <small className="muted">
                Received: {new Date(exam.submitted_at).toLocaleString('en-IN')}
              </small>}
            </> : <div className="card" style={{ marginTop: 16, background: 'var(--surface-secondary, #f5f5f5)' }}>
              <b>Answer sheet submission</b>
              <p className="muted" style={{ marginBottom: 0 }}>
                Physical examination answer sheets are collected and uploaded by authorized university examination staff. Student upload is not available.
              </p>
            </div>}
          </div>
        })}
      </div>
    }
  </>
}
