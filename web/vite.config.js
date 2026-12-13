import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
export default defineConfig({
  plugins: [vue()],
  build: { target: ['chrome79', 'safari13.1', 'firefox78'], cssTarget: 'chrome79' },
})
