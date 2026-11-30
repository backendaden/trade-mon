import { API_BASE } from '../js/api';
import { useEffect, useState } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import AppShell from '../components/AppShell';

const money = (value) => `$${Number(value).toFixed(2)}`;

const CUSTOMER_TABS = [
  { to: '/find-matches', label: 'Matches' },
  { to: '/favorites', label: 'Saved', count: 'favorites' },
  { to: '/quotes', label: 'Quotes', count: 'quotes' },
];

function Welcome() {
  const location = useLocation();
  const navigate = useNavigate();
  const user = location.state?.user;

  const [quotes, setQuotes] = useState([]);
  const [saved, setSaved] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const userId = user?.id;
  const role = user?.role;

  useEffect(() => {
    if (!userId) return undefined;

    let active = true;

    const load = async () => {
      setError('');
      const quoteUrl = role === 'contractor'
        ? `${API_BASE}/api/quotes?contractorId=${userId}`
        : `${API_BASE}/api/quotes?customerId=${userId}`;

      try {
        const [quoteResponse, savedResponse] = await Promise.all([
          fetch(quoteUrl, { credentials: 'include' }),
          role === 'customer'
            ? fetch(`${API_BASE}/api/favorites?customerId=${userId}`, { credentials: 'include' })
            : Promise.resolve(null),
        ]);

        if (!active) return;

        const quoteData = await quoteResponse.json();
        if (!quoteResponse.ok || !Array.isArray(quoteData)) {
          throw new Error(quoteData?.message || 'Your quotes could not be loaded.');
        }
        if (active) setQuotes(quoteData);
        if (savedResponse) {
          const savedData = await savedResponse.json();
          if (!savedResponse.ok || !Array.isArray(savedData)) {
            throw new Error(savedData?.message || 'Your saved contractors could not be loaded.');
          }
          if (active) setSaved(savedData);
        }
      } catch {
        if (active) setError('Dashboard data could not be loaded. Please try again later.');
      } finally {
        if (active) setLoading(false);
      }
    };

    load();
    return () => { active = false; };
  }, [userId, role]);

  if (!user) {
    return (
      <main className="page">
        <div className="card">
          <h1>You are signed out</h1>
          <p className="lede">Log in to see your dashboard.</p>
          <button type="button" className="btn btn-primary btn-full" onClick={() => navigate('/')}>
            Back to start
          </button>
        </div>
      </main>
    );
  }

  /* ---------------------------------------------------------------- */
  /* Contractor: a work surface. What have I sent, what should I do next. */
  /* ---------------------------------------------------------------- */
  if (role === 'contractor') {
    const totalValue = quotes.reduce((sum, q) => sum + Number(q.price), 0);
    const customers = new Set(quotes.map((q) => q.customerUsername)).size;

    return (
      <AppShell user={user} title={`Welcome, ${user.username}`} lede="Your work at a glance.">
        {error && <p role="alert">{error}</p>}
        <section className="take-action">
          <h2>Take action</h2>
          <div className="action-grid">
            <article className="card">
              <h3>Send a quote</h3>
              <p className="muted">Quote a customer by username for a job.</p>
              <button
                type="button"
                className="btn btn-primary"
                onClick={() => navigate('/submit-quote', { state: { user } })}
              >
                Send quote
              </button>
            </article>

            <article className="card">
              <h3>Quotes sent</h3>
              <p className="muted">
                {quotes.length === 0
                  ? 'You have not sent a quote yet.'
                  : `${quotes.length} sent to ${customers} customer${customers === 1 ? '' : 's'}.`}
              </p>
              <button
                type="button"
                className="btn btn-secondary"
                onClick={() => navigate('/quotes-sent', { state: { user } })}
              >
                Review quotes
              </button>
            </article>

            <article className="card">
              <h3>New material estimate</h3>
              <p className="muted">List the materials for a job and work out the total cost.</p>
              <button
                type="button"
                className="btn btn-secondary"
                onClick={() => navigate('/material-estimate', { state: { user } })}
              >
                Start an estimate
              </button>
            </article>
          </div>
        </section>

        <section className="card">
          <h2>Your numbers</h2>
          <div className="stat-row">
            <div className="stat">
              <span className="stat-value">{quotes.length}</span>
              <span className="section-label">Quotes sent</span>
            </div>
            <div className="stat">
              <span className="stat-value">{customers}</span>
              <span className="section-label">Customers quoted</span>
            </div>
            <div className="stat">
              <span className="stat-value">{money(totalValue)}</span>
              <span className="section-label">Total quoted</span>
            </div>
            <div className="stat">
              <span className="stat-value">{user.trade || 'Not set'}</span>
              <span className="section-label">Your trade</span>
            </div>
          </div>
        </section>

        <section>
          <h2>Latest quotes you sent</h2>
          {loading && <p className="empty">Loading your quotes...</p>}
          {!loading && quotes.length === 0 && (
            <div className="card">
              <p className="empty">Nothing sent yet. Send your first quote to see it here.</p>
            </div>
          )}
          {quotes.length > 0 && (
            <div className="card-list">
              {quotes.slice(0, 3).map((quote) => (
                <article className="card" key={quote.id}>
                  <h3>{quote.jobTitle}</h3>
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
                  </div>
                  <button
                    type="button"
                    className="btn btn-secondary"
                    onClick={() => navigate(`/quotes/${quote.id}`, { state: { user } })}
                  >
                    View details
                  </button>
                </article>
              ))}
            </div>
          )}
        </section>
      </AppShell>
    );
  }

  /* ---------------------------------------------------------------- */
  /* Customer: a browse surface. Who can do the work, what did they ask. */
  /* ---------------------------------------------------------------- */
  const cheapest = quotes.length
    ? quotes.reduce((low, q) => (Number(q.price) < Number(low.price) ? q : low))
    : null;

  return (
    <AppShell
      user={user}
      title={`Welcome, ${user.username}`}
      lede="Find someone for the job, then compare what they quote."
      tabs={CUSTOMER_TABS}
    >
      {error && <p role="alert">{error}</p>}
      <div className="action-grid">
        <article className="card">
          <h2>Find a contractor</h2>
          <p className="muted">Search by trade and ZIP code, ranked by match score.</p>
          <button
            type="button"
            className="btn btn-primary"
            onClick={() => navigate('/find-matches', { state: { user } })}
          >
            Start a search
          </button>
        </article>

        <article className="card">
          <h2>Your quotes</h2>
          <p className="muted">
            {quotes.length === 0
              ? 'No quotes yet.'
              : `${quotes.length} received${cheapest ? `, lowest ${money(cheapest.price)}` : ''}.`}
          </p>
          <button
            type="button"
            className="btn btn-secondary"
            onClick={() => navigate('/quotes', { state: { user } })}
          >
            Compare quotes
          </button>
        </article>

        <article className="card">
          <h2>Contracts</h2>
          <p className="muted">Read and sign contracts from your contractors.</p>
          <button
            type="button"
            className="btn btn-secondary"
            onClick={() => navigate('/contracts', { state: { user } })}
          >
            Your contracts
          </button>
        </article>
        <article className="card">
          <h2>Saved contractors</h2>
          <p className="muted">
            {saved.length === 0 ? 'Nothing saved yet.' : `${saved.length} saved from your searches.`}
          </p>
          <button
            type="button"
            className="btn btn-secondary"
            onClick={() => navigate('/favorites', { state: { user } })}
          >
            See saved
          </button>
        </article>
      </div>
    </AppShell>
  );
}

export default Welcome;
