import { useEffect, useState } from 'react';
import { Link, useLocation } from 'react-router-dom';
import AppShell from '../components/AppShell';
import {
  STATUSES,
  STEPS,
  addSampleJobs,
  formatDate,
  formatStamp,
  formatTime,
  jobsForUser,
  statusInfo,
  syncAcceptedQuotes,
} from '../js/jobs';
import './Scheduling.css';

function JobStatus() {
  const { state } = useLocation();
  const user = state?.user;
  const isContractor = user?.role === 'contractor';

  const [jobs, setJobs] = useState([]);
  const [loaded, setLoaded] = useState(false);
  const [filter, setFilter] = useState('all');
  const [openId, setOpenId] = useState(state?.jobId || '');

  useEffect(() => {
    if (!user) return;
    syncAcceptedQuotes(user).then(() => {
      setJobs(jobsForUser(user));
      setLoaded(true);
    });
  }, [user]);

  if (!user) {
    return (
      <main className="page">
        <div className="card">
          <h1>Log in to see job status</h1>
          <Link to="/">Back to start</Link>
        </div>
      </main>
    );
  }

  const counts = STATUSES.reduce((all, status) => ({
    ...all,
    [status.value]: jobs.filter((job) => job.status === status.value).length,
  }), {});

  const shown = jobs.filter((job) => filter === 'all' || job.status === filter);

  const loadSamples = () => {
    addSampleJobs(user);
    setJobs(jobsForUser(user));
  };

  const toggleHistory = (id) => setOpenId((current) => (current === id ? '' : id));

  return (
    <AppShell
      user={user}
      title="Job status"
      lede={isContractor
        ? 'Where each of your jobs stands. Customers see exactly this.'
        : 'Follow each job from booking to finished work.'}
    >
      {loaded && jobs.length === 0 ? (
        <div className="card empty">
          <h2>No jobs yet</h2>
          <p className="muted">
            {isContractor
              ? 'Jobs appear here once a customer accepts one of your quotes.'
              : 'Jobs appear here once you accept a contractor\'s quote.'}
            {' '}To try the page now, add a few sample jobs.
          </p>
          <div className="actions actions-inline">
            <button type="button" className="btn btn-primary" onClick={loadSamples}>Add sample jobs</button>
          </div>
        </div>
      ) : (
        <>
          <div className="card">
            <div className="stat-row">
              <div className="stat"><span className="stat-value">{jobs.length}</span><span className="muted">Total jobs</span></div>
              {STATUSES.map((status) => (
                <div className="stat" key={status.value}>
                  <span className="stat-value">{counts[status.value]}</span>
                  <span className="muted">{status.label}</span>
                </div>
              ))}
            </div>
          </div>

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

          {shown.length === 0 ? (
            <div className="card"><p className="muted">No jobs with this status.</p></div>
          ) : (
            <ul className="job-grid" style={{ listStyle: 'none', margin: 0, padding: 0 }}>
              {shown.map((job) => {
                const info = statusInfo(job.status);
                const history = [...(job.history || [])].reverse();
                const open = openId === job.id;

                return (
                  <li className="job-card" key={job.id}>
                    <div className="job-card-top">
                      <div>
                        <h2>{job.title}</h2>
                        <p className="muted">
                          {isContractor ? `for ${job.customerUsername}` : `with ${job.contractorUsername}`}
                          {job.trade ? ` - ${job.trade}` : ''}
                        </p>
                      </div>
                      <span className={`status-badge is-${job.status}`}>{info.label}</span>
                    </div>

                    <ol className={`progress-track${job.status === 'on_hold' ? ' is-hold' : ''}`} aria-label={`Progress: ${info.label}`}>
                      {STEPS.map((label, index) => (
                        <li
                          key={label}
                          className={`progress-step${index < info.step || job.status === 'completed' ? ' is-done' : ''}${index === info.step && job.status !== 'completed' ? ' is-current' : ''}`}
                        >
                          {label}
                        </li>
                      ))}
                    </ol>

                    <dl className="job-facts">
                      <div>
                        <dt>When</dt>
                        <dd>
                          {job.scheduledDate
                            ? `${formatDate(job.scheduledDate)}${job.startTime ? ` at ${formatTime(job.startTime)}` : ''}`
                            : 'Not scheduled yet'}
                        </dd>
                      </div>
                      <div><dt>Length</dt><dd>{job.durationDays || 1} {(job.durationDays || 1) === 1 ? 'day' : 'days'}</dd></div>
                      {history.length > 0 && (
                        <div><dt>Latest</dt><dd>{history[0].note}</dd></div>
                      )}
                    </dl>

                    <div className="actions actions-inline">
                      <button type="button" className="btn btn-secondary btn-small" onClick={() => toggleHistory(job.id)} aria-expanded={open}>
                        {open ? 'Hide history' : 'Show history'}
                      </button>
                      {isContractor && job.sourceQuoteId && (
                        <Link className="btn btn-primary btn-small" to="/jobs/update" state={{ user, quoteId: job.sourceQuoteId }}>
                          Update status
                        </Link>
                      )}
                    </div>

                    {open && (
                      history.length === 0 ? (
                        <p className="muted">No updates yet.</p>
                      ) : (
                        <ol className="timeline" aria-label="Job history">
                          {history.map((entry) => (
                            <li key={entry.at + entry.note}>
                              <span>
                                <span className={`status-badge is-${entry.status}`}>{statusInfo(entry.status).label}</span>
                              </span>
                              <span className="prewrap">{entry.note}</span>
                              <time dateTime={entry.at}>{formatStamp(entry.at)}</time>
                            </li>
                          ))}
                        </ol>
                      )
                    )}
                  </li>
                );
              })}
            </ul>
          )}

          {isContractor && (
            <div className="actions actions-inline">
              <Link className="btn btn-secondary" to="/schedule" state={{ user }}>View schedule</Link>
            </div>
          )}
        </>
      )}
    </AppShell>
  );
}

export default JobStatus;
