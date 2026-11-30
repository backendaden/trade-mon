import { API_BASE } from '../js/api';
import { useEffect, useState } from 'react';
import { useLocation, useNavigate, Link } from 'react-router-dom';
import AppShell from '../components/AppShell';

const CUSTOMER_TABS = [
  { to: '/find-matches', label: 'Matches' },
  { to: '/favorites', label: 'Saved', count: 'favorites' },
  { to: '/quotes', label: 'Quotes', count: 'quotes' },
];

function Favorites() {
  const { state } = useLocation();
  const navigate = useNavigate();
  const user = state?.user;

  const [saved, setSaved] = useState([]);
  const [error, setError] = useState('');
  const [message, setMessage] = useState('');
  const [loading, setLoading] = useState(true);
  const [removingId, setRemovingId] = useState(null);

  const customerId = user?.role === 'customer' ? user.id : null;

  useEffect(() => {
    // Without a customer there is nothing to load, and the page renders the
    // "log in" view instead of the list, so the loading flag is never shown.
    if (!customerId) return undefined;

    let active = true;

    const load = async () => {
      try {
        const response = await fetch(`${API_BASE}/api/favorites?customerId=${customerId}`, { credentials: 'include' });
        const body = await response.json();
        if (!active) return;
        if (response.ok) {
          setSaved(body);
        } else {
          setError(body.message || 'Your saved contractors could not be loaded.');
        }
      } catch {
        if (active) setError('Could not reach the server. Check the backend connection and try again.');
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
          <p className="lede">Log in as a customer to see your saved contractors.</p>
          <Link to="/login/customer">Customer login</Link>
        </div>
      </main>
    );
  }

  const remove = async (contractorId, username) => {
    setRemovingId(contractorId);
    setError('');
    setMessage('');
    try {
      const response = await fetch(`${API_BASE}/api/favorites`, {
        method: 'DELETE',
        credentials: 'include',
        headers: { 'Content-Type': 'application/json', 'X-Requested-With': 'TradeMon' },
        body: JSON.stringify({ customerId: user.id, contractorId }),
      });
      const body = await response.json();
      if (response.ok) {
        setSaved((previous) => previous.filter((item) => item.contractorId !== contractorId));
        setMessage(`${username} removed from your saved contractors.`);
      } else {
        setError(body.message || 'That contractor could not be removed.');
      }
    } catch {
      setError('Could not reach the server. Check the backend connection and try again.');
    } finally {
      setRemovingId(null);
    }
  };

  return (
    <AppShell
      user={user}
      title="Saved contractors"
      lede={saved.length > 0
        ? `${saved.length} contractor${saved.length === 1 ? '' : 's'} saved from your searches.`
        : 'Contractors you save from a search land here.'}
      tabs={CUSTOMER_TABS}
    >
      {loading && <p className="empty">Loading your saved contractors...</p>}
      {error && <p className="form-error" role="alert">{error}</p>}
      {message && <p className="form-success" role="status">{message}</p>}

      {!loading && !error && saved.length === 0 && (
        <div className="card">
          <p className="empty">
            No saved contractors yet. Save one from the search results on Find a contractor.
          </p>
        </div>
      )}

      {saved.length > 0 && (
        <div className="card-list">
          {saved.map((contractor) => (
            <article className="card" key={contractor.contractorId}>
              <h2>{contractor.username}</h2>

              <dl className="detail-row">
                <dt>Trade</dt>
                <dd>{contractor.trade}</dd>
              </dl>
              <dl className="detail-row">
                <dt>Service area</dt>
                <dd>{contractor.serviceArea}</dd>
              </dl>
              <dl className="detail-row">
                <dt>Experience</dt>
                <dd>{contractor.experienceYears} years</dd>
              </dl>
              <dl className="detail-row">
                <dt>Average rating</dt>
                <dd>
                  {contractor.averageRating == null
                    ? 'No ratings yet'
                    : `${contractor.averageRating.toFixed(1)} out of 5`}
                </dd>
              </dl>

              <button
                type="button"
                className="btn btn-secondary"
                disabled={removingId === contractor.contractorId}
                onClick={() => remove(contractor.contractorId, contractor.username)}
              >
                {removingId === contractor.contractorId ? 'Removing...' : 'Remove'}
              </button>
            </article>
          ))}
        </div>
      )}

      <div className="actions actions-inline">
        <button
          type="button"
          className="btn btn-primary"
          onClick={() => navigate('/find-matches', { state: { user } })}
        >
          Find a contractor
        </button>
      </div>
    </AppShell>
  );
}

export default Favorites;
