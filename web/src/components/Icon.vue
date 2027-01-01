<script setup>
import { computed } from 'vue'
const props = defineProps({ name: { type: String, required: true }, size: { type: [Number, String], default: 20 } })
const paths = {
  // Lucide circle-dollar-sign (ISC): https://lucide.dev/icons/circle-dollar-sign
  coins: ['M22 12a10 10 0 1 1-20 0 10 10 0 1 1 20 0Z','M16 8h-6a2 2 0 1 0 0 4h4a2 2 0 1 1 0 4H8','M12 18V6'],
  crown: ['m2 8 5 4 5-7 5 7 5-4-3 12H5L2 8Z','M5 16h14'],
  settings: ['M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8Z','m10 3-.8 2.4-2 .9-2.4-.7-1.6 2.8 1.6 1.9v2.3l-1.6 1.9 1.6 2.8 2.4-.7 2 .9L10 21h4l.8-2.4 2-.9 2.4.7 1.6-2.8-1.6-1.9v-2.3l1.6-1.9-1.6-2.8-2.4.7-2-.9L14 3Z'],
  check: ['m5 12 4 4L19 6'],
  close: ['m6 6 12 12M18 6 6 18'],
  copy: ['M9 9h11v11H9z','M5 15H4V4h11v1'],
  play: ['m8 5 12 7-12 7Z'],
  pause: ['M9 5H6v14h3zM18 5h-3v14h3z'],
  skip: ['m5 5 11 7-11 7zM19 5v14'],
  lock: ['M6 11h12a2 2 0 0 1 2 2v6a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2v-6a2 2 0 0 1 2-2Z','M8 11V7a4 4 0 0 1 8 0v4'],
  unlock: ['M6 11h12a2 2 0 0 1 2 2v6a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2v-6a2 2 0 0 1 2-2Z','M8 11V7a4 4 0 0 1 7.5-2'],
  history: ['M3 12a9 9 0 1 0 3-6.7L3 8','M3 3v5h5M12 7v5l3 2'],
  volume: ['M3 9v6h4l5 4V5L7 9H3Z','M15 9a4 4 0 0 1 0 6M18 5a9 9 0 0 1 0 14'],
  muted: ['M3 9v6h4l5 4V5L7 9H3Z','m16 9 5 6m0-6-5 6'],
  fullscreen: ['M8 3H3v5m13-5h5v5M3 16v5h5m8 0h5v-5'],
  exitFullscreen: ['M3 8h5V3m8 0v5h5M8 21v-5H3m18 0h-5v5'],
  arrow: ['M4 12h15m-6-6 6 6-6 6'],
  logout: ['M10 17l5-5-5-5m5 5H3m12-8h4a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2h-4'],
  users: ['M15 21v-2a4 4 0 0 0-4-4H7a4 4 0 0 0-4 4v2m19 0v-2a4 4 0 0 0-3-3.9M9 3a4 4 0 1 0 0 8 4 4 0 0 0 0-8Zm7 0a4 4 0 0 1 0 8'],
  timer: ['M10 2h4m-2 5a8 8 0 1 0 8 8 8 8 0 0 0-8-8Zm0 4v4l3 2M18 5l2 2'],
  trophy: ['M8 21h8m-4-4v4M7 3h10v7a5 5 0 0 1-10 0V3ZM7 5H3v2a4 4 0 0 0 4 4m10-6h4v2a4 4 0 0 1-4 4'],
  star: ['m12 3 2.8 5.7 6.2.9-4.5 4.4 1.1 6.2-5.6-3-5.6 3 1.1-6.2L3 9.6l6.2-.9L12 3Z'],
  bolt: ['m13 2-9 12h7l-1 8 10-12h-7l1-8Z'],
  moon: ['M20 15a9 9 0 0 1-11-11 9 9 0 1 0 11 11Z'],
  sun: ['M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8ZM12 2v2m0 16v2M2 12h2m16 0h2M5 5l2 2m10 10 2 2M5 19l2-2M17 7l2-2'],
  heart: ['M20.5 5.5a5 5 0 0 0-7 0L12 7l-1.5-1.5a5 5 0 0 0-7 7L12 21l8.5-8.5a5 5 0 0 0 0-7Z'],
  diamond: ['m12 2 10 10-10 10L2 12 12 2Z'],
  flame: ['M12 22c5 0 8-3.2 8-7.5 0-3.3-2-5.8-5-8-.1 3-1.5 4-2.5 4.7C14 6 10 3 9 2c1 6-5 8-5 13 0 4 3 7 8 7Z'],
  orbit: ['M12 9a3 3 0 1 0 0 6 3 3 0 0 0 0-6Z','M4 7c3-4 8-1 12 3s6 9 3 11-8-1-12-5S1 10 4 7Z','M19 4c3 2 1 7-3 11S7 22 4 19 3 11 7 7s9-5 12-3Z'],
  screen: ['M3 4h18v13H3zM8 21h8m-4-4v4'],
  more: ['M5 12h.01M12 12h.01M19 12h.01'],
  info: ['M12 10v6m0-9h.01M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18Z'],
  music: ['M9 18V5l11-2v13M9 18c0 3-6 3-6 0s6-3 6 0Zm11-2c0 3-6 3-6 0s6-3 6 0ZM9 9l11-2'],
  flag: ['M5 21V4m0 1c5-5 9 5 15 0v11c-6 5-10-5-15 0'],
  stop: ['M8 3H16L21 8V16L16 21H8L3 16V8Z','M9 9H15V15H9Z']
}
const drawing = computed(() => paths[props.name] || paths.info)
</script>
<template>
  <svg :width="size" :height="size" viewBox="0 0 24 24" fill="none" stroke="currentColor"
       stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true" focusable="false" class="app-icon">
    <path v-for="(path,index) in drawing" :key="index" :d="path" />
  </svg>
</template>
