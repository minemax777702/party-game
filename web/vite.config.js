import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
const enabledGames = new Set((process.env.PARTY_GAMES ?? 'who-am-i').split(',').map(value => value.trim()).filter(Boolean))
if ([...enabledGames].some(id => id !== 'who-am-i')) throw new Error('Unknown PARTY_GAMES module')
export default defineConfig({
  plugins: [vue()],
  define: { __PARTY_WHO_AM_I__: JSON.stringify(enabledGames.has('who-am-i')) },
  build: { target: ['chrome79', 'safari13.1', 'firefox78'], cssTarget: 'chrome79' },
})
