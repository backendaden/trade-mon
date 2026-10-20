import { Link, useLocation } from 'react-router-dom';
import './ContractReview.css';

function ContractReview({ contract = null }) {
  const { state } = useLocation();
  const user = state?.user;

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
        </>
      ) : (
        <p className="contract-review-note" role="status">No contract available.</p>
      )}

      <Link to={user ? '/welcome' : '/'} state={user ? { user } : undefined}>
        {user ? 'Back to Welcome' : 'Back to Home'}
      </Link>
    </main>
  );
}

export default ContractReview;
