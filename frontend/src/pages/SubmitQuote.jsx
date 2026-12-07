import { API_BASE } from '../js/api';
import { useEffect, useState } from 'react';
import { useLocation, useNavigate, useSearchParams, Link } from 'react-router-dom';
import AppShell from '../components/AppShell';

const today = () => new Date().toISOString().slice(0, 10);

/**
 * One form, three jobs:
 *   /submit-quote                 quote a customer by username
 *   /submit-quote?project=<id>    quote an open project request
 *   /submit-quote?edit=<id>       change a quote already sent
 */
function SubmitQuote() {
  const { state } = useLocation();
  const navigate = useNavigate();
  const [params] = useSearchParams();
  const user = state?.user;

  const projectId = params.get('project');
  const editId = params.get('edit');

  const [project, setProject] = useState(null);
  const [customerUsername, setCustomerUsername] = useState('');
  const [jobTitle, setJobTitle] = useState('');
  const [description, setDescription] = useState('');
  const [price, setPrice] = useState('');
  const [estimatedDays, setEstimatedDays] = useState('');
  const [hours, setHours] = useState('');
  const [startDate, setStartDate] = useState('');
  const [terms, setTerms] = useState('');
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');
  const [sending, setSending] = useState(false);
  const [loading, setLoading] = useState(Boolean(projectId || editId));

  useEffect(() => {
    if (!projectId && !editId) return undefined;

    let active = true;

    const load = async () => {
      try {
        if (projectId) {
          const response = await fetch(`${API_BASE}/api/project-requests/${projectId}`);
          const body = await response.json();
          if (!active) return;
          if (response.ok) {
            setProject(body);
            setJobTitle(`${body.trade} work in ${body.location}`);
          } else {
            setError(body.message || 'That project could not be loaded.');
          }
        } else {
          const response = await fetch(`${API_BASE}/api/quotes/${editId}`, { credentials: 'include' });
          const body = await response.json();
          if (!active) return;
          if (response.ok) {
            setJobTitle(body.jobTitle);
            setDescription(body.description);
            setPrice(Number(body.price).toFixed(2));
            setEstimatedDays(String(body.estimatedDays));
            setHours(body.hours == null ? '' : String(body.hours));
            setStartDate(body.startDate || '');
            setTerms(body.terms || '');
            setCustomerUsername(body.customerUsername);
          } else {
            setError(body.message || 'That quote could not be loaded.');
          }
        }
      } catch {
        if (active) setError('Could not reach the server. Check the backend connection and try again.');
      } finally {
        if (active) setLoading(false);
      }
    };

    load();
    return () => { active = false; };
  }, [projectId, editId]);

  if (!user || user.role !== 'contractor') {
    return (
      <main className="page">
        <div className="card">
          <h1>Contractors only</h1>
          <p className="lede">Log in as a contractor to send a quote.</p>
          <Link to="/login/contractor">Contractor login</Link>
        </div>
      </main>
    );
  }

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');
    setSuccess('');

    if (!projectId && !editId && !customerUsername.trim()) {
      setError('Enter the username of the customer this quote is for.');
      return;
    }
    if (!jobTitle.trim()) {
      setError('Enter a job title, for example "Replace kitchen faucet".');
      return;
    }
    if (!description.trim()) {
      setError('Describe what the job includes so the customer knows what they are paying for.');
      return;
    }
    if (!/^\d+(\.\d{1,2})?$/.test(price) || Number(price) <= 0) {
      setError('Enter a price greater than zero, with at most two decimal places.');
      return;
    }
    if (!/^\d+$/.test(estimatedDays) || Number(estimatedDays) < 1) {
      setError('Enter how many days the job will take, as a whole number of one or more.');
      return;
    }
    if (hours && (!/^\d+$/.test(hours) || Number(hours) < 1)) {
      setError('Enter labour hours as a whole number of one or more, or leave it blank.');
      return;
    }
    if (!startDate) {
      setError('Enter the date you can start.');
      return;
    }
    if (startDate < today()) {
      setError('Enter a start date that is today or later.');
      return;
    }
    if (!terms.trim()) {
      setError('Add the contract terms. These become the contract the customer signs if they accept.');
      return;
    }
    if (terms.split('\n').map((line) => line.trim()).filter(Boolean).length > 30) {
      setError('Keep the contract to 30 terms or fewer, one per line.');
      return;
    }

    const payload = {
      contractorId: user.id,
      jobTitle: jobTitle.trim(),
      description: description.trim(),
      price: Number(price),
      estimatedDays: Number(estimatedDays),
      hours: hours ? Number(hours) : null,
      startDate,
      terms: terms.trim(),
    };

    if (projectId) payload.projectRequestId = Number(projectId);
    if (!projectId && !editId) payload.customerUsername = customerUsername.trim();

    setSending(true);
    try {
      const response = await fetch(
        editId ? `${API_BASE}/api/quotes/${editId}` : `${API_BASE}/api/quotes`,
        {
          method: editId ? 'PUT' : 'POST',
          credentials: 'include',
          headers: { 'Content-Type': 'application/json', 'X-Requested-With': 'TradeMon' },
          body: JSON.stringify(payload),
        }
      );

      const body = await response.json();

      if (response.ok) {
        setSuccess(editId
          ? `Quote updated. ${body.customerUsername} now sees $${Number(body.price).toFixed(2)}.`
          : `Quote sent to ${body.customerUsername} for $${Number(body.price).toFixed(2)}.`);

        if (!editId) {
          setCustomerUsername('');
          setJobTitle('');
          setDescription('');
          setPrice('');
          setEstimatedDays('');
          setHours('');
          setStartDate('');
          setTerms('');
        }
      } else {
        setError(body.message || 'The quote could not be sent. Check the fields and try again.');
      }
    } catch {
      setError('Could not reach the server. Check the backend connection and try again.');
    } finally {
      setSending(false);
    }
  };

  const title = editId ? 'Edit your quote' : 'Send a quote';

  return (
    <AppShell
      user={user}
      title={title}
      lede={projectId
        ? 'Quote this project request and set the contract terms. If the customer accepts, the contract is created for you both to sign.'
        : 'Quote a customer and set the contract terms. If they accept, the contract is created for you both to sign.'}
    >
      {loading && <p className="empty">Loading...</p>}

      {project && (
        <section className="band">
          <p className="section-label">Quoting this project</p>
          <h2>{project.trade} in {project.location}</h2>
          <p>{project.description}</p>
          <p className="muted">Opened by {project.customerUsername} · {project.quoteCount} quote{project.quoteCount === 1 ? '' : 's'} so far</p>
        </section>
      )}

      <div className="card">
        <form className="form" onSubmit={handleSubmit}>
          {!projectId && !editId && (
            <div className="field">
              <label htmlFor="customerUsername">Customer username</label>
              <input
                id="customerUsername"
                autoComplete="off"
                value={customerUsername}
                onChange={(e) => setCustomerUsername(e.target.value)}
              />
            </div>
          )}

          {editId && (
            <p className="muted">This quote is for {customerUsername}.</p>
          )}

          <div className="field">
            <label htmlFor="jobTitle">Job title</label>
            <input id="jobTitle" value={jobTitle} onChange={(e) => setJobTitle(e.target.value)} />
          </div>

          <div className="field">
            <label htmlFor="description">What the job includes</label>
            <textarea
              id="description"
              rows="4"
              value={description}
              onChange={(e) => setDescription(e.target.value)}
            />
          </div>

          <div className="filter-row">
            <div className="field">
              <label htmlFor="price">Total price including labor and materials (USD)</label>
              <input id="price" inputMode="decimal" value={price} onChange={(e) => setPrice(e.target.value)} />
            </div>

            <div className="field">
              <label htmlFor="estimatedDays">Days to complete</label>
              <input
                id="estimatedDays"
                inputMode="numeric"
                value={estimatedDays}
                onChange={(e) => setEstimatedDays(e.target.value)}
              />
            </div>
          </div>

          <div className="filter-row">
            <div className="field">
              <label htmlFor="hours">Labour hours (optional)</label>
              <input id="hours" inputMode="numeric" value={hours} onChange={(e) => setHours(e.target.value)} />
            </div>

            <div className="field">
              <label htmlFor="startDate">Start date</label>
              <input
                id="startDate"
                type="date"
                min={today()}
                value={startDate}
                onChange={(e) => setStartDate(e.target.value)}
              />
            </div>
          </div>

          <div className="field">
            <label htmlFor="terms">Contract terms</label>
            <p className="field-hint">One term per line (up to 30). If the customer accepts this quote, these become the contract you both sign. The price above is the contract total, and the completion date is the start date plus the days to complete.</p>
            <textarea
              id="terms"
              rows="6"
              placeholder={'Half of the total is due before work starts.\nThe balance is due on completion.\nWork is guaranteed for one year.'}
              value={terms}
              onChange={(e) => setTerms(e.target.value)}
            />
          </div>

          {error && <p className="form-error" role="alert">{error}</p>}
          {success && <p className="form-success" role="status">{success}</p>}

          <button type="submit" className="btn btn-primary btn-full" disabled={sending}>
            {sending
              ? (editId ? 'Saving...' : 'Sending...')
              : (editId ? 'Save changes' : 'Send quote')}
          </button>
        </form>
      </div>

      <div className="actions actions-inline">
        <button
          type="button"
          className="btn btn-secondary"
          onClick={() => navigate('/quotes-sent', { state: { user } })}
        >
          See quotes you sent
        </button>
        <button
          type="button"
          className="btn btn-secondary"
          onClick={() => navigate('/open-projects', { state: { user } })}
        >
          Browse open projects
        </button>
      </div>
    </AppShell>
  );
}

export default SubmitQuote;
