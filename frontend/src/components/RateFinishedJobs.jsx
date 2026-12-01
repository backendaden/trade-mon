import { useEffect, useState } from 'react';
import { API_BASE } from '../js/api';

const HEADERS = { 'Content-Type': 'application/json', 'X-Requested-With': 'TradeMon' };

/**
 * "Rate your finished jobs": a customer can only rate a contractor after that
 * contractor has marked one of their jobs completed. The server enforces the
 * same rule; this list simply shows the jobs that qualify. A second rating of
 * the same contractor replaces the first, and a rating can be deleted.
 */
export default function RateFinishedJobs() {
  const [jobs, setJobs] = useState(null);
  const [drafts, setDrafts] = useState({});
  const [message, setMessage] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(null);
  const [reload, setReload] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    (async () => {
      try {
        const response = await fetch(`${API_BASE}/api/ratings/mine`, { credentials: 'include', signal: controller.signal });
        const body = await response.json().catch(() => null);
        if (!response.ok || !Array.isArray(body)) throw new Error(body?.message || 'Your finished jobs could not be loaded.');
        setJobs(body);
        setDrafts(Object.fromEntries(body.map((job) => [job.quoteId, {
          stars: job.rating?.stars ?? 0, comment: job.rating?.comment ?? '',
        }])));
      } catch (failure) {
        if (!controller.signal.aborted) setError(failure.message || 'Could not reach the server.');
      }
    })();
    return () => controller.abort();
  }, [reload]);

  if (error && !jobs) return <div className="card"><p role="alert">{error}</p></div>;
  if (!jobs) return null;

  const update = (quoteId, change) =>
    setDrafts((all) => ({ ...all, [quoteId]: { ...all[quoteId], ...change } }));

  const save = async (job) => {
    const draft = drafts[job.quoteId];
    setBusy(job.quoteId); setError(''); setMessage('');
    try {
      const response = await fetch(`${API_BASE}/api/ratings`, {
        method: 'POST', credentials: 'include', headers: HEADERS,
        body: JSON.stringify({ contractorId: job.contractorId, stars: draft.stars, comment: draft.comment.trim() || null }),
      });
      const body = await response.json().catch(() => ({}));
      if (!response.ok) throw new Error(body.message || 'Your rating could not be saved.');
      setMessage(`Thanks. Your rating of ${job.contractorUsername} was saved.`);
      setReload((n) => n + 1);
    } catch (failure) {
      setError(failure.message || 'Could not reach the server.');
    } finally {
      setBusy(null);
    }
  };

  const remove = async (job) => {
    setBusy(job.quoteId); setError(''); setMessage('');
    try {
      const response = await fetch(`${API_BASE}/api/ratings/${job.rating.id}`, {
        method: 'DELETE', credentials: 'include', headers: HEADERS,
      });
      const body = await response.json().catch(() => ({}));
      if (!response.ok) throw new Error(body.message || 'Your rating could not be deleted.');
      setMessage(`Your rating of ${job.contractorUsername} was deleted.`);
      setReload((n) => n + 1);
    } catch (failure) {
      setError(failure.message || 'Could not reach the server.');
    } finally {
      setBusy(null);
    }
  };

  return (
    <section className="card" aria-labelledby="rate-heading">
      <h2 id="rate-heading">Rate your finished jobs</h2>
      <p className="muted">
        You can rate a contractor once they mark a job for you completed. Ratings feed the Reviews part of matching.
      </p>
      {message && <p className="status-good" role="status">{message}</p>}
      {error && <p className="form-error" role="alert">{error}</p>}
      {jobs.length === 0 ? (
        <p className="empty">No finished jobs yet. Jobs appear here once the contractor marks them completed.</p>
      ) : (
        <ul className="card-list" style={{ listStyle: 'none', padding: 0 }}>
          {jobs.map((job) => {
            const draft = drafts[job.quoteId] || { stars: 0, comment: '' };
            return (
              <li key={job.quoteId} className="band">
                <p className="section-label" id={`rate-${job.quoteId}`}>
                  {job.jobTitle} with {job.contractorUsername}{job.trade ? ` (${job.trade})` : ''}
                </p>
                {job.rating && <p className="muted">You rated this contractor {job.rating.stars} out of 5.</p>}
                <div className="rating-row" role="group" aria-labelledby={`rate-${job.quoteId}`}>
                  {[1, 2, 3, 4, 5].map((star) => (
                    <button
                      key={star}
                      type="button"
                      className={`btn btn-small ${draft.stars === star ? 'btn-primary' : 'btn-secondary'}`}
                      aria-pressed={draft.stars === star}
                      aria-label={`${star} star${star === 1 ? '' : 's'}`}
                      onClick={() => update(job.quoteId, { stars: star })}
                    >
                      {star}
                    </button>
                  ))}
                </div>
                <div className="field review-field">
                  <label htmlFor={`review-${job.quoteId}`}>Review (optional)</label>
                  <textarea
                    id={`review-${job.quoteId}`}
                    rows="2"
                    maxLength="1000"
                    placeholder="What was the work like?"
                    value={draft.comment}
                    onChange={(e) => update(job.quoteId, { comment: e.target.value })}
                  />
                </div>
                <div className="actions actions-inline">
                  <button type="button" className="btn btn-primary btn-small"
                    disabled={!draft.stars || busy === job.quoteId} onClick={() => save(job)}>
                    {job.rating ? 'Update rating' : 'Submit rating'}
                  </button>
                  {job.rating && (
                    <button type="button" className="btn btn-secondary btn-small"
                      disabled={busy === job.quoteId} onClick={() => remove(job)}>
                      Delete rating
                    </button>
                  )}
                </div>
              </li>
            );
          })}
        </ul>
      )}
    </section>
  );
}
