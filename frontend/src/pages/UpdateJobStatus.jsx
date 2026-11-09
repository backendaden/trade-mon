import { useEffect, useState } from 'react';
import { Link, useLocation } from 'react-router-dom';
import AppShell from '../components/AppShell';
import {
  STATUSES,
  STEPS,
  formatDate,
  jobsForUser,
  statusInfo,
  updateJob,
} from '../js/jobs';
import './Scheduling.css';

const NOTE_MAX = 300;

const HINTS = {
  scheduled: 'Booked but work has not begun.',
  in_progress: 'You are on site and working.',
  on_hold: 'Paused. Add a short reason.',
  completed: 'All work is finished.',
};

function validateField(name, value, context) {
  switch (name) {
    case 'jobId':
      return value ? '' : 'Choose the job you are updating.';
    case 'status':
      if (!value) return 'Choose a status.';
      return '';
    case 'note': {
      const text = String(value || '').trim();
      if (context.status === 'on_hold' && text === '') return 'Tell the customer why the job is on hold.';
      if (text.length > NOTE_MAX) return `Keep the note to ${NOTE_MAX} characters or fewer.`;
      return '';
    }
    default:
      return '';
  }
}

async function requestJobs(path = '', change) {
  const response = await fetch(`http://localhost:8080/api/job-status${path}`, {
    credentials: 'include',
    ...(change && {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json', 'X-Requested-With': 'TradeMon' },
      body: JSON.stringify(change),
    }),
  });
  const data = await response.json().catch(() => null);
  if (!response.ok || !data) throw new Error(data?.message || 'Could not load or save job status.');
  return data;
}

