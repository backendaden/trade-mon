import { CRITERIA } from '../js/matchMath';

/**
 * "How this ranking was made": the matching process laid out step by step.
 * It shows how many contractors each stage kept, the weights that were
 * applied, and the plain-English log the server wrote while it ran.
 */
export default function MatchPipeline({ run }) {
  const weights = run.appliedWeights || {};
  const parts = CRITERIA.filter(({ key }) => (weights[key] ?? 0) > 0);

  const stages = [
    { label: 'In this trade', count: run.candidates },
    { label: 'Within your radius', count: run.withinRadius },
    { label: 'Free in your 2 weeks', count: run.withinRadius - (run.removedUnavailable ?? 0) },
    { label: 'Ranked', count: run.results.length },
  ];

  return (
    <details className="card match-pipeline" open>
      <summary>How this ranking was made</summary>

      <ol className="pipeline-stages" aria-label="Contractors kept at each stage">
        {stages.map((stage, index) => (
          <li key={stage.label}>
            <span className="pipeline-count">{stage.count}</span>
            <span className="pipeline-label">{stage.label}</span>
            {index < stages.length - 1 && <span className="pipeline-arrow" aria-hidden="true">&rarr;</span>}
          </li>
        ))}
      </ol>

      {run.importance && (
        <p className="field-hint">
          Your importance ratings: {CRITERIA.map(({ key, label }) => `${label} ${run.importance[key] ? run.importance[key] : 'off'}`).join(', ')}.
        </p>
      )}
      <p className="section-label">Share of the final score</p>
      <div className="weight-bar" role="img"
        aria-label={`Weights: ${parts.map(({ key, label }) => `${label} ${weights[key]}%`).join(', ')}`}>
        {parts.map(({ key }, index) => (
          <span key={key} className={`weight-seg weight-seg-${index % 6}`} style={{ width: `${weights[key]}%` }} />
        ))}
      </div>
      <ul className="weight-legend">
        {parts.map(({ key, label }, index) => (
          <li key={key}><span className={`weight-dot weight-seg-${index % 6}`} aria-hidden="true" />{label} {weights[key]}%</li>
        ))}
      </ul>

      <p className="section-label">What happened, step by step</p>
      <ol className="pipeline-steps">
        {run.steps.map((step) => <li key={step}>{step}</li>)}
      </ol>
      <p className="field-hint">
        {run.saved
          ? `Saved as run ${run.runId}. Open Match history to export it.`
          : 'Log in to save this run to your match history.'}
      </p>
    </details>
  );
}
