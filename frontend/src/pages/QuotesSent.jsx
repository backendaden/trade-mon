import { API_BASE } from '../js/api';
import { useEffect, useState } from 'react';
import { useLocation, useNavigate, Link } from 'react-router-dom';
import AppShell from '../components/AppShell';

const money = (value) => `$${Number(value).toFixed(2)}`;

function QuotesSent() {
  const { state } = useLocation();
  const navigate = useNavigate();
  const user = state?.user;

  const [quotes, setQuotes] = useState([]);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);
  const [message, setMessage] = useState('');
  const [withdrawingId, setWithdrawingId] = useState(null);

  const contractorId = user?.role === 'contractor' ? user.id : null;

  useEffect(() => {
    // Without a contractor there is nothing to load, and the page renders the
    // "log in" view instead of the list, so the loading flag is never shown.
    if (!contractorId) return undefined;

    let active = true;

    const load = async () => {
      try {
        const response = await fetch(`${API_BASE}/api/quotes?contractorId=${contractorId}`, { credentials: 'include' });
        const body = await response.json();
        if (!active) return;
        if (response.ok) {
          setQuotes(body);
        } else {
          setError(body.message || 'Your sent quotes could not be loaded.');
        }
      } catch {
        if (active) setError('Could not reach the server. Check the backend connection and try again.');
      } finally {
        if (active) setLoading(false);
      }
    };

    load();
    return () => { active = false; };
  }, [contractorId]);

  if (!user || user.role !== 'contractor') {
    return (
      <main className="page">
        <div className="card">
          <h1>Contractors only</h1>
          <p className="lede">Log in as a contractor to see the quotes you have sent.</p>
          <Link to="/login/contractor">Contractor login</Link>
        </div>
      </main>
    );
  }

  const withdraw = async (quote) => {
    if (!window.confirm(`Withdraw your quote "${quote.jobTitle}"? The customer will no longer see it.`)) return;
    setWithdrawingId(quote.id);
    setError('');
    setMessage('');
    try {
      const response = await fetch(`${API_BASE}/api/quotes/${quote.id}`, {
        method: 'DELETE',
        credentials: 'include',
        headers: { 'X-Requested-With': 'TradeMon' },
      });
      const body = await response.json().catch(() => ({}));
      if (response.ok) {
        setQuotes((previous) => previous.filter((item) => item.id !== quote.id));
        setMessage('Your quote was withdrawn.');
      } else {
        setError(body.message || 'That quote could not be withdrawn.');
      }
    } catch {
      setError('Could not reach the server. Check the backend connection and try again.');
    } finally {
      setWithdrawingId(null);
    }
  };

  return (
    <AppShell
      user={user}
      title="Quotes sent"
      lede={quotes.length > 0
        ? `${quotes.length} quote${quotes.length === 1 ? '' : 's'} sent, newest first.`
        : 'Every quote you send shows up here.'}
    >
      {loading && <p className="empty">Loading your sent quotes...</p>}
      {error && <p className="form-error" role="alert">{error}</p>}
      {message && <p className="status-good" role="status">{message}</p>}

      {!loading && !error && quotes.length === 0 && (
        <div className="card">
          <p className="empty">You have not sent a quote yet.</p>
          <div className="actions actions-inline">
            <button
              type="button"
              className="btn btn-primary"
              onClick={() => navigate('/submit-quote', { state: { user } })}
            >
              Send your first quote
            </button>
          </div>
        </div>
      )}

      {quotes.length > 0 && (
        <>
          <div className="card-list">
            {quotes.map((quote) => (
              <article className="card" key={quote.id}>
                <div className="card-head">
                  <h2>{quote.jobTitle}</h2>
                  <span className={`tag tag-${quote.status}`}>{quote.status}</span>
                </div>

                <div className="stat-row">
                  <div className="stat">
                    <span className="stat-value">{money(quote.price)}</span>
                    <span className="section-label">Price</span>
                  </div>
                  <div className="stat">
                    <span className="stat-value">{quote.estimatedDays}</span>
                    <span className="section-label">Days</span>
                  </div>
                  <div className="stat">
                    <span className="stat-value">{quote.customerUsername}</span>
                    <span className="section-label">Customer</span>
                  </div>
                  <div className="stat">
                    <span className="stat-value">{new Date(quote.createdAt).toLocaleDateString()}</span>
                    <span className="section-label">Sent</span>
                  </div>
                </div>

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
                      className="btn btn-secondary"
                      onClick={() => navigate(`/submit-quote?edit=${quote.id}`, { state: { user } })}
                    >
                      Edit quote
                    </button>
                  )}
                  {quote.status === 'sent' && (
                    <button
                      type="button"
                      className="btn btn-secondary"
                      disabled={withdrawingId === quote.id}
                      onClick={() => withdraw(quote)}
                    >
                      {withdrawingId === quote.id ? 'Withdrawing...' : 'Withdraw'}
                    </button>
                  )}
                </div>
              </article>
            ))}
          </div>

          <div className="actions actions-inline">
            <button
              type="button"
              className="btn btn-primary"
              onClick={() => navigate('/submit-quote', { state: { user } })}
            >
              Send another quote
            </button>
          </div>
        </>
      )}
    </AppShell>
  );
}

export default QuotesSent;
