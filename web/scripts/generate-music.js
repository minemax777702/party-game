import { mkdir, writeFile } from 'node:fs/promises'
import { themes, renderTheme, encodeWav } from './music.js'
const directory = new URL('../public/music/', import.meta.url)
await mkdir(directory, { recursive: true })
for (const [name, theme] of Object.entries(themes)) {
  const wav = encodeWav(renderTheme(theme))
  await writeFile(new URL(name + '.wav', directory), wav)
}
