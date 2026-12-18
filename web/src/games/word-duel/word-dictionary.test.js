import test from 'node:test'
import assert from 'node:assert/strict'
import { buildDictionary, normalizeWord } from '../../../scripts/word-dictionary.js'
import { readFileSync } from 'node:fs'
test('dictionary accepts forms and normalizes ё, rejects extra letters', () => {
  const result = buildDictionary('лес\nлеса\nлёд\nсело\nлесса\nлесоводство\nxxx\n', ['ЛЕСОВОДСТВО'])
  assert.deepEqual(result[0][1], ['лед','лес','лесоводство','село'])
  assert.equal(normalizeWord('  ЁЛКА '), 'елка')
})
test('new source words contain at least ten characters', () => {
  const sources = JSON.parse(readFileSync(new URL('../../../scripts/word-sources.json', import.meta.url), 'utf8'))
  assert.ok(sources.slice(8).length >= 20)
  assert.ok(sources.slice(8).every(word => word.length >= 10))
})
