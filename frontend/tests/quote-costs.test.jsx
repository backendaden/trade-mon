// @vitest-environment jsdom
import { afterEach, expect, it } from 'vitest';
import { cleanup, render, screen } from '@testing-library/react';
import QuoteCosts from '../src/components/QuoteCosts';
afterEach(cleanup);
it('keeps the inclusive total when a material breakdown is missing', () => {
  render(<QuoteCosts quote={{price:100, materialEstimate:null}} />);
  expect(screen.getByText('Breakdown not provided')).toBeTruthy();
  expect(screen.getByText('$100.00')).toBeTruthy();
});
it('shows the server total, linked estimate, and line rounding without changing quote price', () => {
  render(<QuoteCosts quote={{price:100, materialEstimate:{id:7,totalCost:0.02,
    materials:[{name:'Pipe',quantity:0.125,unitCost:0.12,lineTotal:0.02}]}}} />);
  expect(screen.getByText('$100.00')).toBeTruthy();
  expect(screen.queryByText('$100.02')).toBeNull();
  expect(screen.getByText('$0.02 (estimate #7)')).toBeTruthy();
  expect(screen.getByText(/Pipe: 0.125/).textContent).toContain('= $0.02');
});
