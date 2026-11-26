const nf = new Intl.NumberFormat('en-US')

export function fmtNumber(n: number | null | undefined): string {
  return n == null ? '—' : nf.format(n)
}

export function fmtDecimal(n: number | null | undefined, digits = 2): string {
  return n == null ? '—' : nf.format(Number(n.toFixed(digits)))
}

export function fmtDate(iso: string | null | undefined): string {
  if (!iso) return '—'
  const d = new Date(iso)
  if (Number.isNaN(d.getTime())) return '—'
  return d.toLocaleDateString('en-GB', { day: '2-digit', month: 'short', year: 'numeric' })
}

export function fmtDuration(sec: number | null | undefined): string {
  if (sec == null) return '—'
  const s = Math.round(sec)
  return `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`
}

const STOPS: [number, [number, number, number]][] = [
  [0, [66, 144, 251]], [1.25, [79, 192, 255]], [2, [79, 255, 213]], [2.5, [124, 255, 79]],
  [3.3, [246, 240, 92]], [4.2, [255, 128, 104]], [4.9, [255, 78, 111]], [5.8, [198, 69, 184]],
  [6.7, [124, 99, 222]], [8, [140, 120, 255]],
]

export function starColor(stars: number): string {
  if (stars <= STOPS[0][0]) return `rgb(${STOPS[0][1].join(',')})`
  for (let i = 1; i < STOPS.length; i++) {
    const [s1, c1] = STOPS[i]
    if (stars <= s1) {
      const [s0, c0] = STOPS[i - 1]
      const t = (stars - s0) / (s1 - s0)
      return `rgb(${c0.map((v, k) => Math.round(v + (c1[k] - v) * t)).join(',')})`
    }
  }
  return `rgb(${STOPS[STOPS.length - 1][1].join(',')})`
}
