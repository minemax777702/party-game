export function normalizeWord(value) {
  return value.trim().toLowerCase().replace(/ё/g, 'е')
}

function signature(word) {
  const counts = new Uint8Array(32)
  let mask = 0
  for (const letter of word) {
    const index = letter.charCodeAt(0) - 1072
    if (index < 0 || index >= 32) return null
    counts[index]++
    mask |= 1 << index
  }
  return { counts, mask }
}

export function buildDictionary(text, sources) {
  const puzzles = sources.map(source => {
    const normalized = normalizeWord(source)
    const letters = signature(normalized)
    if (!letters) throw new Error('Invalid source: ' + source)
    return { source, normalized, ...letters, words: new Set() }
  })
  const maxLength = Math.max(...puzzles.map(puzzle => puzzle.normalized.length))
  for (const line of text.split(/\r?\n/)) {
    const word = normalizeWord(line)
    if (word.length < 3 || word.length > maxLength || !/^[а-я]+$/.test(word)) continue
    const letters = signature(word)
    for (const puzzle of puzzles) {
      if (word.length > puzzle.normalized.length || (letters.mask & ~puzzle.mask) !== 0) continue
      if (letters.counts.every((count,index) => count <= puzzle.counts[index])) puzzle.words.add(word)
    }
  }
  return puzzles.map(puzzle => [puzzle.source, [...puzzle.words].sort()])
}
