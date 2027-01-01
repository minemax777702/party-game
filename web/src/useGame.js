import { computed, onMounted, onUnmounted, ref, shallowRef, watch } from 'vue'
import { acceptState, mergePresentation, remainingAt } from './state.js'
import { privateKey, gameUi } from './games.js'
import { clockSample, bestClockSample } from './clockSync.js'

export const PROTOCOL_VERSION = 1

export const gameClockKey = Symbol('gameClock')
export const connectionKey = Symbol('connection')
export const privateGameKey = Symbol('privateGame')

export function useGame(role) {
  const state = shallowRef(null)
  const session = shallowRef(null)
  const personal = shallowRef(null)
  let privateReading = false, privatePoll
  const remaining = ref(0)
  let offset = null, offsetRoom = null, syncRunning = false, syncTimer
  const online = ref(false)
  const error = ref('')
  const pending = ref(false)
  const key = 'party-session:' + role
  const storage = () => role === 'host' ? sessionStorage : localStorage
  let lastSnapshotAt = -Infinity
  let latest = null
  const retiredRooms = new Set()
  let anchor = { remaining: 0, at: 0, running: false }
  let socket, retry, poll, heartbeat, clock, watchdog
  let reconnectDelay = 1000
  let socketOpenedAt = 0
  let stopped = false, reading = false, epoch = 0, heartbeatPending = false

  function save(value) {
    session.value = value
    try {
      if (value) storage().setItem(key, JSON.stringify(value))
      else storage().removeItem(key)
    } catch {}
  }

  if (role !== 'tv') {
    try {
      if (role === 'host') localStorage.removeItem(key)
      session.value = JSON.parse(storage().getItem(key) || 'null')
    } catch {}
    const parts = location.hash.slice(1).split(':')
    if (role === 'host' && parts.length === 2) {
      save({ id: parts[0], token: parts[1] })
      history.replaceState(null, '', location.pathname)
    }
  }

  const me = computed(() => state.value?.players.find(player => player.id === session.value?.id))

  async function synchronizeClock() {
    if(stopped||syncRunning)return
    syncRunning=true
    const samples=[]
    let room=null
    try {
      for(let index=0;index<4&&!stopped;index++){
        const start=performance.now()
        const response=await request('/api/clock')
        const end=performance.now()
        if(typeof response.roomId!=='string')break
        if(room!==response.roomId){samples.length=0;room=response.roomId}
        samples.push(clockSample(start,end,response.serverNow))
      }
      const best=bestClockSample(samples)
      if(!stopped&&best&&(!latest||room===latest.roomId)){
        offset=best.offset
        offsetRoom=room
      }
    } catch {} finally {syncRunning=false}
  }

  function updateClock() {
    const value = Math.ceil(remainingAt(anchor, performance.now()) / 100) * 100
    if (remaining.value !== value) remaining.value = value
  }

  function apply(value) {
    if (value?.protocolVersion !== PROTOCOL_VERSION) {
      error.value = 'Несовместимая версия протокола. Обновите страницу.'
      return
    }
    if (stopped || retiredRooms.has(value?.roomId) || !acceptState(latest, value)) return
    if (latest && latest.roomId !== value.roomId) {
      retiredRooms.add(latest.roomId)
      epoch++
      offset = null
      offsetRoom = null
      personal.value = null
      synchronizeClock()
    }
    const now = performance.now()
    const sameRound = latest && latest.roomId === value.roomId && latest.gameId === value.gameId &&
      latest.phase === value.phase && latest.party?.stage === value.party?.stage && latest.round === value.round && latest.paused === value.paused
    const latency = offsetRoom===value.roomId && Number.isFinite(offset) && Number.isFinite(value.serverNow) ? Math.max(0,now+offset-value.serverNow) : 0
    const reported = Math.max(0, Number(value.remaining) || 0)
    const running = !value.paused && (value.party?.timed || value.phase === 'COUNTDOWN')
    // Suppress tiny backwards timer jumps due to network latency.
    const predicted = remainingAt(anchor, now)
    const adjusted = running ? Math.max(0,reported-latency) : reported
    if (running && !anchor.running) synchronizeClock()
    const corrected = sameRound && running && Math.abs(adjusted - predicted) < 350
      ? Math.min(adjusted, predicted) : adjusted
    anchor = { remaining: corrected, at: now, running }
    latest = value
    lastSnapshotAt = Date.now()
    online.value = true
    state.value = mergePresentation(state.value, value)
    updateClock()
    if (session.value && !value.players.some(player => player.id === session.value.id)) save(null)
  }

  async function request(path, body) {
    const controller = typeof AbortController === 'function' ? new AbortController() : null
    let timeout
    const deadline = new Promise((resolve, reject) => {
      timeout = setTimeout(() => {
        if (controller) controller.abort()
        const failure = new Error('Нет ответа от сервера')
        failure.name = 'AbortError'
        reject(failure)
      }, 5000)
    })
    try {
      const response = await Promise.race([fetch(path, {
        method: body ? 'POST' : 'GET', cache: 'no-store', signal: controller ? controller.signal : undefined,
        headers: body ? { 'Content-Type': 'application/json; charset=utf-8' } : {},
        body: body ? JSON.stringify({ ...body, protocolVersion: PROTOCOL_VERSION }) : undefined
      }), deadline])
      const data = await Promise.race([response.json(), deadline])
      if (data.protocolVersion !== PROTOCOL_VERSION) throw Object.assign(new Error('Несовместимая версия протокола. Обновите страницу.'), { code: 'PROTOCOL_MISMATCH' })
      if (!response.ok) {
        const failure = new Error(data.error || 'Ошибка сервера')
        failure.code = data.errorCode || 'UNKNOWN_ERROR'
        failure.status = response.status
        throw failure
      }
      return data
    } finally { clearTimeout(timeout) }
  }

  const privateScope = computed(() => privateKey(state.value, session.value?.id))
  function applyPersonal(result) {
    const current = state.value, scope = privateScope.value
    if (stopped || !result || !scope || result.roomId !== current?.roomId || result.gameId !== current.gameId ||
        result.round !== current.round || result.stage !== current.party?.stage ||
        (current.party?.privateVersion != null && result.privateVersion !== current.party.privateVersion)) return
    const previous = personal.value
    if (previous?.scope === scope && Number.isFinite(previous.privateSequence) && Number.isFinite(result.privateSequence) && previous.privateSequence > result.privateSequence) return
    if (previous?.scope === scope && JSON.stringify(previous) === JSON.stringify({...result,scope})) return
    personal.value = { ...result, scope }
  }
  async function refreshPrivate() {
    const current = state.value, identity = session.value, scope = privateScope.value
    if (stopped || privateReading || !scope || !identity || role === 'tv' || !current?.party ||
        !gameUi(current.mode).privatePolling(current) ||
        (gameUi(current.mode).privateOnce(current) && personal.value?.scope === scope)) return
    privateReading = true
    try {
      const result = await request('/api/command', { action:'private', ...identity })
      if (scope === privateScope.value) applyPersonal(result)
    } catch {} finally { privateReading = false }
  }
  watch(privateScope, scope => { if (personal.value?.scope !== scope) personal.value = null; refreshPrivate() })

  async function refresh() {
    if (reading || stopped) return
    reading = true
    const generation = epoch
    try {
      const value = await request('/api/state')
      if (generation === epoch) apply(value)
    } catch (failure) {
      if (!stopped && failure.code === 'PROTOCOL_MISMATCH') error.value = failure.message
    } finally { reading = false }
  }

  async function command(action, fields = {}, silent = false) {
    if (stopped || (!silent && pending.value) || (silent && heartbeatPending)) return
    if (silent) heartbeatPending = true
    else { pending.value = true; error.value = '' }
    const generation = epoch
    const identity = session.value
    const roomId = latest?.roomId
    try {
      const bytes = new Uint8Array(16)
      window.crypto.getRandomValues(bytes)
      const commandId = Array.from(bytes, byte => byte.toString(16).padStart(2, '0')).join('')
      const payload = { ...fields, action, ...(identity || {}), commandId }
      let result
      try {
        result = await request('/api/command', payload)
      } catch (failure) {
        if (stopped || generation !== epoch || roomId == null ||
            (failure.name !== 'AbortError' && !(failure instanceof TypeError))) throw failure
        const current = await request('/api/clock')
        if (stopped || generation !== epoch || current.roomId !== roomId) throw failure
        result = await request('/api/command', payload)
      }
      if (stopped || generation !== epoch) return
      if (action === 'join') save({ id: result.id, token: result.token })
      if (action === 'leave') save(null)
      if (result.state) apply(result.state)
      if (result.personal) applyPersonal(result.personal)
      else if (gameUi(state.value?.mode).refreshAfterCommand?.(action)) refreshPrivate()
      return result
    } catch (failure) {
      if (!silent && !stopped) error.value = failure.name === 'AbortError' ? 'Нет ответа от сервера' : failure.message
    } finally {
      if (silent) heartbeatPending = false
      else pending.value = false
    }
  }

  async function importGamePackage(file) {
    if (stopped || pending.value || role !== 'host' || !session.value || state.value?.phase !== 'LOBBY') {
      return { ok:false, error:'Импорт доступен администратору в лобби.' }
    }
    pending.value = true
    error.value = ''
    const generation = epoch
    const identity = session.value
    const mode = state.value.mode
    const controller = typeof AbortController === 'function' ? new AbortController() : null
    let timeout
    const deadline = new Promise((resolve,reject) => {
      timeout = setTimeout(() => {
        controller?.abort()
        reject(new Error('Превышено время загрузки пакета. Проверьте соединение.'))
      }, 600000)
    })
    try {
      const response = await Promise.race([fetch('/api/game-package', {
        method: 'POST', cache: 'no-store', signal:controller?.signal,
        headers: {
          'Content-Type': 'application/octet-stream',
          'X-Party-Id': identity.id,
          'X-Party-Token': identity.token,
          'X-Party-Mode': mode
        },
        body: file
      }), deadline])
      const data = await Promise.race([response.json(), deadline])
      if (stopped || generation !== epoch) return {ok:false,error:'Игровая комната изменилась.'}
      if (!response.ok || data.protocolVersion !== PROTOCOL_VERSION || !data.ok) throw new Error(data.error || 'Не удалось импортировать пакет')
      if (data.state) apply(data.state)
      return data
    } catch (failure) {
      return {ok:false,error:failure.message || 'Не удалось импортировать пакет.'}
    } finally { clearTimeout(timeout); pending.value = false }
  }

  function scheduleReconnect() {
    if (stopped) return
    clearTimeout(retry)
    const delay = reconnectDelay + Math.random() * 500
    reconnectDelay = Math.min(reconnectDelay * 2, 15000)
    retry = setTimeout(connect, delay)
  }

  function connect() {
    if (stopped || !window.WebSocket || socket?.readyState === 0 || socket?.readyState === 1) return
    try {
      const connection = new WebSocket('ws://' + location.hostname + ':8081')
      socket = connection
      socketOpenedAt = Date.now()
      connection.onopen = () => {
        if (stopped || socket !== connection) return
        if (session.value) command('reconnect', {}, true)
      }
      connection.onmessage = event => {
        if (stopped || socket !== connection) return
        try {
          const value = JSON.parse(event.data)
          if (value?.type === 'state') reconnectDelay = 1000
          apply(value)
        } catch {}
      }
      connection.onerror = () => connection.close()
      connection.onclose = () => {
        if (!stopped && socket === connection) {
          refresh()
          scheduleReconnect()
        }
      }
    } catch { scheduleReconnect() }
  }

  function recoverConnection() {
    if (stopped) return
    reconnectDelay = 1000
    clearTimeout(retry)
    if (socket && socket.readyState < 2) socket.close()
    else connect()
    refresh()
    if (session.value) command('reconnect', {}, true)
  }

  function resumeVisible() {
    if (document.visibilityState === 'visible') {
      recoverConnection()
      synchronizeClock()
    }
  }

  onMounted(() => {
    window.addEventListener('online', recoverConnection)
    document.addEventListener('visibilitychange', resumeVisible)
    refresh()
    synchronizeClock()
    syncTimer=setInterval(() => {
      if (document.visibilityState !== 'hidden' && anchor.running && online.value) synchronizeClock()
    },15000)
    connect()
    clock = setInterval(() => { if (anchor.running && document.visibilityState !== 'hidden') updateClock() }, 100)
    watchdog = setInterval(() => {
      // A short socket reconnect must not toggle the entire UI.
      online.value = Date.now() - lastSnapshotAt < 6500
      if (socket && (socket.readyState === 0 || socket.readyState === 1) && Date.now() - Math.max(lastSnapshotAt, socketOpenedAt) > 10000) socket.close()
    }, 500)
    poll = setInterval(() => {
      if (socket?.readyState !== 1 || Date.now() - lastSnapshotAt > 3000) refresh()
    }, 1500)
    privatePoll = setInterval(refreshPrivate, 1000)
    heartbeat = setInterval(() => { if (session.value) command('reconnect', {}, true) }, 8000)
  })
  onUnmounted(() => {
    stopped = true
    window.removeEventListener('online', recoverConnection)
    document.removeEventListener('visibilitychange', resumeVisible)
    clearTimeout(retry)
    clearInterval(syncTimer)
    clearInterval(poll)
    clearInterval(heartbeat)
    clearInterval(privatePoll)
    clearInterval(clock)
    clearInterval(watchdog)
    socket?.close()
  })
  return { state, session, me, online, remaining, error, pending, command, personal, importGamePackage }
}

