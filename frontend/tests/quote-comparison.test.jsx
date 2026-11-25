// @vitest-environment jsdom
import { afterEach, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import Quotes from '../src/pages/Quotes';

afterEach(() => { cleanup(); vi.unstubAllGlobals(); });
it('compares only the selected project and sorts inclusive totals without adding materials', async () => {
  const rows = [
    { id: 1, projectRequestId: 10, jobTitle: 'First repair', contractorUsername: 'First', price: 100, materialCost: 80 },
    { id: 2, projectRequestId: 10, jobTitle: 'Second repair', contractorUsername: 'Second', price: 150, materialCost: 10 },
    { id: 3, projectRequestId: 99, jobTitle: 'Unrelated job', contractorUsername: 'Other', price: 1, materialCost: 0 },
  ].map(q => ({ ...q, status: 'sent', estimatedDays: 1, materialEstimate: { id: q.id, totalCost: q.materialCost, materials: [] } }));
  vi.stubGlobal('fetch', vi.fn(async url => ({ ok: true, json: async () => String(url).includes('/quotes?') ? rows : [] })));
  render(<MemoryRouter initialEntries={[{ pathname: '/quotes', state: { user: { id: 5, role: 'customer' }, projectId: 10 } }]}><Quotes /></MemoryRouter>);
  await screen.findByText('2 quotes from contractors. Compare them, then accept one.');
  expect(screen.queryByText('Unrelated job')).toBeNull();
  fireEvent.change(screen.getByLabelText('Sort by'), { target: { value: 'price' } });
  const tableRows = within(screen.getByRole('table')).getAllByRole('row');
  expect(tableRows).toHaveLength(3);
  expect(tableRows[1].textContent).toContain('First');
  expect(tableRows[2].textContent).toContain('Second');
});
