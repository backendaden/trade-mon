const money = value => `$${Number(value).toFixed(2)}`;
export default function QuoteCosts({ quote }) {
  return <>
    <dl className="detail-row"><dt>Total quote (labor + materials)</dt><dd>{money(quote.price)}</dd></dl>
    <dl className="detail-row"><dt>Included materials estimate</dt><dd>{quote.materialEstimate
      ? `${money(quote.materialEstimate.totalCost)} (estimate #${quote.materialEstimate.id})`
      : 'Breakdown not provided'}</dd></dl>
    <p className="muted">The quote total includes labor and materials. Material estimates are a breakdown, not an additional charge.</p>
    {quote.materialEstimate && <>
      <p className="muted">The latest material estimate from this contractor for this project is shown.</p>
      <details><summary>Material breakdown</summary><ul>{quote.materialEstimate.materials.map((item, index) =>
        <li key={index}>{item.name}: {item.quantity} × {money(item.unitCost)} = {money(item.lineTotal)}</li>)}</ul></details>
    </>}
  </>;
}
