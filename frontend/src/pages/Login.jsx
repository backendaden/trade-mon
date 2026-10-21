import { useState } from 'react';
import { useParams, useNavigate, Link } from 'react-router-dom';

function Login() {
  const { role } = useParams();
  const navigate = useNavigate();

  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  const handleUsernameChange = (e) => {
    setUsername(e.target.value);
  };

  const handlePasswordChange = (e) => {
    setPassword(e.target.value);
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');
    setSubmitting(true);

    try {
      const response = await fetch('http://localhost:8080/api/users/login', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ username, password }),
      });

      if (response.ok) {
        const user = await response.json();
        navigate('/welcome', { state: { user } });
      } else {
        setError("That username and password don't match. Check your password and try again.");
      }
    } catch {
      setError('Could not reach the server. Make sure the backend is running on port 8080.');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <main id="login-page" className="page login-page">
      <div className="card login-card">
        <h1 className="page-title">{role === 'contractor' ? 'Contractor' : 'Customer'} login</h1>

        <form id="login-form" className="form" onSubmit={handleSubmit}>
          <div className="field">
            <label htmlFor="username" className="field-label">Username</label>
            <input
              id="username"
              className="field-input"
              autoComplete="username"
              aria-invalid={Boolean(error)}
              value={username}
              onChange={handleUsernameChange}
            />
          </div>

          <div className="field">
            <label htmlFor="password" className="field-label">Password</label>
            <input
              id="password"
              className="field-input"
              type="password"
              autoComplete="current-password"
              aria-invalid={Boolean(error)}
              value={password}
              onChange={handlePasswordChange}
            />
          </div>

          {error && <p id="login-error" className="form-error" role="alert">{error}</p>}

          <button id="login-submit" type="submit" className="btn btn-primary btn-full" disabled={submitting}>
            {submitting ? 'Logging in...' : 'Log in'}
          </button>
        </form>

        <p className="muted login-signup-prompt">
          Don't have an account? <Link to={`/signup/${role}`}>Create one</Link>
        </p>
      </div>
    </main>
  );
}

export default Login;
