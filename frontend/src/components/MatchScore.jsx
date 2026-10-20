/**
 * The score ring on a match row. The number is the score MatchingService
 * returned; the wording underneath carries the same meaning in text, so the
 * ring colour is never the only thing saying how good a match is.
 */

const RADIUS = 34;
const CIRCUMFERENCE = 2 * Math.PI * RADIUS;

function band(score) {
  if (score >= 75) return { label: 'Strong match', tone: 'strong' };
  if (score >= 50) return { label: 'Good match', tone: 'good' };
  return { label: 'Fair match', tone: 'fair' };
}

function MatchScore({ score }) {
  const safe = Math.max(0, Math.min(100, Number(score) || 0));
  const { label, tone } = band(safe);
  const offset = CIRCUMFERENCE - (safe / 100) * CIRCUMFERENCE;

  return (
    <div className={`score score-${tone}`}>
      <svg className="score-ring" viewBox="0 0 80 80" role="img" aria-label={`${label}, ${Math.round(safe)} out of 100`}>
        <circle className="score-track" cx="40" cy="40" r={RADIUS} />
        <circle
          className="score-value"
          cx="40"
          cy="40"
          r={RADIUS}
          strokeDasharray={CIRCUMFERENCE}
          strokeDashoffset={offset}
        />
        <text className="score-number" x="40" y="40" textAnchor="middle" dominantBaseline="central">
          {Math.round(safe)}
        </text>
      </svg>
      <p className="score-label">{label}</p>
    </div>
  );
}

export default MatchScore;
