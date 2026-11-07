// Contracts live on the server now (/api/contracts); these helpers only check
// the form and label statuses. The server repeats every check.

export function validateContract(fields) {
  const required = ['projectName', 'customerUsername', 'customerName', 'contractorName',
    'description', 'cost', 'startDate', 'endDate', 'terms'];
  if (required.some(key => !String(fields[key] ?? '').trim())) {
    return 'Complete every field before creating the contract.';
  }
  if (!/^\d+(\.\d{1,2})?$/.test(fields.cost) || Number(fields.cost) <= 0 ||
      !Number.isFinite(Number(fields.cost))) {
    return 'Enter a total cost greater than zero with at most two decimal places.';
  }
  const validDate = value => /^\d{4}-\d{2}-\d{2}$/.test(value) &&
    Number.isFinite(Date.parse(value)) && new Date(value).toISOString().slice(0, 10) === value;
  if (!validDate(fields.startDate) || !validDate(fields.endDate) || fields.endDate < fields.startDate) {
    return 'Enter valid dates with completion on or after the start date.';
  }
  return '';
}

/** Short status label for a contract, from the viewer's side. */
export function statusLabel(contract) {
  switch (contract.status) {
    case 'signed': return 'Signed by both';
    case 'declined': return 'Declined';
    case 'awaiting_customer': return contract.yourTurn ? 'Your signature needed' : 'Waiting on customer';
    default: return contract.yourTurn ? 'Your signature needed' : 'Waiting on contractor';
  }
}

export function formatMoney(amount) {
  return Number(amount).toLocaleString('en-US', { style: 'currency', currency: 'USD' });
}

/** Dates arrive as "2026-11-02"; show them without shifting a day for time zones. */
export function formatDate(isoDate) {
  if (!isoDate) return '';
  const [year, month, day] = isoDate.split('-').map(Number);
  return new Date(year, month - 1, day).toLocaleDateString('en-US', { month: 'long', day: 'numeric', year: 'numeric' });
}

export function formatDateTime(instant) {
  if (!instant) return '';
  return new Date(instant).toLocaleString('en-US', {
    month: 'long', day: 'numeric', year: 'numeric', hour: 'numeric', minute: '2-digit',
  });
}
