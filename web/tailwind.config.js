/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{vue,js}'],
  corePlugins: { preflight: false },
  theme: {
    extend: {
      colors: {
        panel: '#1b1f2b',
        stroke: '#303646',
        muted: '#a9b0c1',
        accent: '#c5f477',
      },
    },
  },
}
