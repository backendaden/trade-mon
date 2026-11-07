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

// Optional future API fields, not calculated here. Contributions must be
// weighted points toward matchScore (out of 100), not raw criterion scores.
// Coordinate these names with the backend before enabling their response.
export function matchCriteria(contractor) {
  return [
    {
      key: 'distance', label: 'Distance',
      value: numberValue(contractor.distanceMiles, ' miles'),
    },
    {
      key: 'experience', label: 'Experience',
      value: numberValue(contractor.experienceYears, ' years'),
    },
    {
      key: 'rating', label: 'Rating',
      value: hasNumber(contractor.averageRating)
        ? `${contractor.averageRating.toFixed(1)} out of 5` : NOT_AVAILABLE,
    },
  ].map((criterion) => ({
    ...criterion,
    contribution: numberValue(contractor.scoreContributions?.[criterion.key], ' points'),
  }));
}
