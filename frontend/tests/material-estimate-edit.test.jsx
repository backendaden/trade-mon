// @vitest-environment jsdom
import { afterEach, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import MaterialEstimate from '../src/pages/MaterialEstimate';

afterEach(() => { cleanup(); vi.unstubAllGlobals(); });
const estimate = { id: 12, projectRequestId: 9, materials: [
  { name: 'Pipe', quantity: 0.125, unitCost: 0.12, description: null },
] };
function page() {
  render(<MemoryRouter initialEntries={[{ pathname: '/material-estimate', state: {
    user: { id: 7, role: 'contractor' }, estimate,
  } }]}><MaterialEstimate /></MemoryRouter>);
}
it('prefills an estimate, rounds the new total, and persists edits with authenticated PUT', async () => {
  const calls = [];
  vi.stubGlobal('fetch', vi.fn(async (url, options) => {
    calls.push({ url, options });
    return { ok: true, json: async () => options.method === 'PUT'
      ? { id: 12, totalCost: 0.03 } : [{ id: 9, trade: 'Plumbing', location: '16057', description: 'Repair' }] };
  }));
  page();
  await screen.findByRole('option', { name: /Repair/ });
  expect(screen.getByLabelText('Project *').disabled).toBe(true);
  expect(screen.getByLabelText('Material name *').value).toBe('Pipe');
  fireEvent.change(screen.getByLabelText('Quantity needed *'), { target: { value: '0.25' } });
  expect(screen.getByText('$0.03')).toBeTruthy();
  fireEvent.click(screen.getByRole('button', { name: 'Save changes' }));
  await screen.findByText(/#12 updated successfully/);
  const saved = calls.find(c => c.options.method === 'PUT');
  expect(saved.url).toMatch(/material-estimates\/12$/);
  expect(saved.options.credentials).toBe('include');
  expect(saved.options.headers['X-Requested-With']).toBe('TradeMon');
  expect(JSON.parse(saved.options.body)).toEqual({ projectRequestId: 9, materials: [
    { name: 'Pipe', quantity: '0.25', unitCost: '0.12', description: '' },
  ] });
  expect(screen.getByLabelText('Quantity needed *').value).toBe('0.25');
});
it('keeps edits and displays a server authorization failure', async () => {
  vi.stubGlobal('fetch', vi.fn(async (url, options) => ({ ok: options.method !== 'PUT',
    json: async () => options.method === 'PUT' ? { message: 'You can only edit your own estimates.' } : [{ id: 9 }],
  })));
  page();
  await screen.findByRole('option', { name: /#9/ });
  fireEvent.click(screen.getByRole('button', { name: 'Save changes' }));
  expect(await screen.findByRole('alert')).toHaveProperty('textContent', 'You can only edit your own estimates.');
  expect(screen.getByLabelText('Material name *').value).toBe('Pipe');
});
