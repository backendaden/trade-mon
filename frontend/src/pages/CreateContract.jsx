import { API_BASE } from '../js/api';
import { useEffect, useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import AppShell from '../components/AppShell';
import { contractFetch } from '../contracts/contractApi';
import { validateContract } from '../contracts/contractState';
import './Contracts.css';

function CreateContract() {
  const { state } = useLocation();
  const user = state?.user;
  const navigate = useNavigate();
  const [fields, setFields] = useState({
    projectName: '', customerUsername: '', customerName: '',
    contractorName: user?.fullName || user?.username || '', description: '', cost: '',
    startDate: '', endDate: '', terms: '',
  });
  const [quoteId, setQuoteId] = useState(null);
  const [quotes, setQuotes] = useState([]);
  const [quoteMessage, setQuoteMessage] = useState('');
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);
  const contractorId = user?.role === 'contractor' ? user.id : null;

  useEffect(() => {
    if (contractorId == null) return;
    let active = true;
    async function loadQuotes() {
      try {
        const response = await fetch(`${API_BASE}/api/quotes?contractorId=${contractorId}`, { credentials: 'include' });
        if (!response.ok) throw new Error();
        const body = await response.json();
        if (!Array.isArray(body)) throw new Error();
        if (active) setQuotes(body);
      } catch {
        if (active) setQuoteMessage('Your quotes could not be loaded. Enter the contract details below.');
      }
    }
    loadQuotes();
    return () => { active = false; };
  }, [contractorId]);

  if (contractorId == null) {
    return (
      <main className="page">
        <div className="card">
          <h1>Contractors only</h1>
          <p className="lede">Log in as a contractor to create a contract.</p>
          <Link to="/login/contractor">Contractor login</Link>
        </div>
      </main>
    );
  }

  function selectQuote(event) {
    const quote = quotes.find(item => String(item.id) === event.target.value);
    setQuoteId(quote ? quote.id : null);
    if (!quote) return;
    setFields(previous => ({
      ...previous, projectName: quote.jobTitle || '',
      customerUsername: quote.customerUsername || '', customerName: '',
      description: quote.description || '', cost: quote.price == null ? '' : String(quote.price),
      startDate: quote.startDate || '', endDate: '', terms: '',
    }));
  }

  async function handleSubmit(event) {
    event.preventDefault();
    const message = validateContract(fields);
    if (message) { setError(message); return; }

    setError('');
    setSaving(true);
    try {
      const response = await contractFetch('', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ ...fields, quoteId }),
      });
      const body = await response.json().catch(() => ({}));
      if (!response.ok) {
        setError(body.message || 'The contract could not be created. Check the details and try again.');
        return;
      }
      // The contractor signs first, so go straight to signing.
      navigate(`/contract-review?id=${body.id}`, { state: { user, created: true } });
    } catch {
      setError('Could not reach the server. Check the backend connection and try again.');
    } finally {
      setSaving(false);
    }
  }

  function input(key, label, type = 'text', extra = {}) {
    return (
      <div className="field">
        <label htmlFor={key}>{label}</label>
        <input id={key} name={key} type={type} required value={fields[key]}
          onChange={event => setFields({ ...fields, [key]: event.target.value })} {...extra} />
      </div>
    );
  }

  return (
    <AppShell
      user={user}
      title="New contract"
      lede="Write the agreement. After you create it, you sign first and then the customer signs."
    >
      <div className="card">
        {quoteMessage && <p className="muted" role="status">{quoteMessage}</p>}
        {quotes.length > 0 && (
          <div className="field">
            <label htmlFor="sourceQuote">Start from one of your quotes (optional)</label>
            <select id="sourceQuote" defaultValue="" onChange={selectQuote}>
              <option value="">Fill in the details myself</option>
              {quotes.map(quote => (
                <option key={quote.id} value={quote.id}>{quote.jobTitle}, for {quote.customerUsername}</option>
              ))}
            </select>
            <p className="field-hint">This fills in the job, customer, price and start date. Add the rest below.</p>
          </div>
        )}
        <form className="form" onSubmit={handleSubmit} noValidate>
          {input('projectName', 'Project name')}
          {input('customerUsername', 'Customer username', 'text', { 'aria-describedby': 'customer-help' })}
          <p id="customer-help" className="field-hint">The username the customer logs in with. Only that customer can open and sign the contract.</p>
          {input('customerName', "Customer's full name", 'text', { 'aria-describedby': 'customer-name-help' })}
          <p id="customer-name-help" className="field-hint">Must match the full name on the customer's account. Capital letters don't matter.</p>
          {input('contractorName', 'Your name or business name')}
          <div className="field">
            <label htmlFor="description">Work to be done</label>
            <textarea id="description" required rows="4" value={fields.description}
              onChange={event => setFields({ ...fields, description: event.target.value })} />
          </div>
          {input('cost', 'Total price (USD)', 'number', { min: '0.01', step: '0.01', inputMode: 'decimal', readOnly: quoteId != null })}
          <p className="field-hint">The total includes labor and materials. When a quote is selected, its total is used unchanged.</p>
          <div className="filter-row">
            {input('startDate', 'Start date', 'date')}
            {input('endDate', 'Estimated completion date', 'date', { min: fields.startDate || undefined })}
          </div>
          <div className="field">
            <label htmlFor="terms">Terms, one per line</label>
            <textarea id="terms" required rows="5" value={fields.terms} aria-describedby="terms-help"
              onChange={event => setFields({ ...fields, terms: event.target.value })} />
            <p id="terms-help" className="field-hint">
              For example: payment schedule, who buys materials, cleanup, and warranty on the work.
            </p>
          </div>
          {error && <p className="form-error" role="alert">{error}</p>}
          <div className="actions actions-inline">
            <button type="submit" className="btn btn-primary" disabled={saving}>
              {saving ? 'Creating contract...' : 'Create and sign'}
            </button>
            <Link className="btn btn-secondary" to="/contracts" state={{ user }}>Cancel</Link>
          </div>
        </form>
      </div>
    </AppShell>
  );
}

export default CreateContract;
