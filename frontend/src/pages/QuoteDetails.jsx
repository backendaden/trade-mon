import { useEffect, useState } from 'react';
import { useLocation, useNavigate, useParams, Link } from 'react-router-dom';

const money = (value) => `$${Number(value).toFixed(2)}`;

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
        const response = await fetch(`http://localhost:8080/api/quotes/${id}`);
        const body = await response.json();
        if (!active) return;
        if (response.ok) {
          setQuote(body);
        } else {
          setError(body.message || 'That quote could not be loaded.');
        }
      } catch {
        if (active) setError('Could not reach the server. Make sure the backend is running on port 8080.');
      } finally {
        if (active) setLoading(false);
      }
    };

    load();
    return () => { active = false; };
  }, [id]);

  if (!user) {
    return (
      <div style={{ textAlign: 'center', marginTop: '100px' }}>
        <p>Log in to see quote details.</p>
        <Link to="/">Back to Home</Link>
      </div>
    );
  }

  return (
    <div style={{ textAlign: 'center', marginTop: '60px' }}>
      <h1>Quote Details</h1>

      {loading && <p>Loading this quote...</p>}
      {error && <p style={{ color: 'red' }}>{error}</p>}

      {quote && (
        <div
          style={{
            border: '1px solid #ccc',
            borderRadius: '8px',
            padding: '15px',
            margin: '15px auto',
            maxWidth: '400px',
            textAlign: 'left',
          }}
        >
          <h2>{quote.jobTitle}</h2>
          <p>From: {quote.contractorUsername}{quote.contractorTrade ? ` (${quote.contractorTrade})` : ''}</p>
          <p>For: {quote.customerUsername}</p>
          <p>Price: <strong>{money(quote.price)}</strong></p>
          <p>Time to complete: {quote.estimatedDays} day{quote.estimatedDays === 1 ? '' : 's'}</p>
          <p>Sent: {new Date(quote.createdAt).toLocaleString()}</p>
          <h3>What the job includes</h3>
          <p style={{ whiteSpace: 'pre-wrap' }}>{quote.description}</p>
        </div>
      )}

      <div style={{ marginTop: '30px' }}>
        <button
          type="button"
          onClick={() => navigate(user.role === 'customer' ? '/quotes' : '/welcome', { state: { user } })}
        >
          {user.role === 'customer' ? 'Back to My Quotes' : 'Back to Welcome'}
        </button>
      </div>
    </div>
  );
}

export default QuoteDetails;
