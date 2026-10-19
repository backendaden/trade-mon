import { useEffect, useState } from 'react';
import { useLocation, useNavigate, Link } from 'react-router-dom';

function Favorites() {
  const { state } = useLocation();
  const navigate = useNavigate();
  const user = state?.user;

  const [saved, setSaved] = useState([]);
  const [error, setError] = useState('');
  const [message, setMessage] = useState('');
  const [loading, setLoading] = useState(true);
  const [removingId, setRemovingId] = useState(null);

  const customerId = user?.id;

  useEffect(() => {
    // Without a customer there is nothing to load, and the page renders the
    // "log in" view instead of the list, so the loading flag is never shown.
    if (!customerId) return undefined;

    let active = true;

    const load = async () => {
      try {
        const response = await fetch(`http://localhost:8080/api/favorites?customerId=${customerId}`);
        const body = await response.json();
        if (!active) return;
        if (response.ok) {
          setSaved(body);
        } else {
          setError(body.message || 'Your saved contractors could not be loaded.');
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
        <p>Log in as a customer to see your saved contractors.</p>
        <Link to="/login/customer">Customer Login</Link>
      </div>
    );
  }

  const remove = async (contractorId, username) => {
    setRemovingId(contractorId);
    setError('');
    setMessage('');
    try {
      const response = await fetch('http://localhost:8080/api/favorites', {
        method: 'DELETE',
        headers: { 'Content-Type': 'application/json' },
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
      setError('Could not reach the server. Make sure the backend is running on port 8080.');
    } finally {
      setRemovingId(null);
    }
  };

  return (
    <div style={{ textAlign: 'center', marginTop: '60px' }}>
      <h1>Saved Contractors</h1>

      {loading && <p>Loading your saved contractors...</p>}
      {error && <p style={{ color: 'red' }}>{error}</p>}
      {message && <p style={{ color: 'green' }}>{message}</p>}

      {!loading && !error && saved.length === 0 && (
        <p>No saved contractors yet. Save one from the search results on Find a Contractor.</p>
      )}

      {saved.map((contractor) => (
        <div
          key={contractor.contractorId}
          style={{
            border: '1px solid #ccc',
            borderRadius: '8px',
            padding: '15px',
            margin: '15px auto',
            maxWidth: '400px',
            textAlign: 'left',
          }}
        >
          <h3>{contractor.username}</h3>
          <p>Trade: {contractor.trade}</p>
          <p>Service Area: {contractor.serviceArea}</p>
          <p>Experience: {contractor.experienceYears} years</p>
          <p>
            Average Rating:{' '}
            {contractor.averageRating == null ? 'No ratings yet' : `${contractor.averageRating.toFixed(1)} / 5`}
          </p>
          <button
            type="button"
            disabled={removingId === contractor.contractorId}
            onClick={() => remove(contractor.contractorId, contractor.username)}
          >
            {removingId === contractor.contractorId ? 'Removing...' : 'Remove'}
          </button>
        </div>
      ))}

      <div style={{ marginTop: '30px' }}>
        <button type="button" onClick={() => navigate('/find-matches', { state: { user } })}>
          Find a Contractor
        </button>
      </div>
      <div style={{ marginTop: '20px' }}>
        <button type="button" onClick={() => navigate('/welcome', { state: { user } })}>
          Back to Welcome
        </button>
      </div>
    </div>
  );
}

export default Favorites;
