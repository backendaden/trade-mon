import { API_BASE } from '../js/api';
import { useState } from 'react';
import { useParams, useNavigate, Link } from 'react-router-dom';
import AuthLayout from '../components/AuthLayout';
import PasswordField from '../components/PasswordField';

const LEDES = {
  customer: 'Log in to see your projects, quotes and contracts.',
  contractor: 'Log in to see open projects in your trade and the quotes you have sent.',
};

function Login() {
  const { role } = useParams();
  const navigate = useNavigate();

  const [login, setLogin] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  const handleLoginChange = (e) => {
    setLogin(e.target.value);
  };

  const handlePasswordChange = (e) => {
    setPassword(e.target.value);
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');

    if (!login.trim() || !password) {
      setError('Enter your username or email and your password to log in.');
      return;
    }

    setSubmitting(true);

    try {
      const response = await fetch(`${API_BASE}/api/users/login`, {
        method: 'POST',
        credentials: 'include',
        headers: { 'Content-Type': 'application/json', 'X-Requested-With': 'TradeMon' },
        body: JSON.stringify({ login: login.trim(), password }),
      });

      if (response.ok) {
        const user = await response.json();
        navigate('/welcome', { state: { user } });
      } else {
        const body = await response.json().catch(() => ({}));
        setError(body.message || "That username or email and password don't match. Check them and try again.");
      }
    } catch {
      setError('Could not reach the server. Check the backend connection and try again.');
    } finally {
      setSubmitting(false);
    }
  };

  const footer = (
    <>
      <p className="auth-divider"><span>New to <span className="wordmark">TRADE-MON</span>?</span></p>
      <Link id="login-create-account" className="btn btn-secondary btn-full" to={`/signup/${role}`}>
        Create a {role === 'contractor' ? 'contractor' : 'customer'} account
      </Link>
    </>
  );

  return (
    <AuthLayout
      role={role}
      mode="login"
      title="Welcome back"
      lede={LEDES[role] || LEDES.customer}
      footer={footer}
    >
      <form id="login-form" className="form" onSubmit={handleSubmit} noValidate>
        <div className="field">
          <label htmlFor="login" className="field-label">Username or email</label>
          <input
            id="login"
            className="field-input"
            autoComplete="username"
            aria-invalid={Boolean(error)}
            value={login}
            onChange={handleLoginChange}
          />
        </div>

        <PasswordField
          id="password"
          label="Password"
          autoComplete="current-password"
          invalid={Boolean(error)}
          value={password}
          onChange={handlePasswordChange}
        />

        {error && <p id="login-error" className="form-error" role="alert">{error}</p>}

        <button id="login-submit" type="submit" className="btn btn-primary btn-full" disabled={submitting}>
          {submitting ? 'Logging in...' : 'Log in'}
        </button>
      </form>
    </AuthLayout>
  );
}

export default Login;
