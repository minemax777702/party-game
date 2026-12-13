import { readFile, mkdir, writeFile } from 'node:fs/promises'
import { dirname, resolve } from 'node:path'
import { createHash } from 'node:crypto'
import { buildDictionary } from './word-dictionary.js'

const revision = 'da928754c05006d60d620e754786ad0952a7d933'
const blobHash = '61a1561856a628e72e8ea0d97ca351a35168b20e'
const sourceUrl = 'https://raw.githubusercontent.com/weiss-d/russian-words-plain/' + revision + '/russian.txt'
const output = resolve(process.argv[2] || '../android/host/build/generated/wordDictionary/GeneratedWordDictionary.kt')
const cache = resolve(dirname(output), '../word-dictionary-cache', revision + '.txt')
const sources = JSON.parse(await readFile(new URL('./word-sources.json', import.meta.url), 'utf8'))
function verify(bytes) {
  const hash = createHash('sha1').update('blob ' + bytes.length + '\0').update(bytes).digest('hex')
  if (hash !== blobHash) throw new Error('Unexpected dictionary blob hash: ' + hash)
}
let bytes
try {
  bytes = await readFile(cache)
  verify(bytes)
} catch {
  const response = await fetch(sourceUrl, { signal: AbortSignal.timeout(120000) })
  if (!response.ok) throw new Error('Dictionary download failed: HTTP ' + response.status)
  bytes = Buffer.from(await response.arrayBuffer())
  verify(bytes)
  await mkdir(dirname(cache), { recursive: true })
  await writeFile(cache, bytes)
}
const puzzles = buildDictionary(new TextDecoder('utf-8', { fatal: true }).decode(bytes), sources)
for (const [source, words] of puzzles) {
  if (words.length < (source.length >= 10 ? 50 : 8)) throw new Error('Too few dictionary words for ' + source + ': ' + words.length)
}
function chunks(words) {
  const result = []
  let current = ''
  for (const word of words) {
    if (current.length + word.length + 1 > 6000) { result.push(current); current = '' }
    current += (current ? ' ' : '') + word
  }
  if (current) result.push(current)
  return result
}
const quote = value => JSON.stringify(value)
const kotlin = [
  'package partygame.game',
  '',
  '// Generated from a pinned MIT-licensed Russian word list. Do not edit.',
  'internal object GeneratedWordDictionary {',
  '    val words: List<Pair<String, Set<String>>> by lazy {',
  '        listOf(',
  ...puzzles.map(([source, words], index) => '            puzzle(' + quote(source) + ', arrayOf(' + chunks(words).map(quote).join(', ') + '))' + (index < puzzles.length - 1 ? ',' : '')),
  '        )',
  '    }',
  '    private fun puzzle(source: String, chunks: Array<String>): Pair<String, Set<String>> =',
  '        source to chunks.flatMap { it.split(" ") }.toSet()',
  '}',
  ''
].join('\n')
await mkdir(dirname(output), { recursive: true })
await writeFile(output, kotlin, 'utf8')
console.log('Generated ' + puzzles.length + ' puzzles, ' + puzzles.reduce((sum, [,words]) => sum + words.length,0) + ' accepted word/puzzle pairs')
