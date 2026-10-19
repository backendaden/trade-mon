import { useEffect, useState } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';

const TRADES = ['General Carpentry', 'Electrical', 'Plumbing', 'HVAC', 'Tiling/Flooring'];

function FindMatches() {
  const navigate = useNavigate();
  const { state } = useLocation();
  const user = state?.user;
  const isCustomer = user?.role === 'customer';

  const [trade, setTrade] = useState(TRADES[0]);
  const [zip, setZip] = useState('');
  const [results, setResults] = useState([]);
  const [error, setError] = useState('');
  const [searched, setSearched] = useState(false);
  const [submittedIds, setSubmittedIds] = useState([]);
  const [savedIds, setSavedIds] = useState([]);
  const [savingId, setSavingId] = useState(null);
  const [saveError, setSaveError] = useState('');

  const customerId = isCustomer ? user.id : null;

  useEffect(() => {
    if (!customerId) return undefined;

    let active = true;

    const loadSaved = async () => {
      try {
        const response = await fetch(`http://localhost:8080/api/favorites?customerId=${customerId}`);
        if (!response.ok) return;
        const data = await response.json();
        if (active) setSavedIds(data.map((item) => item.contractorId));
      } catch {
        // A failed load only leaves the save buttons unmarked; searching still works.
      }
    };

    loadSaved();
    return () => { active = false; };
  }, [customerId]);

  const toggleSave = async (contractorId, username) => {
    const alreadySaved = savedIds.includes(contractorId);
    setSavingId(contractorId);
    setSaveError('');

    try {
      const response = await fetch('http://localhost:8080/api/favorites', {
        method: alreadySaved ? 'DELETE' : 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ customerId: user.id, contractorId }),
      });
      const body = await response.json();

      if (response.ok) {
        setSavedIds((previous) =>
          alreadySaved ? previous.filter((id) => id !== contractorId) : [...previous, contractorId]);
      } else {
        setSaveError(body.message || `${username} could not be saved. Try again.`);
      }
    } catch {
      setSaveError('Could not reach the server. Make sure the backend is running on port 8080.');
    } finally {
      setSavingId(null);
    }
  };

  const handleSearch = async (e) => {
    e.preventDefault();
    setError('');

    try {
      const response = await fetch(
        `http://localhost:8080/api/match?trade=${encodeURIComponent(trade)}&zip=${encodeURIComponent(zip)}`
      );

      if (response.ok) {
        const data = await response.json();
        setResults(data);
        setSearched(true);
        setSubmittedIds([]);
      } else {
        setError('Could not fetch matches.');
      }
    } catch (err) {
      setError('Could not reach the server.');
    }
  };

  const handleRate = async (contractorId, stars) => {
    // Use the logged-in customer when the page was reached from Welcome. Opened
    // directly there is no user in router state, so this falls back to the
    // placeholder id the page shipped with. Both go away once auth exists.
    const customerId = user?.id ?? 5;

    try {
      const response = await fetch('http://localhost:8080/api/ratings', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ contractorId, customerId, stars }),
      });

      if (response.ok) {
        setSubmittedIds((prev) => [...prev, contractorId]);
      }
    } catch (err) {
      console.error('Rating failed', err);
    }
  };

  return (
    <div style={{ textAlign: 'center', marginTop: '60px' }}>
      <h1>Find a Contractor</h1>

      <form onSubmit={handleSearch} style={{ display: 'inline-block', textAlign: 'left' }}>
        <div style={{ marginBottom: '10px' }}>
          <label>Trade needed:</label><br />
          <select value={trade} onChange={(e) => setTrade(e.target.value)}>
            {TRADES.map((t) => (
              <option key={t} value={t}>{t}</option>
            ))}
          </select>
        </div>

        <div style={{ marginBottom: '10px' }}>
          <label>Your Zip Code:</label><br />
          <input value={zip} onChange={(e) => setZip(e.target.value)} />
        </div>

        {error && <p style={{ color: 'red' }}>{error}</p>}

        <button type="submit" style={{ marginTop: '10px' }}>Find Matches</button>
      </form>

      <div style={{ marginTop: '40px' }}>
        {searched && results.length === 0 && <p>No contractors found for that trade.</p>}
        {saveError && <p style={{ color: 'red' }}>{saveError}</p>}

        {results.map((r) => (
          <div
            key={r.contractorId}
            style={{
              border: '1px solid #ccc',
              borderRadius: '8px',
              padding: '15px',
              margin: '15px auto',
              maxWidth: '400px',
              textAlign: 'left',
            }}
          >
            <h3>{r.username}</h3>
            <p>Trade: {r.trade}</p>
            <p>Service Area: {r.serviceArea}</p>
            <p>Experience: {r.experienceYears} years</p>
            <p>Average Rating: {r.averageRating.toFixed(1)} / 5</p>
            <p><strong>Match Score: {r.matchScore}</strong></p>

            {isCustomer && (
              <p style={{ marginBottom: '4px' }}>
                <button
                  type="button"
                  disabled={savingId === r.contractorId}
                  onClick={() => toggleSave(r.contractorId, r.username)}
                >
                  {savingId === r.contractorId
                    ? 'Saving...'
                    : savedIds.includes(r.contractorId)
                      ? 'Saved - remove'
                      : 'Save contractor'}
                </button>
              </p>
            )}

            {submittedIds.includes(r.contractorId) ? (
              <p style={{ color: 'green' }}>Thanks for rating!</p>
            ) : (
              <div>
                <p style={{ marginBottom: '4px' }}>Rate this contractor:</p>
                {[1, 2, 3, 4, 5].map((star) => (
                  <button
                    key={star}
                    onClick={() => handleRate(r.contractorId, star)}
                    style={{ marginRight: '4px', cursor: 'pointer' }}
                  >
                    {star}★
                  </button>
                ))}
              </div>
            )}
          </div>
        ))}
      </div>

      {isCustomer && (
        <div style={{ marginTop: '30px' }}>
          <button type="button" onClick={() => navigate('/favorites', { state: { user } })}>
            Saved Contractors
          </button>
        </div>
      )}

      <button
        onClick={() => (user ? navigate('/welcome', { state: { user } }) : navigate('/'))}
        style={{ marginTop: '30px' }}
      >
        {user ? 'Back to Welcome' : 'Back to Home'}
      </button>
    </div>
  );
}

export default FindMatches;