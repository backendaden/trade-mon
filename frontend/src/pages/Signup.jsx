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
  const [submitting, setSubmitting] = useState(false);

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

    setSubmitting(true);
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
        const body = await response.json().catch(() => ({}));
        setError(body.message || 'That username is already taken. Try a different one.');
      }
    } catch {
      setError('Could not reach the server. Make sure the backend is running on port 8080.');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <main className="page">
      <div className="card">
        <h1>{role === 'contractor' ? 'Contractor' : 'Customer'} sign up</h1>

        <form className="form" onSubmit={handleSubmit}>
          <div className="field">
            <label htmlFor="username">Username</label>
            <input
              id="username"
              autoComplete="username"
              value={username}
              onChange={(e) => setUsername(e.target.value)}
            />
          </div>

          <div className="field">
            <label htmlFor="password">Password</label>
            <input
              id="password"
              type="password"
              autoComplete="new-password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
            />
          </div>

          <div className="field">
            <label htmlFor="serviceArea">ZIP code</label>
            <input
              id="serviceArea"
              inputMode="numeric"
              autoComplete="postal-code"
              value={serviceArea}
              onChange={(e) => setServiceArea(e.target.value)}
            />
          </div>

          {role === 'contractor' && (
            <>
              <div className="field">
                <label htmlFor="trade">Trade</label>
                <select id="trade" value={trade} onChange={(e) => setTrade(e.target.value)}>
                  {TRADES.map((t) => (
                    <option key={t} value={t}>{t}</option>
                  ))}
                </select>
              </div>

              <div className="field">
                <label htmlFor="experienceYears">Years of experience</label>
                <input
                  id="experienceYears"
                  inputMode="numeric"
                  value={experienceYears}
                  onChange={(e) => setExperienceYears(e.target.value)}
                />
              </div>
            </>
          )}

          {error && <p className="form-error" role="alert">{error}</p>}

          <button type="submit" className="btn btn-primary btn-full" disabled={submitting}>
            {submitting ? 'Creating account...' : 'Create account'}
          </button>
        </form>

        <p className="muted">
          Already have an account? <Link to={`/login/${role}`}>Log in</Link>
        </p>
      </div>
    </main>
  );
}

export default Signup;
