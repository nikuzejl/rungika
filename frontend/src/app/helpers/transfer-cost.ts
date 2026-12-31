export function transferCost(amount: number | string) {
  const cents = Math.round(Number(amount) * 100)
  const feeCents = Math.round(cents * 5 / 100)
  return { fees: feeCents / 100, total: (cents + feeCents) / 100 }
}
