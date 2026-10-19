import { useEffect, useState } from 'react';
import { useLocation, useNavigate, Link } from 'react-router-dom';

const SORTS = {
  price: { label: 'Lowest price', compare: (a, b) => Number(a.price) - Number(b.price) },
  days: { label: 'Fastest', compare: (a, b) => a.estimatedDays - b.estimatedDays },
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
  const [loading, setLoading] = useState(true);

  const customerId = user?.id;

  useEffect(() => {
    // Without a customer there is nothing to load, and the page renders the
    // "log in" view instead of the list, so the loading flag is never shown.
    if (!customerId) return undefined;

    let active = true;

    const load = async () => {
      try {
        const response = await fetch(`http://localhost:8080/api/quotes?customerId=${customerId}`);
        const body = await response.json();
        if (!active) return;
        if (response.ok) {
          setQuotes(body);
        } else {
          setError(body.message || 'Your quotes could not be loaded.');
        }
      } catch {
        if (active) setError('Could not reach the server. Make sure the backend is running on port 8080.');
      } finally {
        if (active) setLoading(false);
      }
    };

    load();
    return () => { active = false; };
  }, [customerId]);

  if (!user || user.role !== 'customer') {
    return (
      <div style={{ textAlign: 'center', marginTop: '100px' }}>
        <p>Log in as a customer to see quotes sent to you.</p>
        <Link to="/login/customer">Customer Login</Link>
      </div>
    );
  }

  const sorted = [...quotes].sort(SORTS[sort].compare);
  const cheapest = quotes.length ? Math.min(...quotes.map((q) => Number(q.price))) : null;
  const fastest = quotes.length ? Math.min(...quotes.map((q) => q.estimatedDays)) : null;

  return (
    <div style={{ textAlign: 'center', marginTop: '60px' }}>
      <h1>My Quotes</h1>

      {loading && <p>Loading your quotes...</p>}
      {error && <p style={{ color: 'red' }}>{error}</p>}

      {!loading && !error && quotes.length === 0 && (
        <p>No quotes yet. Contractors you contact can send you one.</p>
      )}

      {!loading && quotes.length > 0 && (
        <>
          <div style={{ marginBottom: '20px' }}>
            <label htmlFor="sort">Sort by: </label>
            <select id="sort" value={sort} onChange={(e) => setSort(e.target.value)}>
              {Object.entries(SORTS).map(([key, { label }]) => (
                <option key={key} value={key}>{label}</option>
              ))}
            </select>
          </div>

          <div style={{ overflowX: 'auto', margin: '0 16px 30px' }}>
            <table style={{ margin: '0 auto', borderCollapse: 'collapse', textAlign: 'left' }}>
              <caption style={{ captionSide: 'top', paddingBottom: '8px' }}>
                Side by side: {quotes.length} quote{quotes.length === 1 ? '' : 's'}
              </caption>
              <thead>
                <tr>
                  <th style={{ borderBottom: '1px solid #ccc', padding: '8px' }}>Contractor</th>
                  <th style={{ borderBottom: '1px solid #ccc', padding: '8px' }}>Job</th>
                  <th style={{ borderBottom: '1px solid #ccc', padding: '8px' }}>Price</th>
                  <th style={{ borderBottom: '1px solid #ccc', padding: '8px' }}>Days</th>
                </tr>
              </thead>
              <tbody>
                {sorted.map((quote) => (
                  <tr key={quote.id}>
                    <td style={{ borderBottom: '1px solid #eee', padding: '8px' }}>{quote.contractorUsername}</td>
                    <td style={{ borderBottom: '1px solid #eee', padding: '8px' }}>{quote.jobTitle}</td>
                    <td style={{ borderBottom: '1px solid #eee', padding: '8px' }}>
                      {money(quote.price)}
                      {Number(quote.price) === cheapest && <span style={{ color: 'green' }}> lowest</span>}
                    </td>
                    <td style={{ borderBottom: '1px solid #eee', padding: '8px' }}>
                      {quote.estimatedDays}
                      {quote.estimatedDays === fastest && <span style={{ color: 'green' }}> fastest</span>}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          {sorted.map((quote) => (
            <div
              key={quote.id}
              style={{
                border: '1px solid #ccc',
                borderRadius: '8px',
                padding: '15px',
                margin: '15px auto',
                maxWidth: '400px',
                textAlign: 'left',
              }}
            >
              <h3>{quote.jobTitle}</h3>
              <p>From: {quote.contractorUsername}{quote.contractorTrade ? ` (${quote.contractorTrade})` : ''}</p>
              <p>Price: <strong>{money(quote.price)}</strong></p>
              <p>Time to complete: {quote.estimatedDays} day{quote.estimatedDays === 1 ? '' : 's'}</p>
              <button type="button" onClick={() => navigate(`/quotes/${quote.id}`, { state: { user } })}>
                View details
              </button>
            </div>
          ))}
        </>
      )}

      <div style={{ marginTop: '30px' }}>
        <button type="button" onClick={() => navigate('/welcome', { state: { user } })}>
          Back to Welcome
        </button>
      </div>
    </div>
  );
}

export default Quotes;
