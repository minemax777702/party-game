import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
const enabledGames = new Set((process.env.PARTY_GAMES ?? 'who-am-i,own-quiz').split(',').map(value => value.trim()).filter(Boolean))
if ([...enabledGames].some(id => !['who-am-i','own-quiz'].includes(id))) throw new Error('Unknown PARTY_GAMES module')
export default defineConfig({
  plugins: [vue()],
  define: { __PARTY_WHO_AM_I__: JSON.stringify(enabledGames.has('who-am-i')), __PARTY_OWN_QUIZ__: JSON.stringify(enabledGames.has('own-quiz')) },
  build: { target: ['chrome79', 'safari13.1', 'firefox78'], cssTarget: 'chrome79' },
})
