/**
 * Money is carried end-to-end as integer cents; this is the only place that
 * formats it for display, avoiding float precision issues (PRD 3.2 / 6).
 */
export function money(cents) {
  if (cents == null) return '¥0.00'
  return '¥' + (cents / 100).toFixed(2)
}
