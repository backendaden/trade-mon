import { useState } from 'react';
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router-dom';
import { canViewContract, isCustomer } from '../contracts/contractState';
import { contractRequest, useContracts } from '../contracts/contractApi';
import './ContractReview.css';

function ContractReview() {
  const { state } = useLocation();
  const navigate = useNavigate();
  const user = state?.user;
  const [params] = useSearchParams();
  const { contracts, loading, error, reload } = useContracts(user?.id);
  const selected = contracts.find(item => String(item.id) === params.get('id'));
  const contract = selected && canViewContract(selected, user) ? selected : null;
  return <ContractReviewDetails key={`${contract?.id || 'empty'}:${user?.id}`} contract={contract} user={user} reload={reload} message={error || (loading ? 'Loading contract...' : 'Contract unavailable.')} navigate={navigate} />;
}

function ContractReviewDetails({ contract, user, reload, message, navigate }) {
  const [fullName, setFullName] = useState('');
  const [agreed, setAgreed] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [saved, setSaved] = useState(null);
  const signature = saved || contract?.signature;
  const customerCanSign = Boolean(contract && isCustomer(contract, user));
  const canSign = Boolean(customerCanSign && fullName.trim() && agreed && !saving && !signature);

  async function handleSign(event) {
    event.preventDefault();
    if (!canSign) return;

    setSaving(true);
    setError('');
    try {
      const signed = await contractRequest(`/${contract.id}/sign`, { fullName, agreed });
      setSaved({ name: signed.signatureName, date: signed.signedAt });
    } catch (err) {
      if (err.status === 409) reload();
      setError(err.message);
    } finally {
      setSaving(false);
    }
  }

  return (
    <main className="contract-review">
      <h1>Contract Review</h1>
      <p>Review project contract terms</p>

      {contract ? (
        <>
          <section className="contract-review-card" aria-labelledby="contract-project-heading">
            <h2 id="contract-project-heading">Project details</h2>
            <dl>
              <div><dt>Project name</dt><dd>{contract.projectName}</dd></div>
              <div><dt>Contractor name</dt><dd>{contract.contractorName}</dd></div>
              <div><dt>Customer name</dt><dd>{contract.customerName}</dd></div>
              <div><dt>Status</dt><dd>{signature ? 'Signed' : 'Unsigned'}</dd></div>
              <div className="contract-review-description"><dt>Description of work</dt><dd>{contract.description}</dd></div>
              <div className="contract-review-description"><dt>Total cost (USD)</dt><dd>{contract.cost}</dd></div>
              <div><dt>Estimated start date</dt><dd><time dateTime={contract.startDate}>{contract.startDateLabel}</time></dd></div>
              <div><dt>Estimated end date</dt><dd><time dateTime={contract.endDate}>{contract.endDateLabel}</time></dd></div>
            </dl>
          </section>
    
          <section className="contract-review-card" aria-labelledby="contract-terms-heading">
            <h2 id="contract-terms-heading">Contract terms</h2>
            <ol>
              {contract.terms.map((term) => <li key={term}>{term}</li>)}
            </ol>
          </section>
          
          <section className="contract-review-card" aria-labelledby="contract-signing-heading">
            <h2 id="contract-signing-heading">
              {signature ? 'Contract signed' : customerCanSign ? 'Sign contract' : 'Signing status'}
            </h2>
            {error && <p role="alert">{error}</p>}
            {signature ? (
              <p className="contract-review-confirmation" role="status">
                Contract signed by <strong>{signature.name}</strong> on{' '}
                <time dateTime={signature.date}>
                  {new Date(signature.date).toLocaleDateString()}
                </time>.
              </p>
            ) : customerCanSign ? (
              <form className="contract-review-signing" onSubmit={handleSign}>
                <label htmlFor="contract-signature">Full name (electronic signature)</label>
                <input
                  id="contract-signature"
                  name="fullName"
                  type="text"
                  maxLength={100}
                  autoComplete="name"
                  value={fullName}
                  onChange={(event) => setFullName(event.target.value)}
                  required
                />
                <label className="contract-review-agreement">
                  <input
                    type="checkbox"
                    checked={agreed}
                    onChange={(event) => setAgreed(event.target.checked)}
                    required
                  />
                  <span>I have read and agree to the contract terms.</span>
                </label>
                <button type="submit" className="btn btn-primary" disabled={!canSign}>
                  Sign Contract
                </button>
              </form>
            ) : <p>Awaiting the customer's signature. Only the intended customer can sign this contract.</p>}
          </section>
        </>
      ) : (
        <p className="contract-review-note" role="status">{message}</p>
      )}

      <div className="contract-review-navigation">
        {user && <Link to="/contracts" state={{ user }}>Back to Contracts</Link>}
        <button type="button" className="btn btn-secondary" onClick={() => navigate(-1)}>
          Back to previous page
        </button>
        <Link to={user ? '/welcome' : '/'} state={user ? { user } : undefined}>
          {user ? 'Back to Welcome' : 'Back to Home'}
        </Link>
      </div>
    </main>
  );
}

export default ContractReview;
