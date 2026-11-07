import { useEffect, useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { contractRequest } from '../contracts/contractApi';
import AppShell from '../components/AppShell';
import { validateContract } from '../contracts/contractState';

function CreateContract() {
  const { state } = useLocation();
  const user = state?.user;
  const navigate = useNavigate();
  const [fields, setFields] = useState({
    projectName: '', customerUsername: '', customerName: '',
    contractorName: user?.username || '', description: '', cost: '',
    startDate: '', endDate: '', terms: '',
  });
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
        const response = await fetch(`http://localhost:8080/api/quotes?contractorId=${contractorId}`);
        if (!response.ok) throw new Error();
        const body = await response.json();
        if (!Array.isArray(body)) throw new Error();
        if (active) setQuotes(body);
      } catch {
        if (active) setQuoteMessage('Existing quotes could not be loaded. Enter the contract details below.');
      }
    }
    loadQuotes();
    return () => { active = false; };
  }, [contractorId]);

  if (contractorId == null) {
    return <main className="page"><h1>Contractors only</h1><p>Log in as a contractor to create a contract.</p><Link to="/login/contractor">Contractor login</Link></main>;
  }

  function selectQuote(event) {
    const quote = quotes.find(item => String(item.id) === event.target.value);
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
    if (saving) return;
    setSaving(true);
    setError('');
    try {
      await contractRequest('', fields);
      navigate('/contracts', { state: { user, created: true } });
    } catch (err) {
      setError(err.message);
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
    <AppShell user={user} title="Create Contract" lede="Enter the agreement for the intended customer.">
      <div className="card">
        {quoteMessage && <p role="status">{quoteMessage}</p>}
        {quotes.length > 0 && (
          <div className="field">
            <label htmlFor="sourceQuote">Use details from an existing quote (optional)</label>
            <select id="sourceQuote" defaultValue="" onChange={selectQuote}>
              <option value="">Select a quote</option>
              {quotes.map(quote => <option key={quote.id} value={quote.id}>{quote.jobTitle} — {quote.customerUsername}</option>)}
            </select>
            <p className="muted">Selecting a quote replaces job details. Enter the customer's name, completion date and terms.</p>
          </div>
        )}
        <form className="form" onSubmit={handleSubmit}>
          {input('projectName', 'Project name')}
          {input('customerUsername', 'Customer username', 'text', { 'aria-describedby': 'customer-help' })}
          <p id="customer-help" className="muted">Enter the exact login username, including capitalization. Choose the customer who will review and sign this agreement.</p>
          {input('customerName', 'Customer name')}
          {input('contractorName', 'Contractor name')}
          <div className="field">
            <label htmlFor="description">Work description</label>
            <textarea id="description" required rows="4" value={fields.description}
              onChange={event => setFields({ ...fields, description: event.target.value })} />
          </div>
          {input('cost', 'Total cost (USD)', 'number', { min: '0.01', step: '0.01' })}
          {input('startDate', 'Start date', 'date')}
          {input('endDate', 'Estimated completion date', 'date', { min: fields.startDate || undefined })}
          <div className="field">
            <label htmlFor="terms">Contract terms (one term per line)</label>
            <textarea id="terms" required rows="5" value={fields.terms}
              onChange={event => setFields({ ...fields, terms: event.target.value })} />
          </div>
          {error && <p className="form-error" role="alert">{error}</p>}
          <button type="submit" className="btn btn-primary" disabled={saving || Boolean(validateContract(fields))}>Create Contract</button>
        </form>
        <Link to="/contracts" state={{ user }}>Back to Contracts</Link>
      </div>
    </AppShell>
  );
}

export default CreateContract;
