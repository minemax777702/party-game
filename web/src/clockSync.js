// Both endpoints use monotonic clocks. A midpoint sample estimates their offset.
export function clockSample(start, end, serverNow) {
  if (![start,end,serverNow].every(Number.isFinite) || end < start || end-start>2000) return null
  return { offset:serverNow-(start+end)/2, rtt:end-start }
}
export function bestClockSample(samples) {
  return samples.filter(Boolean).reduce((best,sample)=>!best||sample.rtt<best.rtt?sample:best,null)
}
