import { Link, useLocation } from 'react-router-dom';
import AppShell from '../components/AppShell';
import { canViewContract } from '../contracts/contractState';

function Contracts({ contracts }) {
  const { state } = useLocation();
  const user = state?.user;
  if (!user || !['customer', 'contractor'].includes(user.role)) {
    return <main className="page"><h1>Contracts</h1><p>Log in to view your contracts.</p><Link to="/">Back to start</Link></main>;
  }
  const visible = contracts.filter(contract => canViewContract(contract, user));
  return (
    <AppShell user={user} title="Contracts" lede="Review your project agreements and signing status.">
      <p className="muted">V2 demonstration: contracts stay available in this tab until the page is reloaded.</p>
      {user.role === 'contractor' && (
        <Link className="btn btn-primary" to="/contracts/new" state={{ user }}>Create Contract</Link>
      )}
      {state?.created && <p className="form-success" role="status">Contract created successfully.</p>}
      {visible.length === 0 && <p className="empty">No contracts available.</p>}
      <div className="card-list">
        {visible.map(contract => (
          <article className="card" key={contract.id}>
            <div className="card-head">
              <h2>{contract.projectName}</h2>
              <span className="tag">{contract.signature ? 'Signed' : 'Unsigned'}</span>
            </div>
            <p>Customer: {contract.customerName} ({contract.customerUsername})</p>
            <p>Contractor: {contract.contractorName}</p>
            <p>Total cost (USD): {contract.cost}</p>
            {contract.signature && (
              <p>Signed by {contract.signature.name} on <time dateTime={contract.signature.date}>
                {new Date(contract.signature.date).toLocaleDateString()}
              </time>.</p>
            )}
            <Link className="btn btn-secondary" to={`/contract-review?id=${encodeURIComponent(contract.id)}`} state={{ user }}>
              {user.role === 'customer' && !contract.signature ? 'Review & Sign' : 'View Contract'}
            </Link>
          </article>
        ))}
      </div>
    </AppShell>
  );
}

export default Contracts;
