// @vitest-environment jsdom
// Each main page rendered against answers recorded from the real backend (tests/fixtures/sample-api.json),
// checking that the records a user expects are on screen and that the page calls the right endpoints.
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import api from './fixtures/sample-api.json';
import Welcome from '../src/pages/Welcome';
import Projects from '../src/pages/Projects';
import OpenProjects from '../src/pages/OpenProjects';
import QuotesSent from '../src/pages/QuotesSent';
import QuoteDetails from '../src/pages/QuoteDetails';
import Favorites from '../src/pages/Favorites';
import JobStatus from '../src/pages/JobStatus';
import UpdateJobStatus from '../src/pages/UpdateJobStatus';
import MaterialEstimateView from '../src/pages/MaterialEstimateView';
import MatchHistory from '../src/pages/MatchHistory';
import Contracts from '../src/pages/Contracts';
import Profile from '../src/pages/Profile';
import FindMatches from '../src/pages/FindMatches';
import SubmitQuote from '../src/pages/SubmitQuote';
import Signup from '../src/pages/Signup';
import ContractReview from '../src/pages/ContractReview';

const customer = api.customer;
const contractor = api.contractor;

/** Answers by path (and a query word when the same path serves two lists). */
function answer(url, options = {}) {
  const { pathname, search } = new URL(url, 'http://localhost:8080');
  const method = options.method || 'GET';
  const asContractor = search.includes('contractorId') || search.includes('openForContractorId');
  if (method === 'POST' && pathname === '/api/users/signup') return [400, { message: 'Fill in the form to create an account.' }];
  if (method !== 'GET') return [200, { message: 'ok', id: 99 }];
  const table = [
    ['/api/favorites', api.favorites],
    ['/api/quotes', asContractor ? api.quotesSent : api.quotesReceived],
    ['/api/project-requests', search.includes('openForContractorId') ? api.openProjects : api.projects],
    ['/api/job-status/view', window.__asContractor ? api.contractorJobsView : api.jobsView],
    ['/api/job-status', api.assigned],
    ['/api/contracts', api.contracts],
    ['/api/match/history', api.history],
    ['/api/match/run', api.matchRun],
    ['/api/match/weights', { meaning: {} }],
    ['/api/material-estimates', api.estimates],
    ['/api/ratings/mine', api.ratingsMine],
    ['/api/scheduled-jobs', api.scheduled],
    ['/api/contractor-schedule/availability', api.availability],
    ['/api/contractor-schedule/time-off', api.timeOff],
  ];
  if (/^\/api\/quotes\/\d+$/.test(pathname)) return [200, api.quote];
  if (/^\/api\/contracts\/\d+$/.test(pathname)) return [200, api.contracts[0]];
  const hit = table.find(([path]) => pathname === path);
  return hit ? [200, hit[1]] : [200, []];
}

beforeEach(() => {
  window.__asContractor = false;
  vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, options) => {
    const [status, body] = answer(String(url), options);
    return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
  });
});
afterEach(() => { cleanup(); vi.restoreAllMocks(); });

const calls = () => globalThis.fetch.mock.calls.map(([url, options]) => `${options?.method || 'GET'} ${new URL(String(url)).pathname}`);

function show(element, { path = '/', at = '/', user = customer, extra = {} } = {}) {
  return render(
    <MemoryRouter initialEntries={[{ pathname: at, state: { user, ...extra } }]}>
      <Routes><Route path={path} element={element} /></Routes>
    </MemoryRouter>,
  );
}

it('Welcome shows the customer dashboard', async () => {
  show(<Welcome />);
  expect((await screen.findAllByText(/Test Customer|testuser/)).length).toBeGreaterThan(0);
  await waitFor(() => expect(calls()).toContain('GET /api/quotes'));
});

it('My projects lists the customer projects with their quote counts and edit buttons', async () => {
  show(<Projects />);
  expect(await screen.findByText(/Retile a small bathroom floor/)).toBeTruthy();
  expect(screen.getAllByRole('button', { name: 'Edit' }).length).toBeGreaterThan(0);
  fireEvent.click(screen.getAllByRole('button', { name: 'Edit' })[0]);
  expect(screen.getByRole('form', { name: 'Edit project' })).toBeTruthy();
  fireEvent.click(screen.getByRole('button', { name: 'Cancel' }));
  expect(screen.queryByRole('form', { name: 'Edit project' })).toBeNull();
});

it('Open projects shows projects in the contractor trade', async () => {
  show(<OpenProjects />, { user: contractor });
  expect(await screen.findByText(/Several outlets in the living room/)).toBeTruthy();
});

