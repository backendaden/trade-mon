// @vitest-environment jsdom
import { afterEach, expect, it } from 'vitest';
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { useState } from 'react';
import MatchControls from '../src/components/MatchControls';
import { DEFAULT_WEIGHTS, importanceOf, normalizeWeights, rescore, weightFor } from '../src/js/matchMath';

afterEach(cleanup);

function Harness() {
  const [weights, setWeights] = useState({ ...DEFAULT_WEIGHTS });
  return (
    <>
      <MatchControls weights={weights} onWeights={setWeights} radius="" onRadius={() => {}}
        sort="score" onSort={() => {}} skillsUsed startDate="" onStartDate={() => {}} />
      <pre data-testid="weights">{JSON.stringify(weights)}</pre>
    </>
  );
}

const current = () => JSON.parse(screen.getByTestId('weights').textContent);

it('moving one slider leaves every other setting where it was', () => {
  render(<Harness />);
  const before = current();
  fireEvent.change(screen.getByLabelText('Distance', { selector: 'input' }), { target: { value: '100' } });
  const after = current();
  expect(after.distance).toBe(100);
  for (const key of ['skills', 'experience', 'rating', 'trackRecord', 'availability']) {
    expect(after[key]).toBe(before[key]);
  }
  // The number shown beside each slider is its own setting, not a share that shrinks.
  expect(screen.getByLabelText('Skills', { selector: 'input' }).value).toBe(String(before.skills));
});

it('the 1 to 5 importance buttons set that part only', () => {
  render(<Harness />);
  fireEvent.click(screen.getByRole('button', { name: /Availability importance 5/ }));
  const after = current();
  expect(after.availability).toBe(100);
  expect(after.distance).toBe(DEFAULT_WEIGHTS.distance);
  expect(screen.getByRole('button', { name: /Availability importance 5/ }).getAttribute('aria-pressed')).toBe('true');
  fireEvent.click(screen.getByRole('button', { name: /Track record importance off/ }));
  expect(current().trackRecord).toBe(0);
});

it('importance and weight convert both ways', () => {
  expect(weightFor(3)).toBe(60);
  expect(importanceOf(60)).toBe(3);
  expect(importanceOf(0)).toBe(0);
  expect(importanceOf(5)).toBe(1);
});

it('a part rated 5 counts five times as much as a part rated 1', () => {
  const shares = normalizeWeights({ distance: 100, skills: 20, experience: 0, rating: 0, trackRecord: 0, availability: 0 });
  expect(shares.distance / shares.skills).toBeCloseTo(5);
});

it('can sort by soonest available', () => {
  const results = [
    { username: 'later', matchScore: 90, nextAvailableDate: '2026-12-10', freeDays: 3, criterionScores: {} },
    { username: 'sooner', matchScore: 50, nextAvailableDate: '2026-12-02', freeDays: 8, criterionScores: {} },
  ];
  expect(rescore(results, DEFAULT_WEIGHTS, true, 'availability')[0].username).toBe('sooner');
});
