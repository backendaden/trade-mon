import { useState } from 'react';
import { useLocation, useNavigate, Link } from 'react-router-dom';

function SubmitQuote() {
  const { state } = useLocation();
  const navigate = useNavigate();
  const user = state?.user;

  const [customerUsername, setCustomerUsername] = useState('');
  const [jobTitle, setJobTitle] = useState('');
  const [description, setDescription] = useState('');
  const [price, setPrice] = useState('');
  const [estimatedDays, setEstimatedDays] = useState('');
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');
  const [sending, setSending] = useState(false);

  if (!user || user.role !== 'contractor') {
    return (
      <div style={{ textAlign: 'center', marginTop: '100px' }}>
        <p>Log in as a contractor to send a quote.</p>
        <Link to="/login/contractor">Contractor Login</Link>
      </div>
    );
  }

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');
    setSuccess('');

    if (!customerUsername.trim()) {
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

    setSending(true);
    try {
      const response = await fetch('http://localhost:8080/api/quotes', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          contractorId: user.id,
          customerUsername: customerUsername.trim(),
          jobTitle: jobTitle.trim(),
          description: description.trim(),
          price: Number(price),
          estimatedDays: Number(estimatedDays),
        }),
      });

      const body = await response.json();

      if (response.ok) {
        setSuccess(`Quote sent to ${body.customerUsername} for $${Number(body.price).toFixed(2)}.`);
        setCustomerUsername('');
        setJobTitle('');
        setDescription('');
        setPrice('');
        setEstimatedDays('');
      } else {
        setError(body.message || 'The quote could not be sent. Check the fields and try again.');
      }
    } catch {
      setError('Could not reach the server. Make sure the backend is running on port 8080.');
    } finally {
      setSending(false);
    }
  };

  return (
    <div style={{ textAlign: 'center', marginTop: '60px' }}>
      <h1>Send a Quote</h1>
      <p>Quote a customer for a job. They see it on their quotes page.</p>

      <form onSubmit={handleSubmit} style={{ display: 'inline-block', textAlign: 'left', maxWidth: '320px' }}>
        <div style={{ marginBottom: '10px' }}>
          <label htmlFor="customerUsername">Customer username:</label><br />
          <input
            id="customerUsername"
            value={customerUsername}
            onChange={(e) => setCustomerUsername(e.target.value)}
            autoComplete="off"
          />
        </div>

        <div style={{ marginBottom: '10px' }}>
          <label htmlFor="jobTitle">Job title:</label><br />
          <input id="jobTitle" value={jobTitle} onChange={(e) => setJobTitle(e.target.value)} />
        </div>

        <div style={{ marginBottom: '10px' }}>
          <label htmlFor="description">What the job includes:</label><br />
          <textarea
            id="description"
            rows="4"
            value={description}
            onChange={(e) => setDescription(e.target.value)}
            style={{ width: '100%', boxSizing: 'border-box' }}
          />
        </div>

        <div style={{ marginBottom: '10px' }}>
          <label htmlFor="price">Price (USD):</label><br />
          <input id="price" inputMode="decimal" value={price} onChange={(e) => setPrice(e.target.value)} />
        </div>

        <div style={{ marginBottom: '10px' }}>
          <label htmlFor="estimatedDays">Days to complete:</label><br />
          <input id="estimatedDays" inputMode="numeric" value={estimatedDays} onChange={(e) => setEstimatedDays(e.target.value)} />
        </div>

        {error && <p style={{ color: 'red' }}>{error}</p>}
        {success && <p style={{ color: 'green' }}>{success}</p>}

        <button type="submit" disabled={sending} style={{ marginTop: '10px' }}>
          {sending ? 'Sending...' : 'Send Quote'}
        </button>
      </form>

      <div style={{ marginTop: '30px' }}>
        <button type="button" onClick={() => navigate('/welcome', { state: { user } })}>
          Back to Welcome
        </button>
      </div>
    </div>
  );
}

export default SubmitQuote;