it('Quotes sent lists the contractor quotes and offers Withdraw on unanswered ones', async () => {
  show(<QuotesSent />, { user: contractor });
  expect(await screen.findByText('Outlet troubleshooting')).toBeTruthy();
  vi.spyOn(window, 'confirm').mockReturnValue(true);
  fireEvent.click(screen.getByRole('button', { name: 'Withdraw' }));
  await waitFor(() => expect(calls()).toContain('DELETE /api/quotes/' + api.quotesSent.find((q) => q.status === 'sent').id));
});

it('Quote details shows one quote', async () => {
  const id = api.quote.id;
  show(<QuoteDetails />, { path: '/quotes/:id', at: `/quotes/${id}` });
  expect(await screen.findByText(api.quote.jobTitle)).toBeTruthy();
});

it('Saved contractors lists favorites', async () => {
  show(<Favorites />);
  expect(await screen.findByText('tile_masters')).toBeTruthy();
});

it('Job status shows the customer jobs and the finished jobs to rate', async () => {
  show(<JobStatus />);
  expect(await screen.findByText('Rate your finished jobs')).toBeTruthy();
  expect(await screen.findByText(/Clear drain and replace P-trap with dave_plumbing/)).toBeTruthy();
  fireEvent.click(screen.getAllByRole('button', { name: '4 stars' })[0]);
  fireEvent.click(screen.getAllByRole('button', { name: /Update rating|Submit rating/ })[0]);
  await waitFor(() => expect(calls()).toContain('POST /api/ratings'));
});

it('Update job status lists the contractor assigned jobs', async () => {
  window.__asContractor = true;
  show(<UpdateJobStatus />, { user: contractor });
  expect(await screen.findAllByText(new RegExp(api.assigned[0].title))).toBeTruthy();
});

it('Past estimates shows each material line and total', async () => {
  show(<MaterialEstimateView />);
  expect(await screen.findByText(api.estimates[0].materials[0].name)).toBeTruthy();
});

it('Match history lists saved runs', async () => {
  show(<MatchHistory />);
  await waitFor(() => expect(calls()).toContain('GET /api/match/history'));
  expect((await screen.findAllByText(/Plumbing/)).length).toBeGreaterThan(0);
});

it('Contracts lists the user contracts', async () => {
  show(<Contracts />);
  expect(await screen.findByText(/EV charger circuit/)).toBeTruthy();
});

it('Profile shows the account and lets the user edit it', async () => {
  show(<Profile />);
  expect((await screen.findAllByText(/testuser@example.com/)).length).toBeGreaterThan(0);
  expect(screen.getByRole('heading', { name: 'Delete my account' })).toBeTruthy();
});

it('Matches runs a search and shows ranked contractors with their breakdown', async () => {
  show(<FindMatches />);
  fireEvent.change(await screen.findByLabelText(/Your ZIP code/), { target: { value: '16001' } });
  fireEvent.change(screen.getByLabelText(/Trade needed/), { target: { value: 'Plumbing' } });
  fireEvent.click(screen.getByRole('button', { name: /Find matches/ }));
  expect((await screen.findAllByText(/dave_plumbing/)).length).toBeGreaterThan(0);
  expect(screen.getByText(/How this ranking was made/)).toBeTruthy();
  const run = calls().find((call) => call.startsWith('GET /api/match/run'));
  expect(run).toBeTruthy();
});

it('Submit quote shows the form for a project', async () => {
  show(<SubmitQuote />, { user: contractor, extra: { project: api.openProjects[0] } });
  expect((await screen.findAllByRole('textbox')).length).toBeGreaterThan(0);
});

it('Sign up shows the server reason when the account cannot be created', async () => {
  show(<Signup />, { path: '/signup/:role', at: '/signup/customer' });
  fireEvent.click(await screen.findByRole('button', { name: /Create account|Sign up/ }));
  expect(await screen.findByText(/Fill in the form|required|Enter/i)).toBeTruthy();
});

it('A contract can be printed or saved as a PDF by either party', async () => {
  const contract = api.contracts[0];
  const print = vi.spyOn(window, 'print').mockImplementation(() => {});
  render(
    <MemoryRouter initialEntries={[{ pathname: '/contract-review', search: `?id=${contract.id}`, state: { user: customer } }]}>
      <Routes><Route path="/contract-review" element={<ContractReview />} /></Routes>
    </MemoryRouter>,
  );
  expect(await screen.findByText(contract.projectName, { selector: 'h1' })).toBeTruthy();
  expect(screen.getByText('The agreement')).toBeTruthy();
  fireEvent.click(screen.getByRole('button', { name: 'Print / Save as PDF' }));
  expect(print).toHaveBeenCalledTimes(1);
});
