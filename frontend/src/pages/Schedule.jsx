import { useState } from 'react';
import { Link, useLocation } from 'react-router-dom';
import useScheduledJobs from '../hooks/useScheduledJobs';
import AppShell from '../components/AppShell';
import useContractorAvailability from '../hooks/useContractorAvailability';
import {
  STATUSES,
  addDays,
  addSampleJobs,
  formatDate,
  formatTime,
  jobDates,
  monthMatrix,
  statusInfo,
  todayISO,
} from '../js/jobs';
import './Scheduling.css';

const DOW = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'];
const WEEKDAY_KEYS = ['sun', 'mon', 'tue', 'wed', 'thu', 'fri', 'sat'];

function Schedule() {
  const { state } = useLocation();
  const user = state?.user;
  const isContractor = user?.role === 'contractor';
  const { availability, loading: availabilityLoading, error: availabilityError, reload } = useContractorAvailability(user);

  const now = new Date();
  const [cursor, setCursor] = useState({ year: now.getFullYear(), month: now.getMonth() });
  const [view, setView] = useState('calendar');
  const [filter, setFilter] = useState('all');
  const { jobs: realJobs, loading, error, reload: reloadJobs } = useScheduledJobs(user);
  const [demo, setDemo] = useState(false);
  const jobs = demo ? addSampleJobs(user) : realJobs;
  const [selectedDay, setSelectedDay] = useState('');

  if (!user) {
    return (
      <main className="page">
        <div className="card">
          <h1>Log in to see your schedule</h1>
          <Link to="/">Back to start</Link>
        </div>
      </main>
    );
  }

  const today = todayISO();
  const visible = jobs.filter((job) => job.scheduledDate && (filter === 'all' || job.status === filter));
  const unscheduled = jobs.filter((job) => !job.scheduledDate && job.status !== 'completed');
  const matrix = monthMatrix(cursor.year, cursor.month);
  const monthName = new Date(cursor.year, cursor.month, 1).toLocaleDateString('en-US', { month: 'long', year: 'numeric' });

  const jobsOn = (iso) => visible.filter((job) => jobDates(job).includes(iso));

  const isOffDay = (iso) => {
    if (!availability) return false;
    if (availability.timeOff.includes(iso)) return true;
    const [year, month, day] = iso.split('-').map(Number);
    const key = WEEKDAY_KEYS[new Date(year, month - 1, day).getDay()];
    return !availability.days[key].on;
  };

  const moveMonth = (step) => {
    setCursor((previous) => {
      const next = new Date(previous.year, previous.month + step, 1);
      return { year: next.getFullYear(), month: next.getMonth() };
    });
    setSelectedDay('');
  };

  const goToday = () => {
    const current = new Date();
    setCursor({ year: current.getFullYear(), month: current.getMonth() });
    setSelectedDay(today);
  };

  const dayJobs = selectedDay ? jobsOn(selectedDay) : [];

  const renderJob = (job) => (
    <li className="job-card" key={job.id}>
      <div className="job-card-top">
        <div>
          <h2>{demo ? 'Demo: ' : ''}{job.title}</h2>
          <p className="muted">
            {isContractor ? `for ${job.customerUsername}` : `with ${job.contractorUsername}`}
            {job.trade ? ` - ${job.trade}` : ''}
          </p>
        </div>
        <span className={`status-badge is-${job.status}`}>{statusInfo(job.status).label}</span>
      </div>
      <dl className="job-facts">
        <div><dt>Starts</dt><dd>{formatDate(job.scheduledDate)}{job.startTime ? ` at ${formatTime(job.startTime)}` : ''}</dd></div>
        <div><dt>Ends</dt><dd>{formatDate(addDays(job.scheduledDate, (job.durationDays || 1) - 1))}{job.endTime ? ` at ${formatTime(job.endTime)}` : ''}</dd></div>
      </dl>
      <div className="actions actions-inline">
        {!demo && <Link className="btn btn-secondary btn-small" to="/jobs" state={{ user, jobId: job.sourceQuoteId }}>Job status</Link>}
        {isContractor && !demo && job.status !== 'completed' && (
          <Link className="btn btn-secondary btn-small" to="/schedule/new" state={{ user, jobId: job.id }}>Reschedule</Link>
        )}
      </div>
    </li>
  );

  return (
    <AppShell
      user={user}
      title="Schedule"
      lede={isContractor ? 'Your scheduled jobs and days off in one calendar.' : 'When your contractors are coming and how long they will be there.'}
    >
      <div className="actions actions-inline">
        <button type="button" className="btn btn-secondary btn-small" onClick={() => setDemo(value => !value)}>
          {demo ? 'Show my projects' : 'Preview sample jobs'}
        </button>
        {!demo && <button type="button" className="btn btn-secondary btn-small" onClick={reloadJobs}>Refresh jobs</button>}
      </div>
      {demo && <p className="notice" role="status">Demo preview only. These sample jobs are not saved or shared with customers.</p>}
      {!demo && loading && <p role="status">Loading jobs...</p>}
      {!demo && error && <div className="notice" role="alert"><p>{error}</p>
        <button type="button" onClick={reloadJobs}>Retry jobs</button></div>}
      {availabilityLoading && <p className="notice" role="status">Loading availability...</p>}
      {availabilityError && (
        <div className="notice" role="alert">
          <p>{availabilityError} Days off cannot be shown until availability loads.</p>
          <button type="button" className="btn btn-secondary btn-small" onClick={reload}>Retry availability</button>
        </div>
      )}
      {!demo && (loading || error) ? null : jobs.length === 0 ? (
        <div className="card empty">
          <h2>Nothing scheduled yet</h2>
          <p className="muted">
            {isContractor
              ? 'Jobs show up here once a customer accepts one of your quotes. To try the calendar now, add a few sample jobs.'
              : 'Jobs show up here once you accept a contractor\'s quote. To try the calendar now, add a few sample jobs.'}
          </p>
          <div className="actions actions-inline">
            <button type="button" className="btn btn-primary" onClick={() => setDemo(true)}>Add sample jobs</button>
            {isContractor && (
              <Link className="btn btn-secondary" to="/availability" state={{ user }}>Set availability</Link>
            )}
          </div>
        </div>
      ) : (
        <>
          <div className="card form">
            <div className="cal-toolbar">
              <div className="pill-row" role="group" aria-label="Filter by status">
                <button type="button" className={`pill${filter === 'all' ? ' is-active' : ''}`} onClick={() => setFilter('all')}>
                  All
                </button>
                {STATUSES.map((status) => (
                  <button
                    key={status.value}
                    type="button"
                    className={`pill${filter === status.value ? ' is-active' : ''}`}
                    onClick={() => setFilter(status.value)}
                  >
                    {status.label}
                  </button>
                ))}
              </div>
              <div className="pill-row" role="group" aria-label="View">
                <button type="button" className={`pill${view === 'calendar' ? ' is-active' : ''}`} onClick={() => setView('calendar')}>
                  Calendar
                </button>
                <button type="button" className={`pill${view === 'list' ? ' is-active' : ''}`} onClick={() => setView('list')}>
                  List
                </button>
              </div>
            </div>

            {view === 'calendar' ? (
              <>
                <div className="cal-toolbar">
                  <div className="cal-nav">
                    <button type="button" className="btn btn-secondary btn-small" onClick={() => moveMonth(-1)} aria-label="Previous month">&lsaquo;</button>
                    <h2>{monthName}</h2>
                    <button type="button" className="btn btn-secondary btn-small" onClick={() => moveMonth(1)} aria-label="Next month">&rsaquo;</button>
                  </div>
                  <button type="button" className="btn btn-secondary btn-small" onClick={goToday}>Today</button>
                </div>

                <div className="cal-grid" role="grid" aria-label={monthName}>
                  {DOW.map((name) => <div className="cal-dow" key={name}>{name}</div>)}
                  {matrix.flat().map((cell) => {
                    const items = jobsOn(cell.iso);
                    const classes = [
                      'cal-day',
                      cell.inMonth ? '' : 'is-out',
                      cell.iso === today ? 'is-today' : '',
                      cell.iso === selectedDay ? 'is-selected' : '',
                      cell.inMonth && isOffDay(cell.iso) ? 'is-off' : '',
                    ].filter(Boolean).join(' ');

                    return (
                      <div
                        className={classes}
                        key={cell.iso}
                        role="gridcell"
                        onClick={() => setSelectedDay(cell.iso)}
                      >
                        <span className="cal-num">{cell.day}</span>
                        {items.slice(0, 2).map((job) => (
                          <button
                            key={job.id}
                            type="button"
                            className={`cal-pill is-${job.status}`}
                            title={job.title}
                            onClick={(e) => { e.stopPropagation(); setSelectedDay(cell.iso); }}
                          >
                            {job.startTime ? `${formatTime(job.startTime)} ` : ''}{job.title}
                          </button>
                        ))}
                        {items.length > 2 && <span className="muted">+{items.length - 2} more</span>}
                      </div>
                    );
                  })}
                </div>

                <div className="cal-legend">
                  {STATUSES.map((status) => (
                    <span key={status.value} className={`status-badge is-${status.value}`}>{status.label}</span>
                  ))}
                  {isContractor && <span>Striped days are days off</span>}
                </div>
              </>
            ) : (
              visible.length === 0 ? (
                <p className="muted">No jobs match this filter.</p>
              ) : (
                <ul className="job-grid" style={{ listStyle: 'none', margin: 0, padding: 0 }}>
                  {visible.map(renderJob)}
                </ul>
              )
            )}
          </div>

          {view === 'calendar' && selectedDay && (
            <div className="card">
              <div className="card-head">
                <h2>{formatDate(selectedDay)}</h2>
                <button type="button" className="btn btn-secondary btn-small" onClick={() => setSelectedDay('')}>
                  Close
                </button>
              </div>
              {dayJobs.length === 0 ? (
                <p className="muted">
                  {isContractor && isOffDay(selectedDay) ? 'A day off. Nothing scheduled.' : 'Nothing scheduled on this day.'}
                </p>
              ) : (
                <ul className="job-grid" style={{ listStyle: 'none', margin: 0, padding: 0 }}>
                  {dayJobs.map(renderJob)}
                </ul>
              )}
            </div>
          )}

          {unscheduled.length > 0 && (
            <div className="card">
              <h2>Waiting for a date</h2>
              <ul className="chip-list">
                {unscheduled.map((job) => (
                  <li className="chip" key={job.id}>{job.title}</li>
                ))}
              </ul>
              {isContractor && (
                <div className="actions actions-inline">
                  <Link className="btn btn-primary btn-small" to="/schedule/new" state={{ user }}>Schedule a job</Link>
                </div>
              )}
            </div>
          )}

          {isContractor && (
            <div className="actions actions-inline">
              <Link className="btn btn-primary" to="/schedule/new" state={{ user }}>Schedule a job</Link>
              <Link className="btn btn-secondary" to="/availability" state={{ user }}>Edit availability</Link>
            </div>
          )}
        </>
      )}
    </AppShell>
  );
}

export default Schedule;
