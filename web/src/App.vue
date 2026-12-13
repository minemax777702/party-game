<script setup>
import { computed } from 'vue'
import { useGame } from './useGame.js'
import Television from './views/Television.vue'
import MusicControl from './components/MusicControl.vue'
import Controller from './views/Controller.vue'
const role = location.pathname === '/host' ? 'host' : location.pathname === '/play' ? 'player' : 'tv'
const { state, me, connection, error, pending, command } = useGame(role)
function fullscreen() {
  const root = document.documentElement
  if (document.fullscreenElement) document.exitFullscreen?.()
  else if (root.requestFullscreen) root.requestFullscreen().catch(()=>{})
  else root.webkitRequestFullscreen?.()
}
const online = computed(() => ['online', 'fallback'].includes(connection.value))
</script>
<template>
  <main class="shell" :class="{ television: role === 'tv' }">
    <header class="header select-none"><div class="brand"><svg viewBox="0 0 32 32" width="32" height="32" aria-hidden="true"><rect width="32" height="32" rx="9" fill="#c5f477"/><path d="M10 9h7a5 5 0 0 1 0 10h-3v5h-4V9Zm4 4v3h3a1.5 1.5 0 0 0 0-3h-3Z" fill="#151a14"/></svg><strong>Party Game</strong></div><div class="flex items-center gap-4"><MusicControl v-if="role === 'tv'" :phase="state?.phase" :remaining="state?.remaining" :paused="state?.paused" :remote-enabled="state?.musicEnabled" :remote-volume="state?.musicVolume" /><button v-if="role==='tv'" class="rounded-xl border border-stroke bg-panel p-3" aria-label="Полноэкранный режим" @click="fullscreen">⛶</button><span class="connection"><i :class="{ active: online }"></i>{{ online ? 'В сети' : 'Подключение' }}</span></div></header>
    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <p v-if="state && !online" class="notice" role="status">Связь потеряна. Восстанавливаем подключение…</p>
    <section v-if="!state" class="panel text-center"><h1>Подключение к игре</h1><p class="muted">Проверьте локальную сеть, если подключение не удаётся.</p></section>
    <Television v-else-if="role === 'tv'" :state="state" />
    <Controller v-else :state="state" :me="me" :administrator="role === 'host'" :pending="pending" :online="online" @command="command" />
  </main>
</template>
