import { matchCriteria, numberValue } from './matchDetails';

export default function MatchBreakdown({ contractor }) {
  return (
    <details className="match-breakdown">
      <summary>Match score breakdown</summary>
      <p>Overall match score: {numberValue(contractor.matchScore, ' out of 100')}</p>
      <div className="table-scroll" tabIndex={0} role="region" aria-label="Match score details">
        <table className="match-details-table">
          <caption>Information and contributions supplied by the matching service</caption>
          <thead><tr><th scope="col">Criterion</th><th scope="col">Information</th><th scope="col">Contribution to overall score</th></tr></thead>
          <tbody>
            {matchCriteria(contractor).map((criterion) => (
              <tr key={criterion.key}>
                <th scope="row">{criterion.label}</th>
                <td>{criterion.value}</td><td>{criterion.contribution}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <p className="field-hint">Contributions are weighted points toward the overall score. Not available means the matching service did not supply that detail; it does not mean zero. Service area is not a measured distance.</p>
    </details>
  );
}
