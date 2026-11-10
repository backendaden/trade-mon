import { useEffect, useRef } from 'react';
import { matchCriteria, numberValue, textValue } from './matchDetails';

export default function ContractorComparison({ contractors, onClose }) {
  const heading = useRef(null);
  useEffect(() => { heading.current?.focus(); }, []);

  const criteria = contractors.map((c) => matchCriteria(c));
  const labels = criteria[0].map((criterion) => criterion.label);

  // The contractor with the most points on a row gets a text marker, so the best one is clear without colour.
  const bestIndex = (rowIndex) => {
    const points = criteria.map((list) => list[rowIndex].points ?? -1);
    const best = Math.max(...points);
    return best > 0 && points.filter((p) => p === best).length === 1 ? points.indexOf(best) : -1;
  };

  const overall = contractors.map((c) => c.matchScore ?? -1);
  const bestOverall = Math.max(...overall);

  return (
    <section className="card contractor-comparison" aria-labelledby="comparison-heading">
      <div className="actions actions-inline">
        <h2 id="comparison-heading" ref={heading} tabIndex={-1}>Contractor comparison</h2>
        <button type="button" className="btn btn-secondary" onClick={onClose}>Close comparison</button>
      </div>
      <div className="table-scroll" tabIndex={0} role="region" aria-label="Contractors side by side">
        <table className="match-details-table comparison-table">
          <caption>Compare {contractors.length} selected contractors. Scroll horizontally to see all columns on smaller screens.</caption>
          <thead><tr>
            <th scope="col">Matching information</th>
            {contractors.map((c) => <th scope="col" key={c.contractorId}>{textValue(c.username)}</th>)}
          </tr></thead>
          <tbody>
            <tr><th scope="row">Trade</th>{contractors.map((c) => <td key={c.contractorId}>{textValue(c.trade)}</td>)}</tr>
            <tr><th scope="row">Service area</th>{contractors.map((c) => <td key={c.contractorId}>{textValue(c.serviceArea)}</td>)}</tr>
            <tr><th scope="row">Rank in these results</th>{contractors.map((c) => <td key={c.contractorId}>{numberValue(c.rank, '')}</td>)}</tr>
            <tr>
              <th scope="row">Overall match score</th>
              {contractors.map((c, i) => (
                <td key={c.contractorId}>
                  {numberValue(c.matchScore, ' out of 100')}
                  {overall[i] === bestOverall && contractors.length > 1 ? ' (highest)' : ''}
                </td>
              ))}
            </tr>
            {labels.map((label, rowIndex) => (
              <tr key={label}>
                <th scope="row">{label}</th>
                {criteria.map((list, i) => (
                  <td key={contractors[i].contractorId}>
                    <span>{list[rowIndex].value}</span>
                    <br />
                    <span className="field-hint">
                      {list[rowIndex].contribution}{bestIndex(rowIndex) === i ? ' (most on this row)' : ''}
                    </span>
                  </td>
                ))}
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <p className="field-hint">Points are the weighted share each part adds to the overall score. Not available means the matching service did not supply that detail; it does not mean zero.</p>
    </section>
  );
}
