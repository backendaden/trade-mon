import { useState } from 'react';
import { useParams, useNavigate, Link } from 'react-router-dom';

const TRADES = ['General Carpentry', 'Electrical', 'Plumbing', 'HVAC', 'Tiling/Flooring'];

function Signup() {
  const { role } = useParams();
  const navigate = useNavigate();

  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [trade, setTrade] = useState(TRADES[0]);
  const [serviceArea, setServiceArea] = useState('');
  const [experienceYears, setExperienceYears] = useState('');
  const [error, setError] = useState('');

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');

    const payload = {
      username,
      password,
      role,
      serviceArea,
    };

    if (role === 'contractor') {
      payload.trade = trade;
      payload.experienceYears = experienceYears ? parseInt(experienceYears, 10) : 0;
    }

    try {
      const response = await fetch('http://localhost:8080/api/users/signup', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload),
      });

      if (response.ok) {
        const user = await response.json();
        navigate('/welcome', { state: { user } });
      } else {
        setError('Signup failed. Try a different username.');
      }
    } catch (err) {
      setError('Could not reach the server.');
    }
  };

  return (
    <div style={{ textAlign: 'center', marginTop: '60px' }}>
      <h1>{role === 'contractor' ? 'Contractor' : 'Customer'} Sign Up</h1>

      <form onSubmit={handleSubmit} style={{ display: 'inline-block', textAlign: 'left' }}>
        <div style={{ marginBottom: '10px' }}>
          <label>Username:</label><br />
          <input value={username} onChange={(e) => setUsername(e.target.value)} />
        </div>

        <div style={{ marginBottom: '10px' }}>
          <label>Password:</label><br />
          <input
            type="password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
          />
        </div>

        <div style={{ marginBottom: '10px' }}>
          <label>Zip Code:</label><br />
          <input value={serviceArea} onChange={(e) => setServiceArea(e.target.value)} />
        </div>

        {role === 'contractor' && (
          <>
            <div style={{ marginBottom: '10px' }}>
              <label>Trade:</label><br />
              <select value={trade} onChange={(e) => setTrade(e.target.value)}>
                {TRADES.map((t) => (
                  <option key={t} value={t}>{t}</option>
                ))}
              </select>
            </div>

            <div style={{ marginBottom: '10px' }}>
              <label>Years of Experience:</label><br />
              <input
                type="number"
                min="0"
                value={experienceYears}
                onChange={(e) => setExperienceYears(e.target.value)}
              />
            </div>
          </>
        )}

        {error && <p style={{ color: 'red' }}>{error}</p>}

        <button type="submit" style={{ marginTop: '10px' }}>Sign Up</button>
      </form>

      <p style={{ marginTop: '20px' }}>
        Already have an account? <Link to={`/login/${role}`}>Log in</Link>
      </p>
    </div>
  );
}

export default Signup;