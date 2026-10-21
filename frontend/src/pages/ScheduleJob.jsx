import { useEffect, useState } from 'react';
import { Link, useLocation } from 'react-router-dom';
import AppShell from '../components/AppShell';
import {
  addDays,
  addSampleJobs,
  checkSchedule,
  formatDate,
  formatTime,
  isValidISO,
  jobsForUser,
  loadAvailability,
  loadJobs,
  statusInfo,
  syncAcceptedQuotes,
  todayISO,
  updateJob,
} from '../js/jobs';
import './Scheduling.css';

function validateField(name, value) {
  switch (name) {
    case 'jobId':
      return value ? '' : 'Choose which job you are scheduling.';
    case 'date':
      if (!isValidISO(value)) return 'Pick a start date.';
      if (value < todayISO()) return 'The start date cannot be in the past.';
      return '';
    case 'startTime':
      return value ? '' : 'Pick a start time.';
    case 'durationDays': {
      const days = Number(value);
      if (!Number.isInteger(days) || days < 1 || days > 60) return 'Enter a whole number of days from 1 to 60.';
      return '';
    }
    default:
      return '';
  }
}

function ScheduleJob() {
  const { state } = useLocation();
  const user = state?.user;
  const isContractor = user?.role === 'contractor';

  const [jobs, setJobs] = useState([]);
  const [jobId, setJobId] = useState(state?.jobId || '');
  const [date, setDate] = useState('');
  const [startTime, setStartTime] = useState('09:00');
  const [durationDays, setDurationDays] = useState('1');
  const [errors, setErrors] = useState({});
  const [formError, setFormError] = useState('');
  const [done, setDone] = useState(null);

  useEffect(() => {
    if (!user || !isContractor) return;
    syncAcceptedQuotes(user).then(() => setJobs(jobsForUser(user)));
  }, [user, isContractor]);

  if (!user || !isContractor) {
    return (
      <main className="page">
        <div className="card">
          <h1>Contractors only</h1>
          <p className="lede">Log in as a contractor to schedule jobs.</p>
          <Link to="/login/contractor">Contractor login</Link>
        </div>
      </main>
    );
  }

  const open = jobs.filter((job) => job.status !== 'completed');
  const job = jobs.find((item) => item.id === jobId);
  const values = { jobId, date, startTime, durationDays };

  const warnings = job && isValidISO(date) && !validateField('durationDays', durationDays)
    ? checkSchedule(loadAvailability(user.id), loadJobs(), job, {
      date,
      startTime,
      durationDays: Number(durationDays),
    })
    : [];

  const handleBlur = (name) => {
    setErrors((previous) => ({ ...previous, [name]: validateField(name, values[name]) }));
  };

  const clearError = (name) => {
    if (errors[name]) setErrors((previous) => ({ ...previous, [name]: '' }));
  };

  const pickJob = (id) => {
    setJobId(id);
    clearError('jobId');
    const chosen = jobs.find((item) => item.id === id);
    if (chosen) {
      setDate(chosen.scheduledDate && chosen.scheduledDate >= todayISO() ? chosen.scheduledDate : '');
      setStartTime(chosen.startTime || '09:00');
      setDurationDays(String(chosen.durationDays || 1));
    }
  };

  const loadSamples = () => {
    addSampleJobs(user);
    setJobs(jobsForUser(user));
  };

  const handleSubmit = (e) => {
    e.preventDefault();
    setFormError('');

    const found = {};
    Object.keys(values).forEach((name) => {
      const problem = validateField(name, values[name]);
      if (problem) found[name] = problem;
    });
    setErrors(found);
    if (Object.keys(found).length > 0) {
      setFormError('Fix the highlighted fields, then save again.');
      return;
    }

    const days = Number(durationDays);
    const wasScheduled = Boolean(job.scheduledDate);
    const updated = updateJob(
      job.id,
      { scheduledDate: date, startTime, durationDays: days, status: job.status === 'on_hold' ? 'scheduled' : job.status },
      {
        status: job.status === 'on_hold' ? 'scheduled' : job.status,
        note: `${wasScheduled ? 'Rescheduled' : 'Scheduled'} for ${formatDate(date)} at ${formatTime(startTime)}`,
      },
    );

    if (!updated) {
      setFormError('That job could not be found. Reload the page and try again.');
      return;
    }
    setDone({ job: updated, warnings });
  };

  const scheduleAnother = () => {
    setDone(null);
    setJobs(jobsForUser(user));
    setJobId('');
    setDate('');
    setErrors({});
  };

  if (done) {
    const { job: saved } = done;
    return (
      <AppShell user={user} title="Job scheduled" lede="The customer can see this on their schedule.">
        <section className="card confirm-card" role="status">
          <div className="confirm-head">
            <span className="confirm-check" aria-hidden="true">&#10003;</span>
            <div>
              <h2>{saved.title}</h2>
              <p className="muted">for {saved.customerUsername}</p>
            </div>
          </div>
          <dl className="confirm-summary">
            <div className="confirm-row"><dt>Starts</dt><dd>{formatDate(saved.scheduledDate)} at {formatTime(saved.startTime)}</dd></div>
            <div className="confirm-row">
              <dt>Ends</dt>
              <dd>{formatDate(addDays(saved.scheduledDate, saved.durationDays - 1))}</dd>
            </div>
            <div className="confirm-row"><dt>Length</dt><dd>{saved.durationDays} {saved.durationDays === 1 ? 'day' : 'days'}</dd></div>
          </dl>
          {done.warnings.length > 0 && (
            <div className="notice" role="alert">
              <p><strong>Saved with a heads up:</strong></p>
              <ul>{done.warnings.map((warning) => <li key={warning}>{warning}</li>)}</ul>
            </div>
          )}
          <div className="actions actions-inline">
            <Link className="btn btn-primary" to="/schedule" state={{ user }}>View schedule</Link>
            <button type="button" className="btn btn-secondary" onClick={scheduleAnother}>Schedule another</button>
          </div>
        </section>
      </AppShell>
    );
  }

  return (
    <AppShell
      user={user}
      title="Schedule a job"
      lede="Pick a job, choose when you will do it, and we check it against your availability."
    >
      {open.length === 0 ? (
        <div className="card empty">
          <h2>No jobs to schedule yet</h2>
          <p className="muted">
            Jobs appear here once a customer accepts one of your quotes. To try the page now, add a few sample jobs.
          </p>
          <div className="actions actions-inline">
            <button type="button" className="btn btn-primary" onClick={loadSamples}>Add sample jobs</button>
            <Link className="btn btn-secondary" to="/open-projects" state={{ user }}>Browse open projects</Link>
          </div>
        </div>
      ) : (
        <form className="card form" onSubmit={handleSubmit} noValidate>
          <div className="field">
            <label htmlFor="job">Job</label>
            <select
              id="job"
              value={jobId}
              aria-invalid={errors.jobId ? 'true' : undefined}
              onChange={(e) => pickJob(e.target.value)}
              onBlur={() => handleBlur('jobId')}
            >
              <option value="">Choose a job...</option>
              {open.map((item) => (
                <option key={item.id} value={item.id}>
                  {item.title} ({item.customerUsername}){item.scheduledDate ? '' : ' - not scheduled'}
                </option>
              ))}
            </select>
            {errors.jobId && <p className="field-error" role="alert">{errors.jobId}</p>}
          </div>

          {job && (
            <div className="job-summary">
              <strong>{job.title}</strong>
              <span className="muted">
                {job.customerUsername} - {job.trade || 'Trade not set'} - {statusInfo(job.status).label}
              </span>
              {job.scheduledDate && (
                <span className="muted">
                  Currently {formatDate(job.scheduledDate)}{job.startTime ? ` at ${formatTime(job.startTime)}` : ''}
                </span>
              )}
            </div>
          )}

          <div className="form-row">
            <div className="field">
              <label htmlFor="date">Start date</label>
              <input
                id="date"
                type="date"
                min={todayISO()}
                value={date}
                aria-invalid={errors.date ? 'true' : undefined}
                onChange={(e) => { setDate(e.target.value); clearError('date'); }}
                onBlur={() => handleBlur('date')}
              />
              {errors.date && <p className="field-error" role="alert">{errors.date}</p>}
            </div>
            <div className="field">
              <label htmlFor="startTime">Start time</label>
              <input
                id="startTime"
                type="time"
                value={startTime}
                aria-invalid={errors.startTime ? 'true' : undefined}
                onChange={(e) => { setStartTime(e.target.value); clearError('startTime'); }}
                onBlur={() => handleBlur('startTime')}
              />
              {errors.startTime && <p className="field-error" role="alert">{errors.startTime}</p>}
            </div>
            <div className="field">
              <label htmlFor="durationDays">Days of work</label>
              <input
                id="durationDays"
                type="number"
                min="1"
                max="60"
                value={durationDays}
                aria-invalid={errors.durationDays ? 'true' : undefined}
                onChange={(e) => { setDurationDays(e.target.value); clearError('durationDays'); }}
                onBlur={() => handleBlur('durationDays')}
              />
              {errors.durationDays && <p className="field-error" role="alert">{errors.durationDays}</p>}
            </div>
          </div>

          {warnings.length > 0 && (
            <div className="notice" role="status">
              <p><strong>Heads up. You can still save this schedule.</strong></p>
              <ul>{warnings.map((warning) => <li key={warning}>{warning}</li>)}</ul>
              <p className="muted">
                <Link to="/availability" state={{ user }}>Change your availability</Link>
              </p>
            </div>
          )}

          {formError && <p className="form-error" role="alert">{formError}</p>}

          <button type="submit" className="btn btn-primary btn-full">Save schedule</button>
        </form>
      )}
    </AppShell>
  );
}

export default ScheduleJob;
