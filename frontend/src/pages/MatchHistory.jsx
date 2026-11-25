import { API_BASE } from '../js/api';
import { useEffect, useState } from 'react';
import { Link, useLocation } from 'react-router-dom';
import AppShell from '../components/AppShell';
import './FindMatches.css';

const API = `${API_BASE}/api/match`;
const HEADERS = { 'X-Requested-With': 'TradeMon' };

function formatWhen(iso) {
  const date = new Date(iso);
  return Number.isNaN(date.getTime())
    ? iso
    : date.toLocaleString([], { dateStyle: 'medium', timeStyle: 'short' });
}

/**
 * Every matching run the logged-in user has made, newest first. Each can be
 * opened as a printable report or downloaded as a CSV file. The files are
 * written by the backend (MatchReportService); nothing here is kept in the browser.
 */
function MatchHistory() {
  const { state } = useLocation();
  const user = state?.user;

  const [runs, setRuns] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [report, setReport] = useState(null);
  const [busyId, setBusyId] = useState(null);

  useEffect(() => {
    if (!user) return undefined;
    let active = true;

    const load = async () => {
      try {
        const response = await fetch(`${API}/history`, { credentials: 'include', headers: HEADERS });
        const body = await response.json().catch(() => ({}));
        if (!active) return;
        if (response.ok && Array.isArray(body)) setRuns(body);
        else setError(body?.message || 'Your match history could not be loaded.');
      } catch {
        if (active) setError('Could not reach the server. Check the backend connection and try again.');
      } finally {
        if (active) setLoading(false);
      }
    };

    load();
    return () => { active = false; };
  }, [user]);

  if (!user) {
    return (
      <main className="page">
        <div className="card">
          <h1>You are signed out</h1>
          <p className="lede">Log in to see your match history.</p>
          <Link to="/login/customer">Customer login</Link>
        </div>
      </main>
    );
  }

  const openReport = async (runId) => {
    setBusyId(runId);
    setError('');
    try {
      const response = await fetch(`${API}/history/${runId}/report`, { credentials: 'include', headers: HEADERS });
      if (!response.ok) {
        const body = await response.json().catch(() => ({}));
        throw new Error(body.message || 'That report could not be opened.');
      }
      setReport({ runId, text: await response.text() });
    } catch (err) {
      setError(err.message === 'Failed to fetch' ? 'Could not reach the server.' : err.message);
    } finally {
      setBusyId(null);
    }
  };

  // The export needs the login cookie, so it is fetched and saved as a file rather than opened as a plain link.
  const downloadCsv = async (runId) => {
    setBusyId(runId);
    setError('');
    try {
      const response = await fetch(`${API}/history/${runId}/export`, { credentials: 'include', headers: HEADERS });
      if (!response.ok) {
        const body = await response.json().catch(() => ({}));
        throw new Error(body.message || 'That export could not be made.');
      }
      const url = URL.createObjectURL(await response.blob());
      const link = document.createElement('a');
      link.href = url;
      link.download = `match-run-${runId}.csv`;
      document.body.appendChild(link);
      link.click();
      link.remove();
      URL.revokeObjectURL(url);
    } catch (err) {
      setError(err.message === 'Failed to fetch' ? 'Could not reach the server.' : err.message);
    } finally {
      setBusyId(null);
    }
  };

  return (
    <AppShell
      user={user}
      title="Match history"
      lede="Every time you run matching while logged in, the backend saves the run so you can review or export it."
      tabs={user.role === 'customer' ? [
        { to: '/find-matches', label: 'Matches' },
        { to: '/match-history', label: 'Match history' },
        { to: '/favorites', label: 'Saved', count: 'favorites' },
        { to: '/quotes', label: 'Quotes', count: 'quotes' },
      ] : null}
    >
      {error && <p className="form-error" role="alert">{error}</p>}

      {loading && <p className="empty" role="status">Loading your match history...</p>}

      {!loading && !error && runs.length === 0 && (
        <div className="card">
          <p className="empty">No saved matches yet. Run a search on the Matches page while logged in and it will appear here.</p>
          <Link className="btn btn-primary" to="/find-matches" state={{ user }}>Find matches</Link>
        </div>
      )}

      {runs.length > 0 && (
        <div className="card">
          <div className="table-scroll" tabIndex={0} role="region" aria-label="Your saved match runs">
            <table className="history-table">
              <caption className="field-hint">{runs.length} saved run{runs.length === 1 ? '' : 's'}, newest first</caption>
              <thead>
                <tr>
                  <th scope="col">When</th>
                  <th scope="col">Trade</th>
                  <th scope="col">ZIP</th>
                  <th scope="col">Ranked</th>
                  <th scope="col">Top match</th>
                  <th scope="col">Actions</th>
                </tr>
              </thead>
              <tbody>
                {runs.map((run) => (
                  <tr key={run.runId}>
                    <td>{formatWhen(run.createdAt)}</td>
                    <td>{run.trade}</td>
                    <td>{run.zip}</td>
                    <td>{run.contractors}</td>
                    <td>{run.topContractor} ({run.topScore.toFixed(1)})</td>
                    <td>
                      <div className="actions actions-inline">
                        <button type="button" className="btn btn-small btn-secondary" disabled={busyId === run.runId}
                          onClick={() => openReport(run.runId)}>View report</button>
                        <button type="button" className="btn btn-small btn-secondary" disabled={busyId === run.runId}
                          onClick={() => downloadCsv(run.runId)}>Download CSV</button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {report && (
        <section className="card" aria-labelledby="report-heading">
          <div className="actions actions-inline">
            <h2 id="report-heading">Report for run {report.runId}</h2>
            <button type="button" className="btn btn-secondary" onClick={() => window.print()}>Print</button>
            <button type="button" className="btn btn-secondary" onClick={() => setReport(null)}>Close</button>
          </div>
          <pre className="history-report" tabIndex={0}>{report.text}</pre>
        </section>
      )}
    </AppShell>
  );
}

export default MatchHistory;
