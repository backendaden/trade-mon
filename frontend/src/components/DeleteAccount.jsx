import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { API_BASE } from '../js/api';
import PasswordField from './PasswordField';

/**
 * "Delete my account" on the Profile page. The user types their password to
 * confirm. The server refuses while the account has accepted jobs, schedules
 * or contracts (those belong to the other person too) and says why; otherwise
 * the account and everything that only belongs to it is removed and the user
 * is sent back to the start page.
 */
export default function DeleteAccount({ user }) {
  const navigate = useNavigate();
  const [open, setOpen] = useState(false);
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  const submit = async (event) => {
    event.preventDefault();
    if (!password) {
      setError('Type your password to confirm.');
      return;
    }
    setBusy(true);
    setError('');
    try {
      const response = await fetch(`${API_BASE}/api/users/${user.id}`, {
        method: 'DELETE',
        credentials: 'include',
        headers: { 'Content-Type': 'application/json', 'X-Requested-With': 'TradeMon' },
        body: JSON.stringify({ password }),
      });
      const body = await response.json().catch(() => ({}));
      if (!response.ok) throw new Error(body.message || 'Your account could not be deleted.');
      navigate('/', { replace: true });
    } catch (failure) {
      setError(failure.message === 'Failed to fetch'
        ? 'Could not reach the server. Check the backend connection and try again.'
        : failure.message);
    } finally {
      setBusy(false);
      setPassword('');
    }
  };

  return (
    <section className="card" aria-labelledby="delete-account-heading">
      <h2 id="delete-account-heading">Delete my account</h2>
      <p className="muted">
        This permanently removes your account, your open projects and quotes, ratings, saved contractors,
        availability and photos. It is not possible while you have accepted jobs or contracts, because those
        records belong to the other person too.
      </p>
      {!open ? (
        <button type="button" className="btn btn-secondary" onClick={() => setOpen(true)}>
          Delete my account...
        </button>
      ) : (
        <form className="form" onSubmit={submit} aria-label="Confirm account deletion">
          <PasswordField
            id="delete-password"
            name="password"
            label="Type your password to confirm"
            autoComplete="current-password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            invalid={Boolean(error)}
          />
          {error && <p className="form-error" role="alert">{error}</p>}
          <div className="actions actions-inline">
            <button type="submit" className="btn btn-primary" disabled={busy}>
              {busy ? 'Deleting...' : 'Permanently delete account'}
            </button>
            <button type="button" className="btn btn-secondary" disabled={busy}
              onClick={() => { setOpen(false); setError(''); setPassword(''); }}>
              Cancel
            </button>
          </div>
        </form>
      )}
    </section>
  );
}
