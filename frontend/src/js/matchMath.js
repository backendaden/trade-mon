/**
 * The weighting step of matching, in the browser.
 *
 * The server scores each contractor on seven criteria (0 to 100 each) and
 * sends those scores with every result. Moving a weight slider only changes
 * how much each score counts, so the page can re-rank instantly with the same
 * arithmetic the server uses (MatchWeights and MatchScorer.combine). A server
 * run is still what gets saved to the match history.
 */

export const CRITERIA = [
  { key: 'distance', label: 'Distance', help: '100 points at 0 miles, falling to 0 at 50 miles.' },
  { key: 'skills', label: 'Skills', help: 'How well their skills and bio fit your project description.' },
  { key: 'experience', label: 'Experience & credentials', help: 'Years of experience (20 or more = 70 points), plus 10 each for a license, insurance and a business registration (self-reported).' },
  { key: 'rating', label: 'Reviews', help: 'Average stars, pulled toward 3.0 until there are several reviews.' },
  { key: 'trackRecord', label: 'Track record', help: 'Quotes accepted on TRADE-MON; 10 or more is full marks.' },
  { key: 'availability', label: 'Availability', help: 'Free working days in the two weeks from your start date; 10 or more is full marks.' },
  { key: 'workmanship', label: 'Workmanship', help: 'How good their finished work is: an AI review of their work photos when AI is on, otherwise what reviews say about the work (neat, level vs. sloppy, crooked) plus credit for posting work photos. Unrated contractors count as 50.' },
];

/** Importance 3, 2, 2, 2, 1, 2, 2 (each step is 20). Same as MatchWeights.defaults() on the server. */
export const DEFAULT_WEIGHTS = { distance: 60, skills: 40, experience: 40, rating: 40, trackRecord: 20, availability: 40, workmanship: 40 };

/** One step of the 1 to 5 importance rating is worth this much weight (importance 5 = 100). */
export const POINTS_PER_IMPORTANCE = 20;

export const IMPORTANCE_LABELS = ['Off', 'Low', 'Some', 'Medium', 'High', 'Top'];

/** The 0 to 5 importance a 0 to 100 weight corresponds to. */
export function importanceOf(weight) {
  const value = Number(weight) || 0;
  if (value <= 0) return 0;
  return Math.max(1, Math.min(5, Math.round(value / POINTS_PER_IMPORTANCE)));
}

/** The weight for a 0 to 5 importance rating. */
export function weightFor(importance) {
  return Math.max(0, Math.min(5, importance)) * POINTS_PER_IMPORTANCE;
}

export const SORTS = [
  { value: 'score', label: 'Best overall match' },
  { value: 'distance', label: 'Closest first' },
  { value: 'rating', label: 'Highest rated' },
  { value: 'experience', label: 'Most experienced' },
  { value: 'availability', label: 'Soonest available' },
];

const round1 = (value) => Math.round(value * 10) / 10;

export function sameWeights(a, b) {
  return CRITERIA.every(({ key }) => Math.abs((a[key] ?? 0) - (b[key] ?? 0)) < 0.05);
}

/** Scales the weights to add up to 100. With no description, the skills share is spread over the rest. */
export function normalizeWeights(weights, skillsUsed = true) {
  const raw = { ...weights };
  if (!skillsUsed) raw.skills = 0;
  let total = CRITERIA.reduce((sum, { key }) => sum + (Number(raw[key]) || 0), 0);
  if (total <= 0) {
    // Nothing left to count: fall back to distance alone.
    return { distance: 100, skills: 0, experience: 0, rating: 0, trackRecord: 0, availability: 0, workmanship: 0 };
  }
  const scaled = {};
  CRITERIA.forEach(({ key }) => { scaled[key] = ((Number(raw[key]) || 0) * 100) / total; });
  return scaled;
}

function compareFor(sort) {
  const byScore = (a, b) => b.matchScore - a.matchScore;
  const tie = (a, b) =>
    byScore(a, b)
    || (b.criterionScores?.rating ?? 0) - (a.criterionScores?.rating ?? 0)
    || (b.experienceYears ?? 0) - (a.experienceYears ?? 0)
    || String(a.username).toLowerCase().localeCompare(String(b.username).toLowerCase());
  switch (sort) {
    case 'distance':
      return (a, b) => (a.distanceMiles ?? Infinity) - (b.distanceMiles ?? Infinity) || tie(a, b);
    case 'rating':
      return (a, b) => (b.criterionScores?.rating ?? 0) - (a.criterionScores?.rating ?? 0) || tie(a, b);
    case 'experience':
      return (a, b) => (b.experienceYears ?? 0) - (a.experienceYears ?? 0) || tie(a, b);
    case 'availability':
      return (a, b) => String(a.nextAvailableDate ?? '9999-12-31').localeCompare(String(b.nextAvailableDate ?? '9999-12-31'))
        || (b.freeDays ?? 0) - (a.freeDays ?? 0) || tie(a, b);
    default:
      return tie;
  }
}

/** Re-weights and re-ranks results from the server without another request. */
export function rescore(results, weights, skillsUsed, sort) {
  const applied = normalizeWeights(weights, skillsUsed);
  const scored = results.map((result) => {
    const points = {};
    let total = 0;
    CRITERIA.forEach(({ key }) => {
      const value = ((result.criterionScores?.[key] ?? 0) * applied[key]) / 100;
      points[key] = round1(value);
      total += value;
    });
    return { ...result, scoreContributions: points, matchScore: round1(total) };
  });
  scored.sort(compareFor(sort));
  return scored.map((result, index) => ({ ...result, rank: index + 1 }));
}
