// Contracts live on the server (/api/contracts) and are created when a customer
// accepts a quote. These helpers only label statuses and format values for
// display; the server does all validation.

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
