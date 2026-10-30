import { useEffect, useRef } from 'react';
import { matchCriteria, numberValue, textValue } from './matchDetails';

export default function ContractorComparison({ contractors, onClose }) {
  const heading = useRef(null);
  useEffect(() => { heading.current?.focus(); }, []);

  const rows = [
    { label: 'Trade', value: (c) => textValue(c.trade) },
    { label: 'Service area', value: (c) => textValue(c.serviceArea) },
    ...['Distance', 'Experience', 'Rating'].map((label, index) => ({
      label, value: (c) => matchCriteria(c)[index].value,
    })),
    { label: 'Overall match score', value: (c) => numberValue(c.matchScore, ' out of 100') },
    ...['Distance', 'Experience', 'Rating'].map((label, index) => ({
      label: `${label} contribution`, value: (c) => matchCriteria(c)[index].contribution,
    })),
  ];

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
          <tbody>{rows.map((row) => (
            <tr key={row.label}>
              <th scope="row">{row.label}</th>
              {contractors.map((c) => <td key={c.contractorId}>{row.value(c)}</td>)}
            </tr>
          ))}</tbody>
        </table>
      </div>
      <p className="field-hint">Contributions are weighted points toward the overall score. Not available means the matching service did not supply that detail; it does not mean zero. Service area is not a measured distance.</p>
    </section>
  );
}
