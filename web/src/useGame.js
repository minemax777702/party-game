import { computed, onMounted, onUnmounted, ref, shallowRef, watch } from 'vue'
import { acceptState, mergePresentation, remainingAt } from './state.js'
import { privateKey } from './games.js'
import { clockSample, bestClockSample, signalVisible } from './clockSync.js'

export const gameClockKey = Symbol('gameClock')
export const connectionKey = Symbol('connection')
export const privateGameKey = Symbol('privateGame')
export const reactionSignalKey = Symbol('reactionSignal')

export function useGame(role) {
  const state = shallowRef(null)
  const session = shallowRef(null)
  const personal = shallowRef(null)
  let privateReading = false, privatePoll
  const remaining = ref(0)
  const reactionSignal = ref(false)
  let offset = null, offsetRoom = null, syncRunning = false, syncTimer, signalTimer
  const online = ref(false)
  const error = ref('')
  const pending = ref(false)
  const key = 'party-session:' + role
  let lastSnapshotAt = -Infinity
  let latest = null
  let anchor = { remaining: 0, at: 0, running: false }
  let socket, retry, poll, heartbeat, clock, watchdog
  let stopped = false, reading = false, epoch = 0, heartbeatPending = false

  function save(value) {
    session.value = value
    try {
      if (value) localStorage.setItem(key, JSON.stringify(value))
      else localStorage.removeItem(key)
    } catch {}
  }

  if (role !== 'tv') {
    try { session.value = JSON.parse(localStorage.getItem(key) || 'null') } catch {}
    const parts = location.hash.slice(1).split(':')
    if (role === 'host' && parts.length === 2) {
      save({ id: parts[0], token: parts[1] })
      history.replaceState(null, '', location.pathname)
    }
  }

  const me = computed(() => state.value?.players.find(player => player.id === session.value?.id))

  function updateSignal() {
    clearTimeout(signalTimer)
    const snapshot = latest
    const reaction = snapshot?.mode === 'REACTION' ? snapshot.party : null
    const currentOffset = offsetRoom === snapshot?.roomId ? offset : null
    const now = performance.now()
    const visible = reaction ? signalVisible(reaction.stage,reaction.signalAt,currentOffset,now) : false
    if(reactionSignal.value !== visible) reactionSignal.value = visible
    if(reaction?.stage === 'WAIT' && !visible && Number.isFinite(reaction.signalAt) && Number.isFinite(currentOffset)) {
      signalTimer = setTimeout(updateSignal, Math.max(1, reaction.signalAt-currentOffset-now))
    }
  }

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
        updateSignal()
      }
    } catch {} finally {syncRunning=false}
  }

  function updateClock() {
    const value = Math.ceil(remainingAt(anchor, performance.now()) / 100) * 100
    if (remaining.value !== value) remaining.value = value
  }

  function apply(value) {
    if (stopped || !acceptState(latest, value)) return
    if (latest && latest.roomId !== value.roomId) { epoch++; offset=null; offsetRoom=null; synchronizeClock() }
    const now = performance.now()
    const sameRound = latest && latest.roomId === value.roomId && latest.gameId === value.gameId &&
      latest.phase === value.phase && latest.party?.stage === value.party?.stage && latest.round === value.round && latest.paused === value.paused
    const latency = offsetRoom===value.roomId && Number.isFinite(offset) && Number.isFinite(value.serverNow) ? Math.max(0,now+offset-value.serverNow) : 0
    const reported = Math.max(0, Number(value.remaining) || 0)
    const running = !value.paused && (value.party ? value.party.timed : (value.phase === 'COUNTDOWN' || value.phase === 'QUESTION' || (value.phase === 'REVEAL' && value.settings?.automatic)))
    // Suppress tiny backwards timer jumps due to network latency.
    const predicted = remainingAt(anchor, now)
    const adjusted = running ? Math.max(0,reported-latency) : reported
    const corrected = sameRound && running && Math.abs(adjusted - predicted) < 350
      ? Math.min(adjusted, predicted) : adjusted
    anchor = { remaining: corrected, at: now, running }
    latest = value
    lastSnapshotAt = Date.now()
    online.value = true
    state.value = mergePresentation(state.value, value)
    updateClock()
    updateSignal()
    if (session.value && !value.players.some(player => player.id === session.value.id)) save(null)
  }

  async function request(path, body) {
    const controller = new AbortController()
    const timeout = setTimeout(() => controller.abort(), 5000)
    try {
      const response = await fetch(path, {
        method: body ? 'POST' : 'GET', cache: 'no-store', signal: controller.signal,
        headers: body ? { 'Content-Type': 'application/json; charset=utf-8' } : {},
        body: body ? JSON.stringify(body) : undefined
      })
      const data = await response.json()
      if (!response.ok) throw new Error(data.error || 'Ошибка сервера')
      return data
    } finally { clearTimeout(timeout) }
  }

  const privateScope = computed(() => privateKey(state.value, session.value?.id))
  function applyPersonal(result) {
    const current = state.value, scope = privateScope.value
    if (stopped || !result || !scope || result.roomId !== current?.roomId || result.gameId !== current.gameId ||
        result.round !== current.round || result.stage !== current.party?.stage) return
    const previous = personal.value
    if (previous?.scope === scope && Number.isFinite(previous.privateSequence) && Number.isFinite(result.privateSequence) && previous.privateSequence > result.privateSequence) return
    if (previous?.scope === scope && JSON.stringify(previous) === JSON.stringify({...result,scope})) return
    personal.value = { ...result, scope }
  }
  async function refreshPrivate() {
    const current = state.value, identity = session.value, scope = privateScope.value
    if (stopped || privateReading || !scope || !identity || role === 'tv' || !current?.party ||
        !(current.mode==='BATTLESHIP' || ['DISCUSS','VOTE','WORDS','WORD_REVIEW'].includes(current.party.stage) || (current.mode==='WORD_DUEL' && current.party.stage==='REVEAL')) ||
        (current.mode!=='BATTLESHIP' && !['WORDS','WORD_REVIEW'].includes(current.party.stage) && personal.value?.scope === scope)) return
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
    } catch {} finally { reading = false }
  }

  async function command(action, fields = {}, silent = false) {
    if (stopped || (!silent && pending.value) || (silent && heartbeatPending)) return
    if (silent) heartbeatPending = true
    else { pending.value = true; error.value = '' }
    const generation = epoch
    const identity = session.value
    try {
      const result = await request('/api/command', { ...fields, action, ...(identity || {}) })
      if (stopped || generation !== epoch) return
      if (action === 'join') save({ id: result.id, token: result.token })
      if (action === 'leave') save(null)
      if (result.state) apply(result.state)
      if (result.personal) applyPersonal(result.personal)
      else if (action === 'word') refreshPrivate()
      return result
    } catch (failure) {
      if (!silent && !stopped) error.value = failure.name === 'AbortError' ? 'Нет ответа от сервера' : failure.message
    } finally {
      if (silent) heartbeatPending = false
      else pending.value = false
    }
  }

  function connect() {
    if (stopped || !window.WebSocket) return
    try {
      const connection = new WebSocket('ws://' + location.hostname + ':8081')
      socket = connection
      connection.onopen = () => { if (!stopped && session.value) command('reconnect', {}, true) }
      connection.onmessage = event => {
        if (stopped || socket !== connection) return
        try { apply(JSON.parse(event.data)) } catch {}
      }
      connection.onerror = () => connection.close()
      connection.onclose = () => {
        if (!stopped && socket === connection) {
          refresh()
          retry = setTimeout(connect, 2000)
        }
      }
    } catch { retry = setTimeout(connect, 2000) }
  }

  onMounted(() => {
    refresh()
    synchronizeClock()
    syncTimer=setInterval(synchronizeClock,15000)
    connect()
    clock = setInterval(updateClock, 100)
    watchdog = setInterval(() => {
      // A short socket reconnect must not toggle the entire UI.
      online.value = Date.now() - lastSnapshotAt < 6500
    }, 500)
    poll = setInterval(() => {
      if (socket?.readyState !== 1 || Date.now() - lastSnapshotAt > 3000) refresh()
    }, 1500)
    privatePoll = setInterval(refreshPrivate, 1000)
    heartbeat = setInterval(() => { if (session.value) command('reconnect', {}, true) }, 8000)
  })
  onUnmounted(() => {
    stopped = true
    clearTimeout(retry)
    clearTimeout(signalTimer)
    clearInterval(syncTimer)
    clearInterval(poll)
    clearInterval(heartbeat)
    clearInterval(privatePoll)
    clearInterval(clock)
    clearInterval(watchdog)
    socket?.close()
  })
  return { state, session, me, online, remaining, error, pending, command, personal, reactionSignal }
}
