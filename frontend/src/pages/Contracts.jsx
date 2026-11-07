import { useEffect, useState } from 'react';
import { Link, useLocation } from 'react-router-dom';
import AppShell from '../components/AppShell';
import { contractFetch } from '../contracts/contractApi';
import { formatMoney, statusLabel } from '../contracts/contractState';
import './Contracts.css';

function Contracts() {
  const { state } = useLocation();
  const user = state?.user;
  const userId = user?.id;

  const [contracts, setContracts] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  useEffect(() => {
    if (userId == null) return undefined;
    let active = true;

    const load = async () => {
      try {
        const response = await contractFetch();
        const body = await response.json().catch(() => ({}));
        if (!active) return;
        if (response.ok && Array.isArray(body)) setContracts(body);
        else setError(body.message || 'Your contracts could not be loaded. Refresh the page to try again.');
      } catch {
        if (active) setError('Could not reach the server. Make sure the backend is running on port 8080.');
      } finally {
        if (active) setLoading(false);
      }
    };

    load();
    return () => { active = false; };
  }, [userId]);

  if (!user || !['customer', 'contractor'].includes(user.role)) {
    return (
      <main className="page">
        <div className="card">
          <h1>Contracts</h1>
          <p className="lede">Log in to see your contracts.</p>
          <Link to="/">Back to start</Link>
        </div>
      </main>
    );
  }

  const isContractor = user.role === 'contractor';
  const other = (contract) => (isContractor
    ? `${contract.customerName} (${contract.customerUsername})`
    : `${contract.contractorName} (${contract.contractorUsername})`);

  return (
    <AppShell
      user={user}
      title="Contracts"
      lede={isContractor
        ? 'Write a contract for a customer. You sign first, then the customer signs.'
        : 'Contracts from your contractors. Read each one, then sign once the contractor has.'}
    >
      {isContractor && (
        <div className="actions actions-inline">
          <Link className="btn btn-primary" to="/contracts/new" state={{ user }}>New contract</Link>
        </div>
      )}

      {loading && <p className="muted" role="status">Loading your contracts...</p>}
      {error && <p className="form-error" role="alert">{error}</p>}

      {!loading && !error && contracts.length === 0 && (
        <div className="card">
          <p className="empty">
            {isContractor
              ? 'No contracts yet. Create one when a customer accepts your quote.'
              : 'No contracts yet. When a contractor sends you one, it shows up here.'}
          </p>
        </div>
      )}

      <div className="card-list">
        {contracts.map((contract) => (
          <article className="card contract-card" key={contract.id}>
            <div className="card-head">
              <h2>{contract.projectName}</h2>
              <span className={`contract-status is-${contract.status}${contract.yourTurn ? ' is-your-turn' : ''}`}>
                {statusLabel(contract)}
              </span>
            </div>
            <dl className="contract-facts">
              <div><dt>{isContractor ? 'Customer' : 'Contractor'}</dt><dd>{other(contract)}</dd></div>
              <div><dt>Total</dt><dd>{formatMoney(contract.cost)}</dd></div>
            </dl>
            <div className="actions actions-inline">
              <Link
                className={`btn ${contract.yourTurn ? 'btn-primary' : 'btn-secondary'}`}
                to={`/contract-review?id=${contract.id}`}
                state={{ user }}
              >
                {contract.yourTurn ? 'Read and sign' : 'View contract'}
              </Link>
            </div>
          </article>
        ))}
      </div>
    </AppShell>
  );
}

export default Contracts;
