import { useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import './ContractReview.css';

function ContractReview({ contract: providedContract = null }) {
  const { state } = useLocation();
  const navigate = useNavigate();
  const user = state?.user;
  const contract = providedContract ?? state?.contract;
  const [fullName, setFullName] = useState('');
  const [agreed, setAgreed] = useState(false);
  const [signature, setSignature] = useState(null);
  const canSign = Boolean(contract && fullName.trim() && agreed && !signature);

  function handleSign(event) {
    event.preventDefault();
    if (!canSign) return;

    // V2 demonstration only: signing is kept in memory for this page session.
    setSignature({ name: fullName.trim(), date: new Date() });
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
              {signature ? 'Contract signed' : 'Sign contract'}
            </h2>
            <p className="contract-review-note" id="contract-signing-note">
              V2 demonstration only. This signature is not legally binding and resets when you leave or reload this page.
            </p>
            {signature ? (
              <p className="contract-review-confirmation" role="status">
                Contract signed by <strong>{signature.name}</strong> on{' '}
                <time dateTime={signature.date.toISOString()}>
                  {signature.date.toLocaleDateString()}
                </time>.
              </p>
            ) : (
              <form className="contract-review-signing" onSubmit={handleSign} aria-describedby="contract-signing-note">
                <label htmlFor="contract-signature">Full name (electronic signature)</label>
                <input
                  id="contract-signature"
                  name="fullName"
                  type="text"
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
            )}
          </section>
        </>
      ) : (
        <p className="contract-review-note" role="status">No contract available.</p>
      )}

      <div className="contract-review-navigation">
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
