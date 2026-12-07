// @vitest-environment jsdom
import { afterEach, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { AiMaterials, ProjectPhotoSets } from '../src/components/ProjectExtras';
import MatchControls from '../src/components/MatchControls';
import { DEFAULT_WEIGHTS } from '../src/js/matchMath';

afterEach(() => { cleanup(); vi.restoreAllMocks(); });

const estimate = {
  items: [{ name: 'Porcelain tile', quantity: '60 sq ft', lowCost: 120, highCost: 180 }],
  lowTotal: 120, highTotal: 180, notes: 'Assumes a 6x10 floor.', createdAt: 'now',
};

it('shows a saved estimate to anyone, with no button for contractors', () => {
  render(<AiMaterials project={{ id: 4, aiMaterials: estimate }} />);
  expect(screen.getByText(/\$120.00 to \$180.00/, { selector: 'p' })).toBeTruthy();
  expect(screen.getByText('Porcelain tile')).toBeTruthy();
  expect(screen.queryByRole('button')).toBeNull();
});

it('lets the owner ask for an estimate and shows the result', async () => {
  vi.spyOn(globalThis, 'fetch').mockResolvedValue(new Response(JSON.stringify(estimate), { status: 200 }));
  const onUpdated = vi.fn();
  render(<AiMaterials project={{ id: 4, aiMaterials: null }} canRequest onUpdated={onUpdated} />);
  fireEvent.click(screen.getByRole('button', { name: /Estimate materials with AI/ }));
  await waitFor(() => expect(onUpdated).toHaveBeenCalledWith({ id: 4, aiMaterials: estimate }));
  const [url, options] = globalThis.fetch.mock.calls[0];
  expect(url).toMatch(/\/api\/project-requests\/4\/ai-materials$/);
  expect(options.headers['X-Requested-With']).toBe('TradeMon');
});

it('explains when estimates are off', async () => {
  vi.spyOn(globalThis, 'fetch').mockResolvedValue(new Response(JSON.stringify({ message: 'AI estimates are turned off on this server.' }), { status: 503 }));
  render(<AiMaterials project={{ id: 4, aiMaterials: null }} canRequest onUpdated={() => {}} />);
  fireEvent.click(screen.getByRole('button', { name: /Estimate materials with AI/ }));
  await waitFor(() => expect(screen.getByRole('alert').textContent).toMatch(/turned off/));
});

it('labels the two photo sets', () => {
  render(<ProjectPhotoSets project={{ photos: ['a'], inspirationPhotos: ['b', 'c'] }} />);
  expect(screen.getByText('The space now')).toBeTruthy();
  expect(screen.getAllByAltText(/How they want it to look/)).toHaveLength(2);
});

it('lets the customer pick the weekdays that suit them', () => {
  const onDays = vi.fn();
  render(<MatchControls weights={DEFAULT_WEIGHTS} onWeights={() => {}} radius="" onRadius={() => {}} sort="score"
    onSort={() => {}} skillsUsed startDate="" onStartDate={() => {}} days={['mon']} onDays={onDays} />);
  fireEvent.click(screen.getByLabelText('Sat'));
  expect(onDays).toHaveBeenCalledWith(['mon', 'sat']);
  fireEvent.click(screen.getByLabelText('Mon'));
  expect(onDays).toHaveBeenCalledWith([]);
});
