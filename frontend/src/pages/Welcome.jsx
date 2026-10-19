import { useLocation, useNavigate } from 'react-router-dom';

function Welcome() {
  const location = useLocation();
  const navigate = useNavigate();
  const user = location.state?.user;

  if (!user) {
    return (
      <div style={{ textAlign: 'center', marginTop: '100px' }}>
        <p>No user data found. Please log in first.</p>
        <button onClick={() => navigate('/')}>Back to Home</button>
      </div>
    );
  }

  return (
    <div style={{ textAlign: 'center', marginTop: '100px' }}>
      <h1>Welcome, {user.username}!</h1>
      <p>You are logged in as a <strong>{user.role}</strong>.</p>

      {user.role === 'customer' && (
        <button onClick={() => navigate('/find-matches', { state: { user } })} style={{ marginTop: '20px' }}>
          Find a Contractor
        </button>
      )}

      <br />

      {user.role === 'contractor' && (
        <div style={{ marginTop: '20px' }}>
          <button type="button" onClick={() => navigate('/material-estimate', { state: { user } })}>
            Submit Material Estimate
          </button>
        </div>
      )}

      {(user.role === 'customer' || user.role === 'contractor') && (
        <div style={{ marginTop: '20px' }}>
          <button type="button" onClick={() => navigate('/material-estimates', { state: { user } })}>
            View Material Estimates
          </button>
        </div>
      )}

      {user.role === 'contractor' && (
        <div style={{ marginTop: '20px' }}>
          <button type="button" onClick={() => navigate('/submit-quote', { state: { user } })}>
            Send a Quote
          </button>
        </div>
      )}

      {user.role === 'customer' && (
        <>
          <div style={{ marginTop: '20px' }}>
            <button type="button" onClick={() => navigate('/quotes', { state: { user } })}>
              My Quotes
            </button>
          </div>

          <div style={{ marginTop: '20px' }}>
            <button type="button" onClick={() => navigate('/favorites', { state: { user } })}>
              Saved Contractors
            </button>
          </div>
        </>
      )}

      <button onClick={() => navigate('/')} style={{ marginTop: '20px' }}>
        Log Out
      </button>
    </div>
  );
}

export default Welcome;
