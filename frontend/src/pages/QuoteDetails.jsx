import QuoteCosts from '../components/QuoteCosts';
import { API_BASE } from '../js/api';
import { useEffect, useState } from 'react';
import { useLocation, useNavigate, useParams, Link } from 'react-router-dom';
import AppShell from '../components/AppShell';



function QuoteDetails() {
  const { id } = useParams();
  const { state } = useLocation();
  const navigate = useNavigate();
  const user = state?.user;

  const [quote, setQuote] = useState(null);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    let active = true;

    const load = async () => {
      try {
        const response = await fetch(`${API_BASE}/api/quotes/${id}`, { credentials: 'include' });
        const body = await response.json();
        if (!active) return;
        if (response.ok) {
          setQuote(body);
        } else {
          setError(body.message || 'That quote could not be loaded.');
        }
      } catch {
        if (active) setError('Could not reach the server. Check the backend connection and try again.');
      } finally {
        if (active) setLoading(false);
      }
    };

    load();
    return () => { active = false; };
  }, [id]);

  if (!user) {
    return (
      <main className="page">
        <div className="card">
          <h1>You are signed out</h1>
          <p className="lede">Log in to see quote details.</p>
          <Link to="/">Back to start</Link>
        </div>
      </main>
    );
  }

  return (
    <AppShell user={user} title="Quote details">

      {loading && <p className="empty">Loading this quote...</p>}
      {error && <p className="form-error" role="alert">{error}</p>}

      {quote && (
        <article className="card">
          <h2>{quote.jobTitle}</h2>

          <dl className="detail-row">
            <dt>From</dt>
            <dd>{quote.contractorUsername}{quote.contractorTrade ? ` (${quote.contractorTrade})` : ''}</dd>
          </dl>
          <dl className="detail-row">
            <dt>For</dt>
            <dd>{quote.customerUsername}</dd>
          </dl>
          <QuoteCosts quote={quote} />
          <dl className="detail-row">
            <dt>Time to complete</dt>
            <dd>{quote.estimatedDays} day{quote.estimatedDays === 1 ? '' : 's'}</dd>
          </dl>
          <dl className="detail-row">
            <dt>Sent</dt>
            <dd>{new Date(quote.createdAt).toLocaleString()}</dd>
          </dl>

          <div className="band">
            <h3>What the job includes</h3>
            <p className="prewrap">{quote.description}</p>
          </div>

          {quote.terms && (
            <div className="band">
              <h3>Contract terms</h3>
              <p className="prewrap">{quote.terms}</p>
              <p className="muted">
                {quote.status === 'accepted'
                  ? 'You accepted this quote, so the contract is in Contracts for you both to sign.'
                  : 'If you accept this quote, these terms become the contract you both sign.'}
              </p>
            </div>
          )}
        </article>
      )}

      <div className="actions actions-inline">
        <button
          type="button"
          className="btn btn-secondary"
          onClick={() => navigate(user.role === 'customer' ? '/quotes' : '/quotes-sent', { state: { user } })}
        >
          {user.role === 'customer' ? 'Back to my quotes' : 'Back to quotes sent'}
        </button>
      </div>
    </AppShell>
  );
}

export default QuoteDetails;
