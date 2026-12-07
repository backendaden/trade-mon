// @vitest-environment jsdom
import { afterEach, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import NewProject from '../src/pages/NewProject';

// jsdom cannot draw images, so skip the resize step.
vi.mock('../src/js/projectPhotos', async (original) => ({
  ...(await original()),
  shrinkPhoto: async () => 'data:image/jpeg;base64,AAAA',
}));

afterEach(() => { cleanup(); vi.restoreAllMocks(); });

const customer = { id: 3, role: 'customer', serviceArea: '16057' };

// The page shell makes its own calls on load; only /suggest gets the given answer.
function serve(status, body) {
  vi.spyOn(globalThis, 'fetch').mockImplementation(async (url) => (String(url).endsWith('/suggest')
    ? new Response(JSON.stringify(body), { status })
    : new Response('[]', { status: 200 })));
}

const suggestCall = () => globalThis.fetch.mock.calls.find(([url]) => String(url).endsWith('/suggest'));

async function renderWithPhoto() {
  render(
    <MemoryRouter initialEntries={[{ pathname: '/projects/new', state: { user: customer } }]}>
      <NewProject />
    </MemoryRouter>,
  );
  const file = new File(['x'], 'sink.jpg', { type: 'image/jpeg' });
  fireEvent.change(document.getElementById('project-photos'), { target: { files: [file] } });
  return screen.findByRole('button', { name: /Suggest trade and details/ });
}

it('pre-fills the trade and description from the photo suggestion, and both stay editable', async () => {
  serve(200, {
    trade: 'Plumbing', projectType: 'Leaky sink repair', scope: 'Small', summary: 'Water drips from the trap under the kitchen sink.',
  });

  fireEvent.click(await renderWithPhoto());

  await waitFor(() => expect(screen.getByLabelText('Trade category').value).toBe('Plumbing'));
  expect(screen.getByLabelText(/What work do you want done/).value).toMatch(/drips from the trap/);
  expect(screen.getByText(/Leaky sink repair/)).toBeTruthy();
  const [, options] = suggestCall();
  expect(options.headers['X-Requested-With']).toBe('TradeMon');
  expect(JSON.parse(options.body).photos).toEqual(['data:image/jpeg;base64,AAAA']);

  fireEvent.change(screen.getByLabelText('Trade category'), { target: { value: 'HVAC' } });
  expect(screen.getByLabelText('Trade category').value).toBe('HVAC');
});

it('leaves the form alone and explains when suggestions are off', async () => {
  serve(503, { message: 'Photo suggestions are turned off on this server. Pick the trade yourself.' });

  fireEvent.click(await renderWithPhoto());

  await waitFor(() => expect(screen.getByRole('alert').textContent).toMatch(/turned off/));
  expect(screen.getByLabelText('Trade category').value).toBe('General Carpentry');
  expect(screen.getByLabelText(/What work do you want done/).value).toBe('');
});

it('keeps "space now" and "how I want it to look" photos apart when saving', async () => {
  vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, options) => (
    options?.method === 'POST' && String(url).endsWith('/api/project-requests')
      ? new Response(JSON.stringify({ id: 9, trade: 'Plumbing', location: '16057', description: 'x' }), { status: 200 })
      : new Response('[]', { status: 200 })));
  await renderWithPhoto();
  const goal = new File(['y'], 'dream.jpg', { type: 'image/jpeg' });
  fireEvent.change(document.getElementById('inspiration-photos'), { target: { files: [goal] } });
  await screen.findByAltText(/Photos of how you want it to look: dream.jpg/);
  fireEvent.change(screen.getByLabelText(/What work do you want done/), { target: { value: 'Replace the leaking kitchen faucet.' } });
  fireEvent.click(screen.getByRole('button', { name: /Save and find matches/ }));

  await screen.findByText(/1 of the space now, 1 of how you want it to look/);
  const [, options] = globalThis.fetch.mock.calls.find(([url, o]) => o?.method === 'POST' && String(url).endsWith('/api/project-requests'));
  const sent = JSON.parse(options.body);
  expect(sent.photos).toHaveLength(1);
  expect(sent.inspirationPhotos).toHaveLength(1);
});
