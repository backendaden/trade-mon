import { useRef, useState } from 'react';
import { Link, useLocation } from 'react-router-dom';
import AppShell from '../components/AppShell';
import useScheduledJobs from '../hooks/useScheduledJobs';
import useContractorAvailability from '../hooks/useContractorAvailability';
import { cancelScheduledJob, checkSchedule, formatDate, formatTime, isValidISO, saveJob, statusInfo, todayISO } from '../js/jobs';
import './Scheduling.css';

function validateField(name, value) {
  if (name === 'jobId') return value ? '' : 'Choose which job you are scheduling.';
  if (name === 'date') return !isValidISO(value) ? 'Pick a start date.' : value < todayISO() ? 'The start date cannot be in the past.' : '';
  if (name === 'startTime' || name === 'endTime') return /^([01]\d|2[0-3]):[0-5]\d$/.test(value) ? '' : 'Pick a valid time.';
  if (name === 'durationDays') return Number.isInteger(Number(value)) && Number(value) >= 1 && Number(value) <= 365 ? '' : 'Enter a whole number of days from 1 to 365.';
  return '';
}

export default function ScheduleJob() {
  const { state } = useLocation();
  const user = state?.user;
  const { jobs, loading, error, reload } = useScheduledJobs(user);
  if (user?.role !== 'contractor') return <main className="page"><div className="card">
    <h1>Contractors only</h1><Link to="/login/contractor">Contractor login</Link></div></main>;
  return <AppShell user={user} title="Schedule a job" lede="Choose a daily working window for your accepted project.">
    {loading ? <p role="status">Loading jobs...</p> : error ? <div className="card">
      <p role="alert">{error}</p><button type="button" onClick={reload}>Retry jobs</button></div>
      : <ScheduleForm key={user.id} user={user} initialJobs={jobs} initialId={state?.jobId} reloadJobs={reload} />}
  </AppShell>;
}

