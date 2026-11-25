// @vitest-environment jsdom
import { afterEach, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import CreateContract from '../src/pages/CreateContract';
afterEach(() => { cleanup(); vi.unstubAllGlobals(); });
it('copies and submits the inclusive quote price, keeping materials out of the addition', async () => {
  const quote = {id: 7, jobTitle: 'Sink repair', customerUsername: 'customer', description: 'Repair sink',
    price: 100, startDate: '2030-01-07', materialEstimate: {totalCost: 30}};
  const fetchMock = vi.fn(async (url, options) => ({ok: true, json: async () =>
    options?.method === 'POST' ? {id: 9} : String(url).includes('/quotes?') ? [quote] : []}));
  vi.stubGlobal('fetch', fetchMock);
  render(<MemoryRouter initialEntries={[{pathname:'/contracts/new',state:{user:{id:2,role:'contractor',fullName:'Contractor'}}}]}><CreateContract /></MemoryRouter>);
  const select = await screen.findByLabelText('Start from one of your quotes (optional)');
  fireEvent.change(select, {target:{value:'7'}});
  const cost = screen.getByLabelText('Total price (USD)');
  expect(cost.value).toBe('100');expect(cost.readOnly).toBe(true);
  fireEvent.change(screen.getByLabelText("Customer's full name"),{target:{value:'Customer'}});
  fireEvent.change(screen.getByLabelText('Estimated completion date'),{target:{value:'2030-01-08'}});
  fireEvent.change(screen.getByLabelText('Terms, one per line'),{target:{value:'Payment on completion'}});
  fireEvent.click(screen.getByRole('button',{name:'Create and sign'}));
  await waitFor(() => expect(fetchMock.mock.calls.some(([,options])=>options?.method==='POST')).toBe(true));
  const [,options]=fetchMock.mock.calls.find(([,options])=>options?.method==='POST');
  expect(JSON.parse(options.body)).toMatchObject({quoteId:7,cost:'100'});
  fireEvent.change(select,{target:{value:''}});
  expect(cost.readOnly).toBe(false);
});
