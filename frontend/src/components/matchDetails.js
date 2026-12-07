const NOT_AVAILABLE = 'Not available';

export function hasNumber(value) {
  return typeof value === 'number' && Number.isFinite(value);
}

export function textValue(value) {
  return typeof value === 'string' && value.trim() ? value : NOT_AVAILABLE;
}

export function numberValue(value, suffix = '') {
  return hasNumber(value) ? `${value}${suffix}` : NOT_AVAILABLE;
}

/** 2026-12-03 -> "Thu, Dec 3", read as a calendar date (no time zone shift). */
export function formatDay(isoDate) {
  const [year, month, day] = String(isoDate).split('-').map(Number);
  if (!year || !month || !day) return String(isoDate);
  return new Date(year, month - 1, day).toLocaleDateString(undefined, { weekday: 'short', month: 'short', day: 'numeric' });
}

function plural(count, word) {
  return `${count} ${word}${count === 1 ? '' : 's'}`;
}

/**
 * The six criteria for one contractor, in the order the score is built:
 * what the matching service measured (value), the 0-to-100 score it gave
 * (score), and the weighted points it added to the overall score (contribution).
 * Everything here is supplied by the matching service; nothing is calculated here.
 */
export function matchCriteria(contractor) {
  const scores = contractor.criterionScores || {};
  const points = contractor.scoreContributions || {};

  const distance = hasNumber(contractor.distanceMiles)
    ? `${contractor.distanceMiles.toFixed(1)} miles`
    : contractor.distanceEstimated ? 'Estimated from ZIP numbers' : NOT_AVAILABLE;

  const skills = contractor.matchedSkills?.length > 0
    ? contractor.matchedSkills.join(', ')
    : contractor.skills?.length > 0 ? 'No skill matches the description' : 'No skills listed';

  const reviews = hasNumber(contractor.reviewCount) && contractor.reviewCount > 0 && hasNumber(contractor.averageRating)
    ? `${contractor.averageRating.toFixed(1)} out of 5 (${plural(contractor.reviewCount, 'review')})`
    : 'No reviews yet';

  const info = {
    distance,
    skills,
    experience: [
      numberValue(contractor.experienceYears, ' years'),
      ...[['licenseProvided', 'license'], ['insuranceProvided', 'insurance'], ['registrationProvided', 'registration']]
        .filter(([flag]) => contractor[flag]).map(([, label]) => label),
    ].join(', '),
    rating: reviews,
    trackRecord: hasNumber(contractor.acceptedJobs) ? `${plural(contractor.acceptedJobs, 'accepted job')}` : NOT_AVAILABLE,
    availability: hasNumber(contractor.freeDays)
      ? `${plural(contractor.freeDays, 'free day')} in 2 weeks${contractor.nextAvailableDate ? `, first ${formatDay(contractor.nextAvailableDate)}` : ''}${contractor.availabilitySet === false ? ' (hours not set, Mon-Fri assumed)' : ''}`
      : NOT_AVAILABLE,
    workmanship: hasNumber(contractor.workmanshipScore)
      ? `${contractor.workmanshipScore} out of 100 from their work photos${contractor.workmanshipNotes ? `: ${contractor.workmanshipNotes}` : ''}`
      : 'Work photos not rated yet (counts as 50)',
  };

  return [
    { key: 'distance', label: 'Distance' },
    { key: 'skills', label: 'Skills' },
    { key: 'experience', label: 'Experience & credentials' },
    { key: 'rating', label: 'Reviews' },
    { key: 'trackRecord', label: 'Track record' },
    { key: 'availability', label: 'Availability' },
    { key: 'workmanship', label: 'Workmanship' },
  ].map((criterion) => ({
    ...criterion,
    value: info[criterion.key],
    score: hasNumber(scores[criterion.key]) ? scores[criterion.key] : null,
    points: hasNumber(points[criterion.key]) ? points[criterion.key] : null,
    contribution: numberValue(points[criterion.key], ' points'),
  }));
}
