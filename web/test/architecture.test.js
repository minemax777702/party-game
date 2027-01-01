import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'

const allowed = {
  'game-contract': [],
  'game-engine': ['game-contract'],
  lobby: [],
  server: ['lobby', 'game-contract'],
  'game-runtime': ['server', 'game-engine', 'game-who-am-i', 'game-own-quiz'],
  'game-who-am-i': ['game-engine'],
  'game-own-quiz': ['game-engine'],
  host: ['server', 'game-runtime']
}

for (const [module, dependencies] of Object.entries(allowed)) {
  test(module + ' respects module boundaries', () => {
    const source = readFileSync(new URL('../../android/' + module + '/build.gradle.kts', import.meta.url), 'utf8')
    const actual = [...source.matchAll(/\bproject\s*\(\s*":([^"]+)"\s*\)/g)].map(match => match[1])
    for (const dependency of actual) assert.ok(dependencies.includes(dependency), module + ' -> ' + dependency)
  })
}
