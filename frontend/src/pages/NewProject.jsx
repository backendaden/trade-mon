import { useState } from 'react';
import { useLocation, useNavigate, Link } from 'react-router-dom';
import AppShell from '../components/AppShell';

const TRADES = ['General Carpentry', 'Electrical', 'Plumbing', 'HVAC', 'Tiling/Flooring'];

function NewProject() {
  const { state } = useLocation();
  const navigate = useNavigate();
  const user = state?.user;

  const [trade, setTrade] = useState(TRADES[0]);
  const [description, setDescription] = useState('');
  const [location, setLocation] = useState(user?.serviceArea || '');
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);

  if (!user || user.role !== 'customer') {
    return (
      <main className="page">
        <div className="card">
          <h1>Customers only</h1>
          <p className="lede">Log in as a customer to start a project request.</p>
          <Link to="/login/customer">Customer login</Link>
        </div>
      </main>
    );
  }

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');

    if (!description.trim()) {
      setError('Describe the work you want done so contractors know what they are quoting.');
      return;
    }
    if (!/^\d{5}$/.test(location.trim())) {
      setError('Enter a 5 digit ZIP code for where the work will happen, for example 16057.');
      return;
    }

    setSaving(true);
    try {
      const response = await fetch('http://localhost:8080/api/project-requests', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          customerId: user.id,
          trade,
          description: description.trim(),
          location: location.trim(),
        }),
      });
      const body = await response.json();

      if (response.ok) {
        // Matching runs against the saved request, so go straight to its matches.
        navigate(`/projects/${body.id}/matches`, { state: { user } });
      } else {
        setError(body.message || 'The project request could not be saved. Check the fields and try again.');
      }
    } catch {
      setError('Could not reach the server. Make sure the backend is running on port 8080.');
    } finally {
      setSaving(false);
    }
  };

  return (
    <AppShell
      user={user}
      title="New project request"
      lede="Tell us what you need done. Matching runs as soon as you save it."
    >
      <div className="card">
        <form className="form" onSubmit={handleSubmit}>
          <div className="field">
            <label htmlFor="trade">Trade category</label>
            <select id="trade" value={trade} onChange={(e) => setTrade(e.target.value)}>
              {TRADES.map((t) => (
                <option key={t} value={t}>{t}</option>
              ))}
            </select>
          </div>

          <div className="field">
            <label htmlFor="description">What work do you want done?</label>
            <textarea
              id="description"
              rows="5"
              value={description}
              onChange={(e) => setDescription(e.target.value)}
            />
          </div>

          <div className="field">
            <label htmlFor="location">Project ZIP code</label>
            <input
              id="location"
              inputMode="numeric"
              autoComplete="postal-code"
              value={location}
              onChange={(e) => setLocation(e.target.value)}
            />
          </div>

          {error && <p className="form-error" role="alert">{error}</p>}

          <button type="submit" className="btn btn-primary btn-full" disabled={saving}>
            {saving ? 'Saving...' : 'Save and find matches'}
          </button>
        </form>
      </div>
    </AppShell>
  );
}

export default NewProject;
