// Frontend-only ownership checks, not authentication or server authorization.
export function isCustomer(contract, user) {
  return user?.role === 'customer' && Boolean(user.username) &&
    contract.customerUsername === user.username.trim();
}

export function canViewContract(contract, user) {
  return isCustomer(contract, user) ||
    (user?.role === 'contractor' && user.id != null && contract.contractorId === user.id);
}

export function validateContract(fields) {
  if (Object.values(fields).some(value => !String(value).trim())) {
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

export function signContract(contracts, id, user, name, agreed, date) {
  if (!agreed || !name.trim()) return contracts;
  return contracts.map(contract =>
    contract.id === id && isCustomer(contract, user) && !contract.signature
      ? { ...contract, signature: { name: name.trim(), date } }
      : contract
  );
}
