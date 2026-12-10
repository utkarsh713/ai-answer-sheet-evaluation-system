import { useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { apiRequest, apiBlob } from '../../api';
import {
  DataTable, EmptyState, Field, LoadingState, PageHeader,
  StatusBadge, StatCard, useToast,
} from '../../components/common/ui';
import { FileText, Users, GraduationCap, ClipboardList } from 'lucide-react';

const asItems = (data) => Array.isArray(data) ? data : (data?.items || []);
const showError = (error) => error?.message || 'Request failed. Please try again.';

const todayLocal = () => {
  const date = new Date();
  date.setMinutes(date.getMinutes() - date.getTimezoneOffset());
  return date.toISOString().slice(0, 10);
};



const blank = {
  title: '',
  session: '2026-27',
  dept: '',
  program: '',
  semester: '',
  subject: '',
  date: '',
  max: '100',
  duration: '180',
};

export function CreateExam() {
  const nav = useNavigate();
  const toast = useToast();

  const [f, setF] = useState(blank);
  const [er, setEr] = useState({});
  const [departments, setDepartments] = useState([]);
  const [programs, setPrograms] = useState([]);
  const [subjects, setSubjects] = useState([]);

  const [catalogLoading, setCatalogLoading] = useState(true);
  const [subjectsLoading, setSubjectsLoading] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [catalogError, setCatalogError] = useState('');

  const set = key => event => {
    setF(prev => ({
      ...prev,
      [key]: event.target.value,
    }));

    setEr(prev => ({
      ...prev,
      [key]: '',
      form: '',
    }));
  };

  const loadCatalog = async () => {
    try {
      setCatalogLoading(true);
      setCatalogError('');

      const [departmentData, programData] = await Promise.all([
        apiRequest('/api/v1/departments'),
        apiRequest('/api/v1/programs'),
      ]);

      if (!Array.isArray(departmentData) || !Array.isArray(programData)) {
        throw new Error('Invalid catalog response from server.');
      }

      setDepartments(departmentData);
      setPrograms(programData);
    } catch (error) {
      setCatalogError(error.message || 'Could not load departments and programs.');
    } finally {
      setCatalogLoading(false);
    }
  };

  useEffect(() => {
    loadCatalog();
  }, []);

  useEffect(() => {
    let active = true;

    async function loadSubjects() {
      if (!f.program) {
        setSubjects([]);
        return;
      }

      try {
        setSubjectsLoading(true);

        const data = await apiRequest(
          `/api/v1/subjects?program_id=${encodeURIComponent(f.program)}`
        );

        if (active) {
          if (!Array.isArray(data)) {
            throw new Error('Invalid subjects response from server.');
          }

          setSubjects(data);
        }
      } catch (error) {
        if (active) {
          setSubjects([]);
          setEr(prev => ({
            ...prev,
            form: error.message || 'Could not load subjects.',
          }));
        }
      } finally {
        if (active) setSubjectsLoading(false);
      }
    }

    loadSubjects();

    return () => {
      active = false;
    };
  }, [f.program]);

  const selectedProgram = programs.find(
    program => String(program.id) === f.program
  );

  const filteredPrograms = programs.filter(
    program => String(program.department_id) === f.dept
  );

  const filteredSubjects = subjects.filter(
    subject =>
      String(subject.program_id) === f.program &&
      String(subject.semester) === f.semester
  );

  const semesterOptions = selectedProgram
    ? Array.from(
        { length: Number(selectedProgram.semesters) || 0 },
        (_, index) => String(index + 1)
      )
    : [];

  const save = async draft => {
    const errors = {};

    if (!f.title.trim()) errors.title = 'Exam title is required';

    if (!/^\d{4}-\d{2}$/.test(f.session.trim())) {
      errors.session = 'Use format YYYY-YY, e.g. 2026-27';
    }

    if (!f.dept) errors.dept = 'Select a department';
    if (!f.program) errors.program = 'Select a program';
    if (!f.semester) errors.semester = 'Select a semester';
    if (!f.subject) errors.subject = 'Select a subject';
    if (!f.date) errors.date = 'Select an exam date';
    else if (f.date < todayLocal()) errors.date = 'Exam date cannot be in the past';

    if (!(Number(f.max) > 0 && Number(f.max) <= 1000)) {
      errors.max = 'Enter marks between 1 and 1000';
    }

    if (
      !Number.isInteger(Number(f.duration)) ||
      Number(f.duration) < 1 ||
      Number(f.duration) > 600
    ) {
      errors.duration = 'Enter duration between 1 and 600 minutes';
    }

    setEr(errors);

    if (Object.keys(errors).length > 0) {
      toast('Please fix the highlighted fields.', 'error');
      return;
    }

    try {
      setSubmitting(true);

      const payload = {
        title: f.title.trim(),
        session: f.session.trim(),
        subject_id: Number(f.subject),
        exam_date: f.date,
        max_marks: Number(f.max),
        duration_minutes: Number(f.duration),
        status: draft ? 'draft' : 'scheduled',
      };

      const createdExam = await apiRequest('/api/v1/exams', {
        method: 'POST',
        body: JSON.stringify(payload),
      });

      toast(
        draft
          ? 'Examination saved as draft successfully.'
          : 'Examination created successfully.'
      );

      nav('/exams');
    } catch (error) {
      setEr(prev => ({
        ...prev,
        form: error.message || 'Could not create examination.',
      }));

      toast(error.message || 'Could not create examination.', 'error');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <>
      <PageHeader title="Create New Exam" />

      <div className="card" style={{ maxWidth: 820 }}>
        {catalogLoading ? (
          <LoadingState />
        ) : catalogError ? (
          <div style={{ color: '#dc2626' }}>
            <p>{catalogError}</p>
            <button
              className="btn primary"
              onClick={loadCatalog}
            >
              Retry
            </button>
          </div>
        ) : (
          <>
            <div className="form-grid">
              <Field label="Exam title" error={er.title}>
                <input
                  value={f.title}
                  onChange={set('title')}
                  placeholder="End Semester Examination"
                />
              </Field>

              <Field label="Academic session" error={er.session}>
                <input
                  value={f.session}
                  onChange={set('session')}
                  placeholder="2026-27"
                />
              </Field>

              <Field label="Department" error={er.dept}>
                <select
                  value={f.dept}
                  onChange={event => {
                    setF(prev => ({
                      ...prev,
                      dept: event.target.value,
                      program: '',
                      semester: '',
                      subject: '',
                    }));
                    setEr({});
                  }}
                >
                  <option value="">Select Department</option>
                  {departments.map(department => (
                    <option
                      key={department.id}
                      value={department.id}
                    >
                      {department.name}
                    </option>
                  ))}
                </select>
              </Field>

              <Field label="Program" error={er.program}>
                <select
                  value={f.program}
                  disabled={!f.dept}
                  onChange={event => {
                    setF(prev => ({
                      ...prev,
                      program: event.target.value,
                      semester: '',
                      subject: '',
                    }));
                    setEr({});
                  }}
                >
                  <option value="">Select Program</option>
                  {filteredPrograms.map(program => (
                    <option
                      key={program.id}
                      value={program.id}
                    >
                      {program.name} ({program.code})
                    </option>
                  ))}
                </select>
              </Field>

              <Field label="Semester" error={er.semester}>
                <select
                  value={f.semester}
                  disabled={!f.program}
                  onChange={event => {
                    setF(prev => ({
                      ...prev,
                      semester: event.target.value,
                      subject: '',
                    }));
                    setEr({});
                  }}
                >
                  <option value="">Select Semester</option>
                  {semesterOptions.map(semester => (
                    <option key={semester} value={semester}>
                      Semester {semester}
                    </option>
                  ))}
                </select>
              </Field>

              <Field label="Subject" error={er.subject}>
                <select
                  value={f.subject}
                  disabled={!f.semester || subjectsLoading}
                  onChange={set('subject')}
                >
                  <option value="">
                    {subjectsLoading ? 'Loading subjects...' : 'Select Subject'}
                  </option>
                  {filteredSubjects.map(subject => (
                    <option
                      key={subject.id}
                      value={subject.id}
                    >
                      {subject.name} ({subject.code})
                    </option>
                  ))}
                </select>
              </Field>

              <Field label="Exam date" error={er.date}>
                <input
                  type="date"
                  value={f.date}
                  onChange={set('date')}
                />
              </Field>

              <Field label="Maximum marks" error={er.max}>
                <input
                  type="number"
                  min="1"
                  max="1000"
                  value={f.max}
                  onChange={set('max')}
                />
              </Field>

              <Field label="Duration (minutes)" error={er.duration}>
                <input
                  type="number"
                  min="1"
                  max="600"
                  value={f.duration}
                  onChange={set('duration')}
                />
              </Field>
            </div>

            {er.form && (
              <p style={{ color: '#dc2626', marginTop: 12 }}>
                {er.form}
              </p>
            )}

            <div className="row" style={{ marginTop: 16 }}>
              <button
                className="btn ghost"
                disabled={submitting}
                onClick={() => save(true)}
              >
                {submitting ? 'Saving...' : 'Save as Draft'}
              </button>

              <button
                className="btn primary"
                disabled={submitting}
                onClick={() => save(false)}
              >
                {submitting ? 'Creating...' : 'Create Examination'}
              </button>
            </div>
          </>
        )}
      </div>
    </>
  );
}

export function Dashboard() {
  const [summary, setSummary] = useState(null);
  const [error, setError] = useState('');
  useEffect(() => { apiRequest('/api/v1/dashboard/summary').then(setSummary).catch(e => setError(showError(e))); }, []);
  return <>
    <PageHeader title="Dashboard" sub="Live statistics from your PROMOTE database" />
    {error && <div className="error">{error}</div>}
    {!summary && !error ? <LoadingState /> : <div className="grid g4">
      <StatCard icon={FileText} label="Total Exams" value={summary?.total_exams ?? 0} />
      <StatCard icon={ClipboardList} label="Answer Sheets" value={summary?.total_answer_sheets ?? 0} color="blue" />
      <StatCard icon={GraduationCap} label="Evaluated Sheets" value={summary?.evaluated_sheets ?? 0} color="green" />
      <StatCard icon={Users} label="Pending Reviews" value={summary?.pending_reviews ?? 0} color="orange" />
    </div>}
  </>;
}

export function Exams() {
  const [rows, setRows] = useState([]);
  const [archivedRows, setArchivedRows] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [busyId, setBusyId] = useState(null);
  const toast = useToast();

  const load = async () => {
    setLoading(true);
    setError('');
    try {
      const [activeData, archivedData] = await Promise.all([
        apiRequest('/api/v1/exams?page=1&size=100'),
        apiRequest('/api/v1/exams?page=1&size=100&status=archived'),
      ]);
      setRows(asItems(activeData));
      setArchivedRows(asItems(archivedData));
    } catch (e) {
      setError(showError(e));
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    load();
  }, []);

  const archiveExam = async (exam) => {
    if (!window.confirm(`Archive "${exam.title}" (ID: ${exam.id})?`)) return;
    setBusyId(exam.id);
    try {
      await apiRequest(`/api/v1/exams/${exam.id}/archive`, { method: 'POST' });
      toast(`Exam "${exam.title}" archived successfully.`);
      await load();
    } catch (e) {
      toast(showError(e), 'error');
    } finally {
      setBusyId(null);
    }
  };

  const restoreExam = async (exam) => {
    if (!window.confirm(`Restore "${exam.title}" (ID: ${exam.id}) to active examinations?`)) return;
    setBusyId(exam.id);
    try {
      await apiRequest(`/api/v1/exams/${exam.id}/restore`, { method: 'POST' });
      toast(`Exam "${exam.title}" restored successfully.`);
      await load();
    } catch (e) {
      toast(showError(e), 'error');
    } finally {
      setBusyId(null);
    }
  };

  const deleteExam = async (exam) => {
    if (exam.status !== 'archived') {
      toast('Archive this examination before permanent deletion.', 'error');
      return;
    }
    const confirmation = window.prompt(
      `Permanent deletion cannot be undone.\n\nExam: ${exam.title}\nID: ${exam.id}\n\nType the exact exam title to confirm deletion:`
    );
    if (confirmation !== exam.title) {
      if (confirmation !== null) toast('Exam title did not match. Nothing was deleted.', 'error');
      return;
    }
    setBusyId(exam.id);
    try {
      await apiRequest(`/api/v1/exams/${exam.id}`, { method: 'DELETE' });
      toast(`Exam "${exam.title}" permanently deleted.`);
      await load();
    } catch (e) {
      toast(showError(e), 'error');
    } finally {
      setBusyId(null);
    }
  };

  const columns = [
    { key: 'title', label: 'Exam' },
    { key: 'session', label: 'Session' },
    { key: 'exam_date', label: 'Date' },
    { key: 'max_marks', label: 'Maximum Marks' },
    { key: 'status', label: 'Status', render: r => <StatusBadge status={r.status} /> },
    { key: 'id', label: 'ID' },
    {
      key: 'actions',
      label: 'Actions',
      sortable: false,
      render: r => <div className="actions">
        <Link className="btn ghost sm" to={`/exams/${r.id}/edit`}>Edit</Link>
        {r.status === 'archived' ? (
          <button className="btn primary sm" disabled={busyId !== null} onClick={() => restoreExam(r)}>
            Restore
          </button>
        ) : (
          <button className="btn ghost sm" disabled={busyId !== null} onClick={() => archiveExam(r)}>
            Archive
          </button>
        )}
        {r.status === 'archived' && (
          <button className="btn danger sm" disabled={busyId !== null} onClick={() => deleteExam(r)}>
            Delete
          </button>
        )}
      </div>
    },
  ];

  return <>
    <PageHeader title="Examinations" sub="Examinations saved in MySQL">
      <Link className="btn primary" to="/exams/new">Create Exam</Link>
    </PageHeader>

    {error && <p className="error">{error}</p>}

    {loading ? <LoadingState /> : <>
      <h2>Active Examinations</h2>
      <DataTable columns={columns} rows={rows} empty="No active examinations found." />

      <div style={{ marginTop: 28 }}>
        <h2>Archived Examinations</h2>
        <p style={{ color: '#64748b' }}>Archived exams remain saved in the database. Edit their details or restore them when ready.</p>
        <DataTable columns={columns} rows={archivedRows} empty="No archived examinations." />
      </div>
    </>}
  </>;
}

export function EditExam() {
  const { id } = useParams();
  const nav = useNavigate();
  const toast = useToast();
  const [exam, setExam] = useState(null);
  const [form, setForm] = useState({
    title: '',
    date: '',
    max: '',
    duration: '',
  });
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    let active = true;
    apiRequest(`/api/v1/exams/${id}`)
      .then(data => {
        if (!active) return;
        setExam(data);
        setForm({
          title: data.title || '',
          date: data.exam_date || '',
          max: String(data.max_marks ?? ''),
          duration: String(data.duration_minutes ?? ''),
        });
      })
      .catch(e => {
        if (active) setError(showError(e));
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => { active = false; };
  }, [id]);

  const updateField = key => event => {
    setForm(prev => ({ ...prev, [key]: event.target.value }));
  };

  const save = async event => {
    event.preventDefault();
    if (!form.title.trim()) {
      toast('Exam title is required.', 'error');
      return;
    }
    if (!form.date || form.date < todayLocal()) {
      toast('Exam date must be today or a future date.', 'error');
      return;
    }
    if (!(Number(form.max) > 0 && Number(form.max) <= 1000)) {
      toast('Maximum marks must be between 1 and 1000.', 'error');
      return;
    }
    if (!Number.isInteger(Number(form.duration)) || Number(form.duration) < 1 || Number(form.duration) > 600) {
      toast('Duration must be between 1 and 600 minutes.', 'error');
      return;
    }

    setSaving(true);
    try {
      await apiRequest(`/api/v1/exams/${id}`, {
        method: 'PATCH',
        body: JSON.stringify({
          title: form.title.trim(),
          exam_date: form.date,
          max_marks: Number(form.max),
          duration_minutes: Number(form.duration),
        }),
      });
      toast('Examination updated successfully.');
      nav('/exams');
    } catch (e) {
      toast(showError(e), 'error');
    } finally {
      setSaving(false);
    }
  };

  return <>
    <PageHeader title="Edit Examination" sub={`Exam ID: ${id}`} />
    {loading ? <LoadingState /> : error ? <p className="error">{error}</p> : exam ? (
      <form className="card" style={{ maxWidth: 820 }} onSubmit={save}>
        <p><strong>Status:</strong> <StatusBadge status={exam.status} /></p>
        <div className="form-grid">
          <Field label="Exam title">
            <input value={form.title} onChange={updateField('title')} required />
          </Field>
          <Field label="Academic session">
            <input value={exam.session || ''} disabled />
          </Field>
          <Field label="Exam date">
            <input type="date" value={form.date} min={todayLocal()} onChange={updateField('date')} required />
          </Field>
          <Field label="Maximum marks">
            <input type="number" min="1" max="1000" value={form.max} onChange={updateField('max')} required />
          </Field>
          <Field label="Duration (minutes)">
            <input type="number" min="1" max="600" value={form.duration} onChange={updateField('duration')} required />
          </Field>
        </div>
        <p style={{ color: '#64748b', marginTop: 12 }}>Session and subject are kept unchanged. Archived exams can also be edited here.</p>
        <div className="row" style={{ marginTop: 18 }}>
          <button type="button" className="btn ghost" onClick={() => nav('/exams')} disabled={saving}>Cancel</button>
          <button type="submit" className="btn primary" disabled={saving}>{saving ? 'Saving...' : 'Save Changes'}</button>
        </div>
      </form>
    ) : null}
  </>;
}
export function ExamDetails() {
  const { id } = useParams(); const [exam,setExam] = useState(null); const [error,setError] = useState('');
  useEffect(() => { apiRequest(`/api/v1/exams/${id}`).then(setExam).catch(e=>setError(showError(e))); },[id]);
  return <><PageHeader title="Examination Details" />{error?<p className="error">{error}</p>:!exam?<LoadingState/>:<div className="card">
    <h2>{exam.title}</h2><p>Session: {exam.session}</p><p>Exam date: {exam.exam_date}</p><p>Maximum marks: {exam.max_marks}</p><p>Duration: {exam.duration_minutes} minutes</p><p>Status: {exam.status}</p>
    <h3>Questions</h3>{exam.questions?.length ? exam.questions.map(q=><p key={q.id}>{q.number}. {q.text} ({q.max_marks} marks)</p>) : <EmptyState title="No questions added yet"/>}
  </div>}</>;
}

export function Students() {
  return <UserDirectory role="student" title="Students" />;
}

export function FacultyMgmt() {
  return <UserDirectory role="faculty" title="Faculty" />;
}

function UserDirectory({ role, title }) {
  const toast = useToast();
  const [rows, setRows] = useState([]);
  const [programs, setPrograms] = useState([]);
  const [subjects, setSubjects] = useState([]);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [form, setForm] = useState({
    fullName: '',
    email: '',
    password: '',
    enrollmentNo: '',
    programId: '',
    semester: '',
  });
  const [subjectIds, setSubjectIds] = useState([]);
  const [assignmentFacultyId, setAssignmentFacultyId] = useState('');
  const [assignmentSubjectIds, setAssignmentSubjectIds] = useState([]);
  const [assignmentLoading, setAssignmentLoading] = useState(false);
  const [assignmentSaving, setAssignmentSaving] = useState(false);
  const [assignmentError, setAssignmentError] = useState('');

  const loadUsers = async () => {
    setLoading(true);
    setError('');
    try {
      const data = await apiRequest(
        `/api/v1/users?role=${role}&page=1&size=100`
      );
      setRows(asItems(data));
    } catch (err) {
      setError(showError(err));
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    let active = true;

    loadUsers();

    Promise.all([
      apiRequest('/api/v1/programs'),
      apiRequest('/api/v1/subjects'),
    ])
      .then(([programData, subjectData]) => {
        if (!active) return;
        setPrograms(asItems(programData));
        setSubjects(asItems(subjectData));
      })
      .catch(err => {
        if (active) setError(showError(err));
      });

    return () => {
      active = false;
    };
  }, [role]);

  const selectedProgram = programs.find(
    p => String(p.id) === form.programId
  );

  const availableSubjects = subjects.filter(
    subject =>
      role !== 'faculty' ||
      !form.programId ||
      String(subject.program_id) === form.programId
  );

  const update = key => event => {
    const value = event.target.value;
    setForm(prev => ({
      ...prev,
      [key]: value,
      ...(key === 'programId' ? { semester: '' } : {}),
    }));
    if (key === 'programId') setSubjectIds([]);
  };

  const toggleSubject = id => {
    setSubjectIds(prev =>
      prev.includes(id)
        ? prev.filter(item => item !== id)
        : [...prev, id]
    );
  };

  const loadFacultyAssignments = async facultyId => {
    setAssignmentFacultyId(facultyId);
    setAssignmentSubjectIds([]);
    setAssignmentError('');

    if (!facultyId) return;

    setAssignmentLoading(true);
    try {
      const data = await apiRequest(
        `/api/v1/users/${facultyId}/assignments`
      );
      setAssignmentSubjectIds(Array.isArray(data) ? data : []);
    } catch (err) {
      setAssignmentError(showError(err));
    } finally {
      setAssignmentLoading(false);
    }
  };

  const toggleAssignedSubject = id => {
    setAssignmentSubjectIds(prev =>
      prev.includes(id)
        ? prev.filter(item => item !== id)
        : [...prev, id]
    );
  };

  const saveFacultyAssignments = async () => {
    if (!assignmentFacultyId) {
      toast('Please select a faculty member.', 'error');
      return;
    }

    setAssignmentSaving(true);
    try {
      await apiRequest(
        `/api/v1/users/${assignmentFacultyId}/assignments`,
        {
          method: 'PUT',
          body: JSON.stringify({
            subject_ids: assignmentSubjectIds,
          }),
        }
      );

      toast('Faculty subject assignments updated successfully.');
      await loadFacultyAssignments(assignmentFacultyId);
    } catch (err) {
      toast(showError(err), 'error');
    } finally {
      setAssignmentSaving(false);
    }
  };

  const submit = async event => {
    event.preventDefault();
    setSaving(true);
    try {
      const payload = {
        full_name: form.fullName.trim(),
        email: form.email.trim(),
        password: form.password,
        role,
      };

      if (role === 'student') {
        payload.enrollment_no = form.enrollmentNo.trim();
        payload.program_id = Number(form.programId);
        payload.semester = Number(form.semester);
      } else {
        payload.subject_ids = subjectIds;
      }

      await apiRequest('/api/v1/users', {
        method: 'POST',
        body: JSON.stringify(payload),
      });

      toast(`${title.slice(0, -1)} account created and saved in MySQL`);
      setForm({
        fullName: '',
        email: '',
        password: '',
        enrollmentNo: '',
        programId: '',
        semester: '',
      });
      setSubjectIds([]);
      await loadUsers();
    } catch (err) {
      toast(showError(err), 'error');
    } finally {
      setSaving(false);
    }
  };

  return (
    <>
      <PageHeader
        title={title}
        sub="Create accounts and manage live records stored in MySQL"
      />

      <form
        className="card"
        onSubmit={submit}
        style={{ maxWidth: 850, marginBottom: 20 }}
      >
        <h3>Create {role === 'student' ? 'Student' : 'Faculty'} Account</h3>

        <div className="form-grid">
          <Field label="Full name">
            <input
              value={form.fullName}
              onChange={update('fullName')}
              minLength={2}
              maxLength={150}
              required
              placeholder="Enter full name"
            />
          </Field>

          <Field label="Email address">
            <input
              type="email"
              value={form.email}
              onChange={update('email')}
              required
              placeholder="name@example.com"
            />
          </Field>

          <Field label="Temporary password (minimum 10 characters)">
            <input
              type="password"
              value={form.password}
              onChange={update('password')}
              minLength={10}
              maxLength={72}
              required
              autoComplete="new-password"
            />
          </Field>

          {role === 'student' && (
            <>
              <Field label="Enrollment number">
                <input
                  value={form.enrollmentNo}
                  onChange={update('enrollmentNo')}
                  required
                  placeholder="e.g. BCA001"
                />
              </Field>

              <Field label="Program">
                <select
                  value={form.programId}
                  onChange={update('programId')}
                  required
                >
                  <option value="">Select program</option>
                  {programs.map(program => (
                    <option key={program.id} value={program.id}>
                      {program.code} — {program.name}
                    </option>
                  ))}
                </select>
              </Field>

              <Field label="Semester">
                <select
                  value={form.semester}
                  onChange={update('semester')}
                  disabled={!selectedProgram}
                  required
                >
                  <option value="">Select semester</option>
                  {Array.from(
                    { length: selectedProgram?.semesters || 0 },
                    (_, index) => index + 1
                  ).map(semester => (
                    <option key={semester} value={semester}>
                      Semester {semester}
                    </option>
                  ))}
                </select>
              </Field>
            </>
          )}
        </div>

        {role === 'faculty' && (
          <div style={{ marginTop: 12 }}>
            <Field label="Assign subjects (optional)">
              <div className="grid g2">
                {availableSubjects.map(subject => (
                  <label
                    key={subject.id}
                    style={{
                      display: 'flex',
                      alignItems: 'center',
                      gap: 8,
                      padding: 8,
                    }}
                  >
                    <input
                      type="checkbox"
                      checked={subjectIds.includes(subject.id)}
                      onChange={() => toggleSubject(subject.id)}
                    />
                    {subject.code} — {subject.name}
                  </label>
                ))}
              </div>
              {availableSubjects.length === 0 && (
                <p className="muted">No subjects available in the catalog.</p>
              )}
            </Field>
          </div>
        )}

        <button className="btn primary" disabled={saving}>
          {saving ? 'Creating account…' : `Create ${role === 'student' ? 'Student' : 'Faculty'} Account`}
        </button>
      </form>

      {error && <p className="error" role="alert">{error}</p>}

      <h3>{title} Directory</h3>

      {loading ? (
        <LoadingState />
      ) : (
        <DataTable
          columns={[
            { key: 'full_name', label: 'Name' },
            { key: 'email', label: 'Email' },
            ...(role === 'student'
              ? [{ key: 'enrollment_no', label: 'Enrollment Number' }]
              : []),
            { key: 'role', label: 'Role' },
            {
              key: 'active',
              label: 'Active',
              render: row => row.active ? 'Yes' : 'No',
            },
            { key: 'created_at', label: 'Created' },
          ]}
          rows={rows}
          empty={`No ${role} accounts found.`}
        />
      )}
      {role === 'faculty' && (
        <section className="card" style={{ marginTop: 24 }}>
          <h3>Manage Faculty Assignments</h3>
          <p className="muted">
            Select a faculty member and choose the subjects they are responsible for checking.
          </p>

          <Field label="Select Faculty">
            <select
              value={assignmentFacultyId}
              onChange={event => loadFacultyAssignments(event.target.value)}
            >
              <option value="">Select faculty</option>
              {rows.map(faculty => (
                <option key={faculty.id} value={faculty.id}>
                  {faculty.full_name} — {faculty.email}
                </option>
              ))}
            </select>
          </Field>

          {assignmentFacultyId && (
            <>
              {assignmentLoading ? (
                <LoadingState />
              ) : (
                <>
                  {assignmentError && (
                    <p className="error" role="alert">{assignmentError}</p>
                  )}

                  <Field label="Assigned subjects">
                    <div className="grid g2">
                      {subjects.map(subject => (
                        <label
                          key={subject.id}
                          style={{
                            display: 'flex',
                            alignItems: 'center',
                            gap: 8,
                            padding: 8,
                          }}
                        >
                          <input
                            type="checkbox"
                            checked={assignmentSubjectIds.includes(subject.id)}
                            onChange={() => toggleAssignedSubject(subject.id)}
                            disabled={!!assignmentError}
                          />
                          <span>
                            {subject.code} — {subject.name}
                            <small className="muted">
                              {' '} (Semester {subject.semester})
                            </small>
                          </span>
                        </label>
                      ))}
                    </div>

                    {subjects.length === 0 && (
                      <p className="muted">No subjects found in the catalog.</p>
                    )}
                  </Field>

                  <p className="muted">
                    Selected subjects: {assignmentSubjectIds.length}
                  </p>

                  <button
                    type="button"
                    className="btn primary"
                    onClick={saveFacultyAssignments}
                    disabled={assignmentSaving || !!assignmentError}
                  >
                    {assignmentSaving ? 'Saving assignments…' : 'Save Assignments'}
                  </button>
                </>
              )}
            </>
          )}
        </section>
      )}
    </>
  );
}
export function Departments() {
  const toast = useToast();

  const [departments, setDepartments] = useState([]);
  const [programs, setPrograms] = useState([]);
  const [subjects, setSubjects] = useState([]);

  const [departmentName, setDepartmentName] = useState('');
  const [programForm, setProgramForm] = useState({
    department_id: '',
    code: '',
    name: '',
    semesters: '8',
  });
  const [subjectForm, setSubjectForm] = useState({
    program_id: '',
    semester: '1',
    code: '',
    name: '',
  });

  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState('');

  const load = async () => {
    setLoading(true);
    try {
      const [departmentData, programData, subjectData] = await Promise.all([
        apiRequest('/api/v1/departments'),
        apiRequest('/api/v1/programs'),
        apiRequest('/api/v1/subjects'),
      ]);

      setDepartments(asItems(departmentData));
      setPrograms(asItems(programData));
      setSubjects(asItems(subjectData));
    } catch (error) {
      toast(showError(error), 'error');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    load();
  }, []);

  const addDepartment = async (event) => {
    event.preventDefault();
    if (!departmentName.trim()) return;

    setSaving('department');
    try {
      await apiRequest('/api/v1/departments', {
        method: 'POST',
        body: JSON.stringify({ name: departmentName.trim() }),
      });

      setDepartmentName('');
      toast('Department created successfully.');
      await load();
    } catch (error) {
      toast(showError(error), 'error');
    } finally {
      setSaving('');
    }
  };

  const addProgram = async (event) => {
    event.preventDefault();

    if (!programForm.department_id || !programForm.code.trim() || !programForm.name.trim()) {
      toast('Please complete all program fields.', 'error');
      return;
    }

    setSaving('program');
    try {
      await apiRequest('/api/v1/programs', {
        method: 'POST',
        body: JSON.stringify({
          department_id: Number(programForm.department_id),
          code: programForm.code.trim(),
          name: programForm.name.trim(),
          semesters: Number(programForm.semesters),
        }),
      });

      setProgramForm({
        department_id: '',
        code: '',
        name: '',
        semesters: '8',
      });

      toast('Program created successfully.');
      await load();
    } catch (error) {
      toast(showError(error), 'error');
    } finally {
      setSaving('');
    }
  };

  const addSubject = async (event) => {
    event.preventDefault();

    if (!subjectForm.program_id || !subjectForm.code.trim() || !subjectForm.name.trim()) {
      toast('Please complete all subject fields.', 'error');
      return;
    }

    const selectedProgram = programs.find(
      program => String(program.id) === subjectForm.program_id
    );

    if (!selectedProgram || Number(subjectForm.semester) > Number(selectedProgram.semesters)) {
      toast('Select a valid semester for this program.', 'error');
      return;
    }

    setSaving('subject');
    try {
      await apiRequest('/api/v1/subjects', {
        method: 'POST',
        body: JSON.stringify({
          program_id: Number(subjectForm.program_id),
          semester: Number(subjectForm.semester),
          code: subjectForm.code.trim(),
          name: subjectForm.name.trim(),
        }),
      });

      setSubjectForm({
        program_id: '',
        semester: '1',
        code: '',
        name: '',
      });

      toast('Subject created successfully.');
      await load();
    } catch (error) {
      toast(showError(error), 'error');
    } finally {
      setSaving('');
    }
  };

  const subjectProgram = programs.find(
    program => String(program.id) === subjectForm.program_id
  );

  const programRows = programs.map(program => ({
    ...program,
    department_name: departments.find(
      department => String(department.id) === String(program.department_id)
    )?.name || '—',
  }));

  const subjectRows = subjects.map(subject => ({
    ...subject,
    program_name: programs.find(
      program => String(program.id) === String(subject.program_id)
    )?.name || '—',
    semester_label: `Semester ${subject.semester}`,
  }));

  return (
    <>
      <PageHeader
        title="Academic Management"
        sub="Admin controls departments, programs, semesters and subjects."
      />

      <div className="card" style={{ marginBottom: 18 }}>
        <h3>1. Add Department</h3>
        <form onSubmit={addDepartment}>
          <Field label="Department name">
            <input
              value={departmentName}
              onChange={event => setDepartmentName(event.target.value)}
              placeholder="e.g. Computer Science"
              required
            />
          </Field>
          <button className="btn primary" disabled={saving !== ''}>
            {saving === 'department' ? 'Saving...' : 'Add Department'}
          </button>
        </form>
      </div>

      <div className="card" style={{ marginBottom: 18 }}>
        <h3>2. Add Program</h3>
        <form onSubmit={addProgram}>
          <div className="form-grid">
            <Field label="Department">
              <select
                value={programForm.department_id}
                onChange={event => setProgramForm(prev => ({
                  ...prev,
                  department_id: event.target.value,
                }))}
                required
              >
                <option value="">Select Department</option>
                {departments.map(department => (
                  <option key={department.id} value={department.id}>
                    {department.name}
                  </option>
                ))}
              </select>
            </Field>

            <Field label="Program code">
              <input
                value={programForm.code}
                onChange={event => setProgramForm(prev => ({
                  ...prev,
                  code: event.target.value.toUpperCase(),
                }))}
                placeholder="e.g. BSC"
                maxLength={30}
                required
              />
            </Field>

            <Field label="Program name">
              <input
                value={programForm.name}
                onChange={event => setProgramForm(prev => ({
                  ...prev,
                  name: event.target.value,
                }))}
                placeholder="e.g. Bachelor of Science"
                maxLength={150}
                required
              />
            </Field>

            <Field label="Total semesters">
              <select
                value={programForm.semesters}
                onChange={event => setProgramForm(prev => ({
                  ...prev,
                  semesters: event.target.value,
                }))}
              >
                {Array.from({ length: 16 }, (_, index) => index + 1).map(number => (
                  <option key={number} value={number}>{number}</option>
                ))}
              </select>
            </Field>
          </div>

          <button className="btn primary" disabled={saving !== '' || departments.length === 0}>
            {saving === 'program' ? 'Saving...' : 'Add Program'}
          </button>
        </form>
      </div>

      <div className="card" style={{ marginBottom: 18 }}>
        <h3>3. Add Subject</h3>
        <form onSubmit={addSubject}>
          <div className="form-grid">
            <Field label="Program">
              <select
                value={subjectForm.program_id}
                onChange={event => setSubjectForm(prev => ({
                  ...prev,
                  program_id: event.target.value,
                  semester: '1',
                }))}
                required
              >
                <option value="">Select Program</option>
                {programs.map(program => (
                  <option key={program.id} value={program.id}>
                    {program.name} ({program.code})
                  </option>
                ))}
              </select>
            </Field>

            <Field label="Semester">
              <select
                value={subjectForm.semester}
                onChange={event => setSubjectForm(prev => ({
                  ...prev,
                  semester: event.target.value,
                }))}
                disabled={!subjectProgram}
                required
              >
                {Array.from(
                  { length: Number(subjectProgram?.semesters) || 0 },
                  (_, index) => index + 1
                ).map(number => (
                  <option key={number} value={number}>Semester {number}</option>
                ))}
              </select>
            </Field>

            <Field label="Subject code">
              <input
                value={subjectForm.code}
                onChange={event => setSubjectForm(prev => ({
                  ...prev,
                  code: event.target.value.toUpperCase(),
                }))}
                placeholder="e.g. BSC101"
                maxLength={30}
                required
              />
            </Field>

            <Field label="Subject name">
              <input
                value={subjectForm.name}
                onChange={event => setSubjectForm(prev => ({
                  ...prev,
                  name: event.target.value,
                }))}
                placeholder="e.g. Mathematics"
                maxLength={150}
                required
              />
            </Field>
          </div>

          <button className="btn primary" disabled={saving !== '' || programs.length === 0 || !subjectProgram}>
            {saving === 'subject' ? 'Saving...' : 'Add Subject'}
          </button>
        </form>
      </div>

      {loading ? (
        <LoadingState />
      ) : (
        <>
          <div className="card" style={{ marginBottom: 18 }}>
            <h3>Departments</h3>
            <DataTable
              columns={[
                { key: 'id', label: 'ID' },
                { key: 'name', label: 'Department' },
              ]}
              rows={departments}
              empty="No departments found."
            />
          </div>

          <div className="card" style={{ marginBottom: 18 }}>
            <h3>Programs and Semesters</h3>
            <DataTable
              columns={[
                { key: 'id', label: 'ID' },
                { key: 'department_name', label: 'Department' },
                { key: 'code', label: 'Code' },
                { key: 'name', label: 'Program' },
                { key: 'semesters', label: 'Total Semesters' },
              ]}
              rows={programRows}
              empty="No programs found."
            />
          </div>

          <div className="card">
            <h3>Subjects</h3>
            <DataTable
              columns={[
                { key: 'id', label: 'ID' },
                { key: 'program_name', label: 'Program' },
                { key: 'semester_label', label: 'Semester' },
                { key: 'code', label: 'Code' },
                { key: 'name', label: 'Subject' },
              ]}
              rows={subjectRows}
              empty="No subjects found."
            />
          </div>
        </>
      )}
    </>
  );
}
export function UploadedRecords() {
  const [papers, setPapers] = useState([]);
  const [sheets, setSheets] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState('');

  const value = (row, camel, snake) => row?.[camel] ?? row?.[snake];

  const load = async () => {
    setLoading(true);
    setError('');
    try {
      const data = await apiRequest('/api/v1/exams/uploaded-records');
      setPapers(Array.isArray(data?.questionPapers) ? data.questionPapers :
        Array.isArray(data?.question_papers) ? data.question_papers : []);
      setSheets(Array.isArray(data?.answerSheets) ? data.answerSheets :
        Array.isArray(data?.answer_sheets) ? data.answer_sheets : []);
    } catch (err) {
      setError(showError(err));
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => { load(); }, []);

  const openFile = async (examId, submissionId, kind) => {
    const key = `${kind}-${submissionId || examId}`;
    let tab = null;

    try {
      setBusy(key);

      // Open the tab immediately from the user click to avoid popup blocking.
      tab = window.open('about:blank', '_blank');

      const path = kind === 'paper'
        ? `/api/v1/exams/${examId}/question-paper`
        : `/api/v1/exams/${examId}/submissions/${submissionId}/file`;

      const blob = await apiBlob(path);
      const url = URL.createObjectURL(blob);

      if (tab) {
        tab.location.href = url;
      } else {
        const link = document.createElement('a');
        link.href = url;
        link.target = '_blank';
        link.rel = 'noopener';
        document.body.appendChild(link);
        link.click();
        link.remove();
      }

      // Keep the object URL alive for the opened document.
      setTimeout(() => URL.revokeObjectURL(url), 10 * 60 * 1000);
    } catch (err) {
      if (tab) tab.close();
      setError(showError(err));
    } finally {
      setBusy('');
    }
  };

  const paperRows = papers.map(p => ({
    ...p,
    exam_id: value(p, 'examId', 'exam_id'),
    exam_title: value(p, 'examTitle', 'exam_title'),
    subject_name: value(p, 'subjectName', 'subject_name'),
    max_marks: value(p, 'maxMarks', 'max_marks'),
    original_name: value(p, 'originalName', 'original_name'),
  }));

  const sheetRows = sheets.map(s => ({
    ...s,
    submission_id: value(s, 'submissionId', 'submission_id'),
    exam_id: value(s, 'examId', 'exam_id'),
    exam_title: value(s, 'examTitle', 'exam_title'),
    subject_name: value(s, 'subjectName', 'subject_name'),
    max_marks: value(s, 'maxMarks', 'max_marks'),
    student_name: value(s, 'studentName', 'student_name'),
    enrollment_no: value(s, 'enrollmentNo', 'enrollment_no'),
    original_name: value(s, 'originalName', 'original_name'),
    uploaded_at: value(s, 'uploadedAt', 'uploaded_at'),
  }));

  return <>
    <PageHeader
      title="Uploaded Records"
      sub="Admin-only register of uploaded question papers and answer sheets"
    >
      <button className="btn ghost" onClick={load} disabled={loading}>
        {loading ? 'Refreshing…' : 'Refresh Records'}
      </button>
    </PageHeader>

    {error && <p className="error">{error}</p>}

    {loading ? <LoadingState /> : <>
      <div className="grid g2" style={{ marginBottom: 22 }}>
        <StatCard icon={FileText} label="Question Papers" value={papers.length} />
        <StatCard icon={ClipboardList} label="Answer Sheets" value={sheets.length} />
      </div>

      <div className="card" style={{ marginBottom: 22 }}>
        <h2>Question Paper Records</h2>
        <DataTable
          rows={paperRows}
          empty="No question papers have been uploaded."
          columns={[
            { key: 'exam_id', label: 'Exam ID' },
            { key: 'exam_title', label: 'Examination' },
            { key: 'subject_name', label: 'Subject' },
            { key: 'max_marks', label: 'Maximum Marks' },
            { key: 'original_name', label: 'Original File Name' },
            { key: 'status', label: 'Exam Status', render: r => <StatusBadge status={r.status} /> },
            {
              key: 'action',
              label: 'File',
              render: r => (
                <button
                  className="btn primary sm"
                  disabled={busy !== ''}
                  onClick={() => openFile(r.exam_id, null, 'paper')}
                >
                  {busy === `paper-${r.exam_id}` ? 'Opening…' : 'Preview / Download'}
                </button>
              )
            }
          ]}
        />
      </div>

      <div className="card">
        <h2>Answer Sheet Records</h2>
        <DataTable
          rows={sheetRows}
          empty="No answer sheets have been uploaded."
          columns={[
            { key: 'submission_id', label: 'Submission ID' },
            { key: 'exam_id', label: 'Exam ID' },
            { key: 'student_name', label: 'Student Name' },
            { key: 'enrollment_no', label: 'Enrollment Number' },
            { key: 'exam_title', label: 'Examination' },
            { key: 'subject_name', label: 'Subject' },
            { key: 'original_name', label: 'Original File Name' },
            { key: 'uploaded_at', label: 'Upload Date', render: r => r.uploaded_at ? new Date(r.uploaded_at).toLocaleString() : '—' },
            { key: 'status', label: 'Upload Status', render: r => <StatusBadge status={r.status} /> },
            {
              key: 'action',
              label: 'File',
              render: r => (
                <button
                  className="btn primary sm"
                  disabled={busy !== ''}
                  onClick={() => openFile(r.exam_id, r.submission_id, 'sheet')}
                >
                  {busy === `sheet-${r.submission_id}` ? 'Opening…' : 'Preview / Download'}
                </button>
              )
            }
          ]}
        />
      </div>
    </>}
  </>;
}
export function UploadPaper() { return <ExamFileUpload kind="question-paper" title="Question Papers" fieldLabel="Exam ID" />; }
export function UploadSheets() { return <ExamFileUpload kind="submissions" title="Answer Sheets" fieldLabel="Exam ID" />; }
function ExamFileUpload({kind,title,fieldLabel}) {
  const toast = useToast();
  const [examId,setExamId] = useState('');
  const [enrollmentNo,setEnrollmentNo] = useState('');
  const [file,setFile] = useState(null);
  const [busy,setBusy] = useState(false);
  const [uploaded,setUploaded] = useState(null);

  useEffect(() => {
    if (kind !== 'question-paper') return;

    if (!/^\d+$/.test(examId)) {
      setUploaded(null);
      return;
    }

    let active = true;
    setUploaded(null);

    apiRequest(`/api/v1/exams/${encodeURIComponent(examId)}/question-paper/info`)
      .then(data => {
        if (active) setUploaded(data.uploaded ? data : null);
      })
      .catch(() => {
        if (active) setUploaded(null);
      });

    return () => {
      active = false;
    };
  }, [examId, kind]);

  const submit = async (e) => {
    e.preventDefault();

    if (!examId || !file) return;

    if (kind === 'submissions' && !enrollmentNo.trim()) {
      return toast('Enter the student enrollment number','error');
    }

    const body = new FormData();
    body.append('file',file);

    if (kind === 'submissions') {
      body.append('enrollment_no',enrollmentNo.trim());
    }

    setBusy(true);

    try {
      const data = await apiRequest(
        `/api/v1/exams/${encodeURIComponent(examId)}/${kind}`,
        {method:'POST',body}
      );

      setUploaded(data);
      toast(`${title} uploaded successfully`);
      setFile(null);
    } catch (err) {
      toast(showError(err),'error');
    } finally {
      setBusy(false);
    }
  };

  const showUploaded = uploaded && (
    kind === 'submissions' || uploaded.uploaded || uploaded.original_name
  );

  return <>
    <PageHeader
      title={title}
      sub="Files are stored by Spring Boot; answer-sheet uploads are linked to the student's enrollment number"
    />

    <form className="card" style={{maxWidth:650}} onSubmit={submit}>
      <Field label={fieldLabel}>
        <input
          type="number"
          min="1"
          value={examId}
          onChange={e => setExamId(e.target.value)}
          required
        />
      </Field>

      {kind === 'submissions' && (
        <Field label="Student enrollment number">
          <input
            value={enrollmentNo}
            onChange={e => setEnrollmentNo(e.target.value)}
            placeholder="e.g. BCA001"
            required
          />
        </Field>
      )}

      <Field label="Choose PDF or image">
        <input
          type="file"
          accept=".pdf,.png,.jpg,.jpeg"
          onChange={e => setFile(e.target.files?.[0] || null)}
          required
        />
      </Field>

      <button className="btn primary" disabled={busy}>
        {busy ? 'Uploading…' : 'Upload file'}
      </button>
    </form>

    {showUploaded && (
      <div className="card" style={{maxWidth:650,marginTop:16}}>
        <h3>
          {kind === 'question-paper' ? 'Question paper available' : 'Upload successful'}
        </h3>

        <p>
          File: <b>{uploaded.original_name || uploaded.originalName || 'Filename not recorded for this existing paper'}</b>
        </p>

        {uploaded.id && (
          <p>
            Submission ID: <b>{uploaded.id}</b> — use this ID on the Evaluation page.
          </p>
        )}

        {(uploaded.exam_id || uploaded.examId) && (
          <p>Exam ID: {uploaded.exam_id || uploaded.examId}</p>
        )}
      </div>
    )}
  </>;
}
export function Processing() {
  const toast = useToast();
  const [examId, setExamId] = useState('');
  const [submissionId, setSubmissionId] = useState('');
  const [language, setLanguage] = useState('eng');
  const [busy, setBusy] = useState(false);
  const [result, setResult] = useState(null);
  const [error, setError] = useState('');
  const run = async (e) => {
    e.preventDefault(); setBusy(true); setError(''); setResult(null);
    try {
      const data = await apiRequest(`/api/v1/exams/${encodeURIComponent(examId)}/submissions/${encodeURIComponent(submissionId)}/evaluate`, {
        method: 'POST', body: JSON.stringify({ language }),
      });
      setResult(data); toast('AI evaluation completed. Faculty review is required.');
    } catch (err) { setError(showError(err)); toast(showError(err), 'error'); }
    finally { setBusy(false); }
  };
  const evaluation = result?.ai_result?.evaluation;
  const questions = evaluation?.question_evaluations || [];
  return <><PageHeader title="AI Answer Evaluation" sub="FastAPI OCR + Gemini evaluation through the authenticated Spring Boot API"/>
    <div className="card" style={{maxWidth:760}}>
      <h3>Start an evaluation</h3>
      <p className="muted">Upload the question paper and student answer sheet first. The backend sends the stored files to the private FastAPI service; AI keys are never exposed to this browser.</p>
      <form onSubmit={run}>
        <div className="grid g2">
          <Field label="Exam ID"><input type="number" min="1" value={examId} onChange={e=>setExamId(e.target.value)} required placeholder="e.g. 1"/></Field>
          <Field label="Submission ID"><input type="number" min="1" value={submissionId} onChange={e=>setSubmissionId(e.target.value)} required placeholder="e.g. 1"/></Field>
          <Field label="OCR language"><select value={language} onChange={e=>setLanguage(e.target.value)}><option value="eng">English</option><option value="hin">Hindi</option><option value="eng+hin">English + Hindi</option></select></Field>
        </div>
        <button className="btn primary" disabled={busy}>{busy?'Running OCR and evaluation…':'Run AI Evaluation'}</button>
      </form>
      {error && <p className="error" role="alert">{error}</p>}
    </div>
    {result && <div className="card" style={{marginTop:16}}>
      <h3>Evaluation result · Job #{result.job_id}</h3>
      <div className="grid g3"><StatCard icon={FileText} label="AI status" value={evaluation?.status || result.status}/><StatCard icon={ClipboardList} label="Awarded marks" value={evaluation?.total_awarded_marks ?? 'Needs review'}/><StatCard icon={GraduationCap} label="Maximum marks" value={evaluation?.total_max_marks ?? '—'}/></div>
      <p className="muted">Faculty approval required: {String(result.faculty_approval_required)}</p>
      {evaluation?.overall_feedback && <p>{evaluation.overall_feedback}</p>}
      <DataTable rows={questions} empty="No question evaluations were returned." columns={[
        {key:'question_number',label:'Question'}, {key:'max_marks',label:'Maximum'},
        {key:'awarded_marks',label:'Suggested marks',render:r=>r.awarded_marks ?? 'Review'},
        {key:'status',label:'AI status'}, {key:'review_required',label:'Review required',render:r=>r.review_required?'Yes':'Check'}
      ]}/>
      <p className="muted">Saved {result.stored_question_evaluations} question evaluation(s) in MySQL. AI suggestions are not published automatically.</p>
    </div>}
  </>;
}
