import QuoteCosts from '../components/QuoteCosts';
import { API_BASE } from '../js/api';
import { useEffect, useState } from 'react';
import { useLocation, useNavigate, Link } from 'react-router-dom';
import AppShell from '../components/AppShell';

const CUSTOMER_TABS = [
  { to: '/find-matches', label: 'Matches' },
  { to: '/favorites', label: 'Saved', count: 'favorites' },
  { to: '/quotes', label: 'Quotes', count: 'quotes' },
];

const SORTS = {
  price: { label: 'Lowest total price', compare: (a, b) => Number(a.price) - Number(b.price) },
  days: { label: 'Fastest', compare: (a, b) => a.estimatedDays - b.estimatedDays },
  rating: {
    label: 'Best rated',
    // An unrated contractor sorts last rather than ahead of a rated one.
    compare: (a, b) => (b.contractorRating ?? -1) - (a.contractorRating ?? -1),
  },
  newest: { label: 'Newest', compare: (a, b) => b.id - a.id },
};

const money = (value) => `$${Number(value).toFixed(2)}`;

function Quotes() {
  const { state } = useLocation();
  const navigate = useNavigate();
  const user = state?.user;

  const [quotes, setQuotes] = useState([]);
  const [sort, setSort] = useState('price');
  const [error, setError] = useState('');
  const [message, setMessage] = useState('');
  const [loading, setLoading] = useState(true);
  const [acceptingId, setAcceptingId] = useState(null);

  const customerId = user?.role === 'customer' ? user.id : null;
  const visible = state?.projectId ? quotes.filter(q => q.projectRequestId === state.projectId) : quotes;

  const loadQuotes = async (id) => {
    const response = await fetch(`${API_BASE}/api/quotes?customerId=${id}`, { credentials: 'include' });
    const body = await response.json();
    if (!response.ok) throw new Error(body.message || 'Your quotes could not be loaded.');
    return body;
  };

  useEffect(() => {
    // Without a customer there is nothing to load, and the page renders the
    // "log in" view instead of the list, so the loading flag is never shown.
    if (!customerId) return undefined;

    let active = true;

    const load = async () => {
      try {
        const body = await loadQuotes(customerId);
        if (active) setQuotes(body);
      } catch (e) {
        if (active) setError(e.message === 'Failed to fetch'
          ? 'Could not reach the server. Check the backend connection and try again.'
          : e.message);
      } finally {
        if (active) setLoading(false);
      }
    };

    load();
    return () => { active = false; };
  }, [customerId]);

  if (!user || user.role !== 'customer') {
    return (
      <main className="page">
        <div className="card">
          <h1>Customers only</h1>
          <p className="lede">Log in as a customer to see quotes sent to you.</p>
          <Link to="/login/customer">Customer login</Link>
        </div>
      </main>
    );
  }

  const accept = async (quote) => {
    setAcceptingId(quote.id);
    setError('');
    setMessage('');

    try {
      const response = await fetch(`${API_BASE}/api/quotes/${quote.id}/accept`, {
        method: 'POST',
        credentials: 'include',
        headers: { 'Content-Type': 'application/json', 'X-Requested-With': 'TradeMon' },
        body: JSON.stringify({}),
      });
      const body = await response.json();

      if (response.ok) {
        // Accepting one declines the rest on that project, so reload the set
        // rather than guessing which rows changed.
        setQuotes(await loadQuotes(user.id));
        setMessage(`You accepted ${quote.contractorUsername}'s quote for ${money(quote.price)}. The contract is ready in Contracts for you both to sign.`);
      } else {
        setError(body.message || 'That quote could not be accepted.');
      }
    } catch {
      setError('Could not reach the server. Check the backend connection and try again.');
    } finally {
      setAcceptingId(null);
    }
  };

  const decline = async (quote) => {
    if (!window.confirm(`Decline ${quote.contractorUsername}'s quote? This cannot be undone.`)) return;
    setAcceptingId(quote.id);
    setError('');
    setMessage('');
    try {
      const response = await fetch(`${API_BASE}/api/quotes/${quote.id}/decline`, {
        method: 'POST',
        credentials: 'include',
        headers: { 'X-Requested-With': 'TradeMon' },
      });
      const body = await response.json().catch(() => ({}));
      if (response.ok) {
        setQuotes(await loadQuotes(user.id));
        setMessage(`You declined ${quote.contractorUsername}'s quote.`);
      } else {
        setError(body.message || 'That quote could not be declined.');
      }
    } catch {
      setError('Could not reach the server. Check the backend connection and try again.');
    } finally {
      setAcceptingId(null);
    }
  };

  const sorted = [...visible].sort(SORTS[sort].compare);
  const open = visible.filter((q) => q.status === 'sent');
  const cheapest = open.length ? Math.min(...open.map((q) => Number(q.price))) : null;
  const fastest = open.length ? Math.min(...open.map((q) => q.estimatedDays)) : null;
  const hasAccepted = visible.some((q) => q.status === 'accepted');

  return (
    <AppShell
      user={user}
      title="My quotes"
      lede={visible.length > 0
        ? `${visible.length} quote${visible.length === 1 ? '' : 's'} from contractors. Compare them, then accept one.`
        : 'Quotes contractors send you land here.'}
      tabs={CUSTOMER_TABS}
    >
      {loading && <p className="empty">Loading your quotes...</p>}
      {error && <p className="form-error" role="alert">{error}</p>}
      {message && <p className="form-success" role="status">{message}</p>}

      {!loading && !error && visible.length === 0 && (
        <div className="card">
          <p className="empty">No quotes yet. Open a project request and contractors can quote on it.</p>
          <div className="actions actions-inline">
            <button
              type="button"
              className="btn btn-primary"
              onClick={() => navigate('/new-project', { state: { user } })}
            >
              New project request
            </button>
          </div>
        </div>
      )}

      {!loading && visible.length > 0 && (
        <>
          <div className="card">
            <div className="field">
              <label htmlFor="sort">Sort by</label>
              <select id="sort" value={sort} onChange={(e) => setSort(e.target.value)}>
                {Object.entries(SORTS).map(([key, { label }]) => (
                  <option key={key} value={key}>{label}</option>
                ))}
              </select>
            </div>

            <div className="table-scroll">
              <table className="table">
                <caption>Side by side. Quote totals include labor and materials; material estimates are not added again.</caption>
                <thead>
                  <tr>
                    <th>From</th>
                    <th className="col-job">Job</th>
                    <th>Total quote</th><th>Included materials estimate</th>
                    <th>Days</th>
                    <th>Rating</th>
                  </tr>
                </thead>
                <tbody>
                  {sorted.map((quote) => (
                    <tr key={quote.id}>
                      <td>
                        {quote.contractorUsername}
                        {/* Narrow screens cannot fit every column, so the job
                            rides along here and the Job column is hidden. */}
                        <span className="table-sub">{quote.jobTitle}</span>
                      </td>
                      <td className="col-job">{quote.jobTitle}</td>
                      <td>
                        {money(quote.price)}
                        {state?.projectId && quote.status === 'sent' && Number(quote.price) === cheapest && (
                          <span className="best"> lowest</span>
                        )}
                      </td>
                      <td>{quote.materialEstimate ? money(quote.materialEstimate.totalCost) : 'Breakdown not provided'}</td>
                      <td>
                        {quote.estimatedDays}
                        {state?.projectId && quote.status === 'sent' && quote.estimatedDays === fastest && (
                          <span className="best"> fastest</span>
                        )}
                      </td>
                      <td>{quote.contractorRating == null ? 'None' : quote.contractorRating.toFixed(1)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>

          <div className="card-list">
            {sorted.map((quote) => (
              <article className="card" key={quote.id}>
                <div className="card-head">
                  <h2>{quote.jobTitle}</h2>
                  <span className={`tag tag-${quote.status}`}>{quote.status}</span>
                </div>

                <dl className="detail-row">
                  <dt>From</dt>
                  <dd>
                    {quote.contractorUsername}{quote.contractorTrade ? ` (${quote.contractorTrade})` : ''}
                    {quote.contractorRating != null && ` Â· ${quote.contractorRating.toFixed(1)} out of 5`}
                  </dd>
                </dl>
                <QuoteCosts quote={quote} />
                <dl className="detail-row">
                  <dt>Time to complete</dt>
                  <dd>
                    {quote.estimatedDays} day{quote.estimatedDays === 1 ? '' : 's'}
                    {quote.hours ? ` Â· ${quote.hours} labour hours` : ''}
                  </dd>
                </dl>
                {quote.startDate && (
                  <dl className="detail-row">
                    <dt>Can start</dt>
                    <dd>{new Date(`${quote.startDate}T00:00:00`).toLocaleDateString()}</dd>
                  </dl>
                )}
                {quote.projectTitle && (
                  <dl className="detail-row">
                    <dt>Project</dt>
                    <dd>{quote.projectTitle}</dd>
                  </dl>
                )}

                <div className="actions actions-inline">
                  <button
                    type="button"
                    className="btn btn-secondary"
                    onClick={() => navigate(`/quotes/${quote.id}`, { state: { user } })}
                  >
                    View details
                  </button>

                  {quote.status === 'sent' && (
                    <button
                      type="button"
                      className="btn btn-primary"
                      disabled={acceptingId === quote.id}
                      onClick={() => accept(quote)}
                    >
                      {acceptingId === quote.id ? 'Working...' : 'Accept quote'}
                    </button>
                  )}
                  {quote.status === 'sent' && (
                    <button
                      type="button"
                      className="btn btn-secondary"
                      disabled={acceptingId === quote.id}
                      onClick={() => decline(quote)}
                    >
                      Decline
                    </button>
                  )}
                </div>

                {quote.status === 'declined' && (
                  <p className="muted">Declined.</p>
                )}
              </article>
            ))}
          </div>

          {hasAccepted && (
            <p className="muted">
              Accepting a quote declines the others on the same project, closes it to new quotes, and creates the contract. Open{' '}
              <Link to="/contracts" state={{ user }}>Contracts</Link> to sign it.
            </p>
          )}
        </>
      )}
    </AppShell>
  );
}

export default Quotes;
