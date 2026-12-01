// @vitest-environment jsdom
import { afterEach, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import DeleteAccount from '../src/components/DeleteAccount';

afterEach(() => { cleanup(); vi.restoreAllMocks(); });

const renderIt = () => render(<MemoryRouter><DeleteAccount user={{ id: 7 }} /></MemoryRouter>);

it('asks for the password before sending anything', () => {
  const fetchSpy = vi.spyOn(globalThis, 'fetch');
  renderIt();
  fireEvent.click(screen.getByRole('button', { name: /Delete my account/ }));
  fireEvent.click(screen.getByRole('button', { name: /Permanently delete account/ }));
  expect(screen.getByRole('alert').textContent).toMatch(/password/);
  expect(fetchSpy).not.toHaveBeenCalled();
});

it('shows the server reason when deletion is refused', async () => {
  vi.spyOn(globalThis, 'fetch').mockResolvedValue(new Response(
    JSON.stringify({ message: 'Your account cannot be deleted because you have 1 accepted job.' }), { status: 409 }));
  renderIt();
  fireEvent.click(screen.getByRole('button', { name: /Delete my account/ }));
  fireEvent.change(screen.getByLabelText(/Type your password/), { target: { value: 'testpass' } });
  fireEvent.click(screen.getByRole('button', { name: /Permanently delete account/ }));
  await waitFor(() => expect(screen.getByRole('alert').textContent).toMatch(/1 accepted job/));
  const [url, options] = globalThis.fetch.mock.calls[0];
  expect(url).toMatch(/\/api\/users\/7$/);
  expect(options.method).toBe('DELETE');
  expect(JSON.parse(options.body)).toEqual({ password: 'testpass' });
});