function ScheduleForm({ user, initialJobs, initialId, reloadJobs }) {
  const [jobs, setJobs] = useState(initialJobs);
  const initial = initialJobs.find(item => String(item.id) === String(initialId));
  const [jobId, setJobId] = useState(initial ? String(initial.id) : '');
  const [date, setDate] = useState(initial?.scheduledDate || '');
  const [startTime, setStartTime] = useState(initial?.startTime?.slice(0, 5) || '09:00');
  const [endTime, setEndTime] = useState(initial?.endTime?.slice(0, 5) || '17:00');
  const [durationDays, setDurationDays] = useState(String(initial?.durationDays || 1));
  const [errors, setErrors] = useState({});
  const [formError, setFormError] = useState('');
  const [done, setDone] = useState(null);
  const [notice, setNotice] = useState('');
  const [saving, setSaving] = useState(false);
  const savingRef = useRef(false);
  const { availability, loading: availabilityLoading, error: availabilityError, reload } = useContractorAvailability(user);
  const open = jobs.filter(item => item.status !== 'completed');
  const job = jobs.find(item => String(item.id) === jobId);
  const values = { jobId, date, startTime, endTime, durationDays };
  const warnings = job && isValidISO(date) && !validateField('durationDays', durationDays)
    ? checkSchedule(availability, jobs, job, { ...values, durationDays: Number(durationDays) }) : [];
  const handleBlur = name => setErrors(previous => ({ ...previous, [name]: validateField(name, values[name]) }));
  const clearError = name => setErrors(previous => ({ ...previous, [name]: '' }));
  const pickJob = id => {
    setJobId(id); setErrors({}); setFormError('');
    const chosen = jobs.find(item => String(item.id) === id);
    setDate(chosen?.scheduledDate || '');
    setStartTime(chosen?.startTime?.slice(0, 5) || '09:00');
    setEndTime(chosen?.endTime?.slice(0, 5) || '17:00');
    setDurationDays(String(chosen?.durationDays || 1));
  };
  const handleCancelScheduledJob = async () => {
    if (savingRef.current || !job || !window.confirm('Cancel Scheduled Job? Only the schedule will be canceled. The project, accepted quote, and contract will be kept so you can schedule the job again.')) return;
    savingRef.current = true; setSaving(true); setFormError(''); setNotice('');
    try {
      const saved = await cancelScheduledJob(job);
      setJobs(previous => previous.map(item => item.id === saved.id ? saved : item));
      setDate('');
      setNotice('Schedule canceled. The project, accepted quote, and contract are unchanged. The job can be scheduled again.');
    } catch (error) { setFormError(error.message); }
    finally { savingRef.current = false; setSaving(false); }
  };
  const handleSubmit = async e => {
    e.preventDefault();
    if (savingRef.current) return;
    setFormError('');
    const found = Object.fromEntries(Object.entries(values).map(([name, value]) => [name, validateField(name, value)]).filter(([, error]) => error));
    if (endTime <= startTime) found.endTime = 'Daily end time must be later than the start time.';
    setErrors(found);
    if (Object.keys(found).length || !job) { setFormError('Fix the highlighted fields, then save again.'); return; }
    savingRef.current = true; setSaving(true);
    try {
      const saved = await saveJob(job, values);
      setJobs(previous => previous.map(item => item.id === saved.id ? saved : item));
      setDone(saved);
    } catch (error) { setFormError(error.message); }
    finally { savingRef.current = false; setSaving(false); }
  };
  if (done) return <section className="card confirm-card" role="status">
    <h2>Job scheduled</h2><p>{done.title} for {done.customerUsername}</p>
    <p>{formatDate(done.scheduledDate)} through {formatDate(done.endDate)}</p>
    <p>Daily {formatTime(done.startTime)}–{formatTime(done.endTime)} · {done.durationDays} calendar days</p>
    <p>Saved. The customer can see this schedule.</p>
    <div className="actions actions-inline"><Link className="btn btn-primary" to="/schedule" state={{ user }}>View schedule</Link>
      <button type="button" className="btn btn-secondary" onClick={() => { setDone(null); pickJob(''); }}>Schedule another</button></div>
  </section>;
  return <>
    {availabilityLoading && <p role="status">Loading availability...</p>}
    {availabilityError && <div className="notice" role="alert"><p>{availabilityError} The server will still validate all availability before saving.</p>
      <button type="button" onClick={reload}>Retry availability</button></div>}
    {open.length === 0 ? <div className="card empty"><h2>No jobs to schedule yet</h2>
      <p>Jobs appear here once a customer accepts one of your quotes.</p>
      <Link to="/schedule" state={{ user }}>Preview sample jobs on the calendar</Link></div>
      : <form className="card form" onSubmit={handleSubmit} noValidate aria-busy={saving}>
        <fieldset disabled={saving} style={{ border: 0, padding: 0, margin: 0, minWidth: 0 }}>
          <p className="muted">The same daily start and end times apply to every consecutive calendar day, including weekends.
            Every day must fit your saved working hours and days off. Times are local to the job site; overnight work is not supported.</p>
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
              <label htmlFor="startTime">Daily start time</label>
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
              <label htmlFor="endTime">Daily end time</label>
              <input id="endTime" type="time" value={endTime}
                onChange={e => { setEndTime(e.target.value); clearError('endTime'); }}
                onBlur={() => handleBlur('endTime')} aria-invalid={errors.endTime ? 'true' : undefined} />
              {errors.endTime && <p className="field-error" role="alert">{errors.endTime}</p>}
            </div>
            <div className="field">
              <label htmlFor="durationDays">Consecutive calendar days</label>
              <input
                id="durationDays"
                type="number"
                min="1"
                max="365"
                value={durationDays}
                aria-invalid={errors.durationDays ? 'true' : undefined}
                onChange={(e) => { setDurationDays(e.target.value); clearError('durationDays'); }}
                onBlur={() => handleBlur('durationDays')}
              />
              {errors.durationDays && <p className="field-error" role="alert">{errors.durationDays}</p>}
            </div>
          </div>


          {warnings.length > 0 && <div className="notice" role="alert"><strong>Resolve these conflicts before saving:</strong>
            <ul>{warnings.map(warning => <li key={warning}>{warning}</li>)}</ul>
            <Link to="/availability" state={{ user }}>Change your availability</Link></div>}
          {notice && <p role="status">{notice}</p>}
          {formError && <p className="form-error" role="alert">{formError}</p>}
          <div className="actions actions-inline">
            <button type="submit" className="btn btn-primary">{saving ? 'Saving...' : 'Save schedule'}</button>
            {job?.scheduledDate && <button type="button" className="btn btn-secondary" onClick={handleCancelScheduledJob}>Cancel Scheduled Job</button>}
            <button type="button" className="btn btn-secondary" onClick={reloadJobs}>Reload jobs</button>
          </div>
        </fieldset>
      </form>}
  </>;
}
