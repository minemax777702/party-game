import { computed, onMounted, onUnmounted, ref, shallowRef } from 'vue'
import { acceptState } from './state.js'
export function useGame(role) {
  const state = shallowRef(null), session = shallowRef(null)
  const connection = ref('connecting'), error = ref(''), pending = ref(false)
  const key = 'party-session:' + role
  let lastSnapshotAt = 0
  let socket, retry, poll, heartbeat, stopped = false, reading = false, epoch = 0
  function save(value) {
    session.value = value
    try { if (value) localStorage.setItem(key, JSON.stringify(value)); else localStorage.removeItem(key) } catch {}
  }
  if (role !== 'tv') {
    try { session.value = JSON.parse(localStorage.getItem(key) || 'null') } catch {}
    const parts = location.hash.slice(1).split(':')
    if (role === 'host' && parts.length === 2) {
      save({ id: parts[0], token: parts[1] })
      history.replaceState(null, '', location.pathname)
    }
  }
  const me = computed(() => state.value?.players.find(p => p.id === session.value?.id))
  function apply(value) {
    if (!acceptState(state.value, value)) return
    if (state.value && state.value.roomId !== value.roomId) epoch++
    lastSnapshotAt = Date.now()
    state.value = value
    if (session.value && !value.players.some(p => p.id === session.value.id)) save(null)
  }
  async function request(path, body) {
    const controller = new AbortController()
    const timer = setTimeout(() => controller.abort(), 5000)
    try {
      const response = await fetch(path, { method: body ? 'POST' : 'GET', cache: 'no-store', signal: controller.signal,
        headers: body ? {'Content-Type': 'application/json; charset=utf-8'} : {},
        body: body ? JSON.stringify(body) : undefined })
      const data = await response.json()
      if (!response.ok) throw new Error(data.error || 'Ошибка сервера')
      return data
    } finally { clearTimeout(timer) }
  }
  async function refresh() {
    if (reading || stopped) return
    reading = true
    const generation = epoch
    try {
      const value = await request('/api/state')
      if (generation === epoch) apply(value)
      connection.value = socket?.readyState === 1 ? 'online' : 'fallback'
    } catch { if (socket?.readyState !== 1) connection.value = 'offline' }
    finally { reading = false }
  }
  async function command(action, fields = {}, silent = false) {
    if (pending.value && !silent) return
    if (!silent) pending.value = true
    if (!silent) error.value = ''
    try {
      const result = await request('/api/command', { ...fields, action, ...(session.value || {}) })
      if (action === 'join') save({ id: result.id, token: result.token })
      if (action === 'leave') save(null)
      if (result.state) apply(result.state)
      return result
    } catch (failure) { if (!silent) error.value = failure.name === 'AbortError' ? 'Сервер не отвечает' : failure.message }
    finally { if (!silent) pending.value = false }
  }
  function connect() {
    if (stopped || !window.WebSocket) return
    try {
      socket = new WebSocket('ws://' + location.hostname + ':8081')
      socket.onopen = () => { connection.value = 'online'; if (session.value) command('reconnect', {}, true) }
      socket.onmessage = event => { try { apply(JSON.parse(event.data)) } catch {} }
      socket.onerror = () => socket.close()
      socket.onclose = () => { if (!stopped) { connection.value = 'connecting'; refresh(); retry = setTimeout(connect, 2000) } }
    } catch { retry = setTimeout(connect, 2000) }
  }
  onMounted(() => {
    refresh(); connect()
    poll = setInterval(() => { if (socket?.readyState !== 1 || Date.now() - lastSnapshotAt > 4500) refresh() }, 1500)
    heartbeat = setInterval(() => { if (session.value) command('reconnect', {}, true) }, 8000)
  })
  onUnmounted(() => { stopped = true; clearTimeout(retry); clearInterval(poll); clearInterval(heartbeat); socket?.close() })
  return { state, session, me, connection, error, pending, command }
}
