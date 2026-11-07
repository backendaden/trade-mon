import { useCallback, useEffect, useState } from 'react';
import { Link, useLocation, useSearchParams } from 'react-router-dom';
import { DocusealForm } from '@docuseal/react';
import AppShell from '../components/AppShell';
import { formatDate, formatDateTime, formatMoney, statusLabel } from '../contracts/contractState';
import './Contracts.css';

/*
 * One contract. The signing itself happens in DocuSeal's form, shown inside
 * this page. The server hands out the signing link only to the party whose
 * turn it is, and asks DocuSeal for the latest status each time this loads.
 */
function ContractReview() {
  const { state } = useLocation();
  const user = state?.user;
  const [params] = useSearchParams();
  const contractId = params.get('id');

  const [contract, setContract] = useState(null);
  const [loadError, setLoadError] = useState('');
  const [loading, setLoading] = useState(true);
  const [signingUrl, setSigningUrl] = useState('');
  const [signingError, setSigningError] = useState('');
  const [opening, setOpening] = useState(false);
  const [files, setFiles] = useState(null);
  const [filesError, setFilesError] = useState('');
  const [fetchingFiles, setFetchingFiles] = useState(false);
  const [justSigned, setJustSigned] = useState(false);

  const userId = user?.id;
  const base = `http://localhost:8080/api/contracts/${contractId}`;

  // Fetches the contract and returns what to show; the callers apply it.
  const requestContract = useCallback(async () => {
    try {
      const response = await fetch(`${base}?userId=${userId}`);
      const body = await response.json().catch(() => ({}));
      if (response.ok) return { contract: body, error: '' };
      return { error: body.message || 'This contract could not be loaded. Go back to Contracts and open it again.' };
    } catch {
      return { error: 'Could not reach the server. Make sure the backend is running on port 8080.' };
    }
  }, [base, userId]);

  const apply = (result) => {
    if (result.contract) setContract(result.contract);
    setLoadError(result.error);
    setLoading(false);
  };

  const loadContract = () => requestContract().then(apply);

  useEffect(() => {
    if (userId == null || !contractId) return undefined;
    let active = true;
    requestContract().then((result) => { if (active) apply(result); });
    return () => { active = false; };
  }, [userId, contractId, requestContract]);

  if (!user) {
    return (
      <main className="page">
        <div className="card">
          <h1>Contracts</h1>
          <p className="lede">Log in to read and sign your contracts.</p>
          <Link to="/">Back to start</Link>
        </div>
      </main>
    );
  }

  const openSigning = async () => {
    setOpening(true);
    setSigningError('');
    try {
      const response = await fetch(`${base}/signing-link?userId=${userId}`);
      const body = await response.json().catch(() => ({}));
      if (response.ok) setSigningUrl(body.url);
      else setSigningError(body.message || 'The signing form could not be opened. Try again.');
    } catch {
      setSigningError('Could not reach the server. Make sure the backend is running on port 8080.');
    } finally {
      setOpening(false);
    }
  };

  const handleSigned = () => {
    setSigningUrl('');
    setJustSigned(true);
    loadContract();
  };

  const handleDeclined = () => {
    setSigningUrl('');
    loadContract();
  };

  const getFiles = async () => {
    setFetchingFiles(true);
    setFilesError('');
    try {
      const response = await fetch(`${base}/signed-files?userId=${userId}`);
      const body = await response.json().catch(() => ({}));
      if (response.ok) setFiles(body);
      else setFilesError(body.message || 'The signed copy could not be fetched. Try again.');
    } catch {
      setFilesError('Could not reach the server. Make sure the backend is running on port 8080.');
    } finally {
      setFetchingFiles(false);
    }
  };

  const back = <Link className="btn btn-secondary" to="/contracts" state={{ user }}>Back to contracts</Link>;

  if (!contractId || loadError || (!loading && !contract)) {
    return (
      <AppShell user={user} title="Contract">
        <div className="card">
          <p className="form-error" role="alert">
            {loadError || 'No contract was picked. Open one from your contracts list.'}
          </p>
          <div className="actions actions-inline">{back}</div>
        </div>
      </AppShell>
    );
  }

  if (loading) {
    return (
      <AppShell user={user} title="Contract">
        <p className="muted" role="status">Loading the contract...</p>
      </AppShell>
    );
  }

  const isContractor = user.role === 'contractor';
  const steps = [
    { who: `${contract.contractorName} (contractor)`, signedAt: contract.contractorSignedAt, order: 1 },
    { who: `${contract.customerName} (customer)`, signedAt: contract.customerSignedAt, order: 2 },
  ];

  let waitingText = '';
  if (contract.status === 'awaiting_contractor' && !contract.yourTurn) {
    waitingText = 'The contractor signs first. This page will let you sign once they have.';
  } else if (contract.status === 'awaiting_customer' && !contract.yourTurn) {
    waitingText = 'You have signed. The customer can now open this contract from their account and sign.';
  }

  return (
    <AppShell user={user} title={contract.projectName} lede={statusLabel(contract)}>
      {state?.created && !justSigned && contract.status === 'awaiting_contractor' && (
        <p className="form-success" role="status">Contract created. Read it over, then sign below.</p>
      )}
      {justSigned && (
        <p className="form-success" role="status">
          {contract.status === 'signed'
            ? 'Signed. Both of you have now signed this contract.'
            : 'Signed. The customer can now sign from their account.'}
        </p>
      )}

      <div className="card-list">
        <section className="card" aria-labelledby="contract-details-heading">
          <h2 id="contract-details-heading">The agreement</h2>
          <dl className="contract-facts">
            <div><dt>Contractor</dt><dd>{contract.contractorName} ({contract.contractorUsername})</dd></div>
            <div><dt>Customer</dt><dd>{contract.customerName} ({contract.customerUsername})</dd></div>
            <div><dt>Total price</dt><dd>{formatMoney(contract.cost)}</dd></div>
            <div><dt>Start date</dt><dd>{formatDate(contract.startDate)}</dd></div>
            <div><dt>Estimated completion</dt><dd>{formatDate(contract.endDate)}</dd></div>
            <div className="is-wide"><dt>Work to be done</dt><dd className="prewrap">{contract.description}</dd></div>
          </dl>
        </section>

        <section className="card" aria-labelledby="contract-terms-heading">
          <h2 id="contract-terms-heading">Terms</h2>
          <ol className="contract-terms">
            {contract.terms.map((term, index) => <li key={index}>{term}</li>)}
          </ol>
        </section>

        <section className="card" aria-labelledby="contract-signing-heading">
          <h2 id="contract-signing-heading">Signatures</h2>
          <ol className="signing-steps">
            {steps.map(step => (
              <li key={step.order} className={`signing-step${step.signedAt ? ' is-done' : ''}`}>
                <span className="signing-mark" aria-hidden="true">{step.signedAt ? '✓' : step.order}</span>
                <div>
                  <p><strong>{step.who}</strong></p>
                  <p className="muted">
                    {step.signedAt ? `Signed ${formatDateTime(step.signedAt)}` : 'Not signed yet'}
                  </p>
                </div>
              </li>
            ))}
          </ol>

          {contract.status === 'declined' && (
            <p className="form-error" role="status">
              This contract was declined, so it can't be signed. {isContractor
                ? 'Talk with the customer, then create a new contract.'
                : 'Talk with the contractor about what to change.'}
            </p>
          )}

          {waitingText && <p className="muted">{waitingText}</p>}

          {contract.yourTurn && !signingUrl && (
            <div className="actions actions-inline">
              <button type="button" className="btn btn-primary" disabled={opening} onClick={openSigning}>
                {opening ? 'Opening the signing form...' : 'Sign this contract'}
              </button>
            </div>
          )}
          {signingError && <p className="form-error" role="alert">{signingError}</p>}

          {signingUrl && (
            <div className="signing-form">
              <DocusealForm
                src={signingUrl}
                withTitle={false}
                withDecline
                sendCopyEmail={false}
                language="en"
                onComplete={handleSigned}
                onDecline={handleDeclined}
              />
            </div>
          )}

          {contract.status === 'signed' && (
            <>
              <div className="actions actions-inline">
                <button type="button" className="btn btn-primary" disabled={fetchingFiles} onClick={getFiles}>
                  {fetchingFiles ? 'Getting the signed copy...' : 'Get the signed PDF'}
                </button>
              </div>
              {filesError && <p className="form-error" role="alert">{filesError}</p>}
              {files && (
                <ul className="signed-files">
                  {files.documents.map(document => (
                    <li key={document.url}>
                      <a href={document.url} target="_blank" rel="noopener noreferrer">
                        Signed contract (PDF)
                      </a>
                    </li>
                  ))}
                  {files.auditLogUrl && (
                    <li>
                      <a href={files.auditLogUrl} target="_blank" rel="noopener noreferrer">
                        Audit trail: who signed, when, and from where (PDF)
                      </a>
                    </li>
                  )}
                </ul>
              )}
            </>
          )}

          <p className="test-mode-note">
            Signed through DocuSeal in test mode. The PDF and audit trail are real, but test documents are
            marked as tests and are not legally binding.
          </p>
        </section>
      </div>

      <div className="actions actions-inline">{back}</div>
    </AppShell>
  );
}

export default ContractReview;