function UpdateJobStatus() {
  const { state } = useLocation();
  const user = state?.user;
  const isContractor = user?.role === 'contractor';

  const [jobs, setJobs] = useState([]);
  const [jobId, setJobId] = useState('');
  const [status, setStatus] = useState('');
  const [note, setNote] = useState('');
  const [errors, setErrors] = useState({});
  const [formError, setFormError] = useState('');
  const [done, setDone] = useState(null);

  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [loadError, setLoadError] = useState('');
  const [revision, setRevision] = useState(0);

  useEffect(() => {
    if (!user || !isContractor) return;
    let active = true;
    requestJobs().then(loaded => {
      if (!active) return;
      setLoadError('');
      setJobs(loaded);
      const chosen = loaded.find(item => item.id === state?.quoteId);
      if (chosen) {
        setJobId(String(chosen.id));
        setStatus(chosen.status);
      }
    }).catch(error => {
      if (active) setLoadError(error.message || 'Could not reach the server.');
    }).finally(() => {
      if (active) setLoading(false);
    });
    return () => { active = false; };
  }, [user, isContractor, state?.quoteId, revision]);

  if (!user || !isContractor) {
    return (
      <main className="page">
        <div className="card">
          <h1>Contractors only</h1>
          <p className="lede">Log in as a contractor to update job status.</p>
          <Link to="/login/contractor">Contractor login</Link>
        </div>
      </main>
    );
  }

  const job = jobs.find((item) => String(item.id) === jobId);
  const context = { status };

  const pickJob = (id) => {
    setJobId(id);
    setNote('');
    const chosen = jobs.find((item) => String(item.id) === id);
    setStatus(chosen ? chosen.status : '');
    setErrors({});
    setFormError('');
  };

  const pickStatus = (value) => {
    setStatus(value);
    setErrors((previous) => ({ ...previous, status: '', note: '' }));
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setFormError('');

    const found = {};
    [['jobId', jobId], ['status', status], ['note', note]].forEach(([name, value]) => {
      const problem = validateField(name, value, context);
      if (problem) found[name] = problem;
    });
    setErrors(found);
    if (Object.keys(found).length > 0) {
      setFormError('Fix the highlighted fields, then save again.');
      return;
    }

    if (status === job.status && note.trim() === '') {
      setFormError('The job is already marked that way. Pick a different status or add a note.');
      return;
    }

    setSaving(true);
    try {
      const updated = await requestJobs(`/${job.id}`, { status, note: note.trim() });
      setJobs(previous => previous.map(item => item.id === updated.id ? updated : item));
      // Keep the existing scheduling and history screens in sync in this browser.
      const cached = jobsForUser(user).find(item => item.sourceQuoteId === updated.id);
      if (cached) updateJob(cached.id, { status: updated.status }, {
        status: updated.status, note: note.trim() || `Marked ${statusInfo(updated.status).label.toLowerCase()}`,
      });
      setDone(updated);
    } catch (error) {
      setFormError(error.message || 'Could not save job status. Try again.');
    } finally {
      setSaving(false);
    }
  };

  const retryLoad = () => {
    setLoading(true);
    setRevision(value => value + 1);
  };

  const updateAnother = () => {
    setDone(null);
    setJobId('');
    setStatus('');
    setNote('');
    setErrors({});
  };

  if (done) {
    return (
      <AppShell user={user} title="Status updated" lede="Your change has been saved.">
        <section className="card confirm-card" role="status">
          <div className="confirm-head">
            <span className="confirm-check" aria-hidden="true">&#10003;</span>
            <div>
              <h2>{done.title}</h2>
              <p className="muted">for {done.customerUsername}</p>
            </div>
          </div>
          <p>
            Now <span className={`status-badge is-${done.status}`}>{statusInfo(done.status).label}</span>
          </p>
          <div className="actions actions-inline">
            <button type="button" className="btn btn-secondary" onClick={updateAnother}>Update another job</button>
          </div>
        </section>
      </AppShell>
    );
  }

  const currentStep = job ? statusInfo(job.status).step : 0;

  return (
    <AppShell
      user={user}
      title="Update job status"
      lede="Let your customer know where the work stands. Every change is saved in the job history."
    >
      {loading ? <p role="status">Loading assigned jobs...</p> : loadError ? (
        <section className="card">
          <p role="alert">{loadError}</p>
          <button type="button" onClick={retryLoad}>Try again</button>
        </section>
      ) : jobs.length === 0 ? (
        <div className="card empty">
          <h2>No jobs yet</h2>
          <p className="muted">
            Jobs appear here once a customer accepts one of your quotes.
          </p>
        </div>
      ) : (
        <form className="card form" onSubmit={handleSubmit} noValidate>
          <div className="field">
            <label htmlFor="job">Job</label>
            <select
              disabled={saving}
              id="job"
              value={jobId}
              aria-invalid={errors.jobId ? 'true' : undefined}
              onChange={(e) => pickJob(e.target.value)}
            >
              <option value="">Choose a job...</option>
              {jobs.map((item) => (
                <option key={item.id} value={item.id}>
                  {item.title} ({item.customerUsername}) - {statusInfo(item.status).label}
                </option>
              ))}
            </select>
            {errors.jobId && <p className="field-error" role="alert">{errors.jobId}</p>}
          </div>

          {job && (
            <div className="job-summary">
              <strong>{job.title}</strong>
              <span className="muted">
                {job.customerUsername}
                {job.scheduledDate ? ` - starts ${formatDate(job.scheduledDate)}` : ' - not scheduled yet'}
              </span>
              <ol className={`progress-track${job.status === 'on_hold' ? ' is-hold' : ''}`} aria-label="Current progress">
                {STEPS.map((label, index) => (
                  <li
                    key={label}
                    className={`progress-step${index < currentStep ? ' is-done' : ''}${index === currentStep ? ' is-current' : ''}`}
                  >
                    {label}
                  </li>
                ))}
              </ol>
            </div>
          )}

          <fieldset disabled={saving} className="field" style={{ border: 'none', padding: 0, margin: 0 }}>
            <legend className="section-label">New status</legend>
            <div className="status-options">
              {STATUSES.map((option) => (
                <label key={option.value} className={`status-option${status === option.value ? ' is-picked' : ''}`}>
                  <input
                    type="radio"
                    name="status"
                    value={option.value}
                    checked={status === option.value}
                    onChange={() => pickStatus(option.value)}
                  />
                  <span className={`status-badge is-${option.value}`}>{option.label}</span>
                  <span className="muted">{HINTS[option.value]}</span>
                </label>
              ))}
            </div>
            {errors.status && <p className="field-error" role="alert">{errors.status}</p>}
          </fieldset>

          <div className="field">
            <label htmlFor="note">Note for the customer {status === 'on_hold' ? '' : '(optional)'}</label>
            <textarea
              disabled={saving}
              id="note"
              rows="3"
              value={note}
              aria-invalid={errors.note ? 'true' : undefined}
              onChange={(e) => { setNote(e.target.value); setErrors((previous) => ({ ...previous, note: '' })); }}
              onBlur={() => setErrors((previous) => ({ ...previous, note: validateField('note', note, context) }))}
            />
            <p className={`char-count${note.length > NOTE_MAX ? ' is-over' : ''}`}>{note.length} / {NOTE_MAX}</p>
            {errors.note && <p className="field-error" role="alert">{errors.note}</p>}
          </div>

          {formError && <p className="form-error" role="alert">{formError}</p>}

          <button type="submit" disabled={saving} className="btn btn-primary btn-full">{saving ? 'Saving...' : 'Save status'}</button>
        </form>
      )}
    </AppShell>
  );
}

export default UpdateJobStatus;
