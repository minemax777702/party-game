// Original synthesized effects. No external samples or network requests.
export const fleetEffectNames = ['shot','miss','hit','sunk','ready','start','victory']
const durations = {shot:.38,miss:.48,hit:.56,sunk:1.15,ready:.24,start:.65,victory:1.55}
export function renderFleetEffect(name, sampleRate = 22050) {
  if (!fleetEffectNames.includes(name)) throw new Error('Unknown fleet effect')
  const duration = durations[name]
  const samples = new Float32Array(Math.ceil(duration * sampleRate))
  let seed = 93751, low = 0, slow = 0
  const tau = 2 * Math.PI
  for (let i=0;i<samples.length;i++) {
    const t=i/sampleRate
    seed=(Math.imul(seed,1664525)+1013904223)>>>0
    const noise=seed/2147483648-1
    low+=.18*(noise-low)
    slow+=.025*(noise-slow)
    const pulse=(hz,fall)=>Math.sin(tau*(hz*t+fall*t*t/2))
    const decay=(speed)=>Math.exp(-speed*t)
    let value=0
    if(name==='shot') value=(.55*low+.27*noise+.45*pulse(112,-140))*decay(10)+.18*slow*decay(4)
    if(name==='miss') value=(.54*low+.23*noise)*decay(5)*(.6+.4*Math.sin(tau*19*t)**2)+.18*pulse(280,-360)*decay(9)
    if(name==='hit') value=(.54*low+.27*noise+.55*pulse(86,-65))*decay(7)+.22*Math.sin(tau*310*t)*decay(15)
    if(name==='sunk') value=(.7*slow+.45*low+.55*pulse(65,-25))*decay(3.2)+.18*Math.sin(tau*22*t)*low*decay(2)
    if(['ready','start','victory'].includes(name)){
      const notes=name==='ready'?[659,880]:name==='start'?[392,523,659]:[392,523,659,784,1047]
      const spacing=name==='ready'?.09:name==='start'?.15:.19
      const length=name==='victory'?.72:.25
      for(let j=0;j<notes.length;j++){
        const age=t-j*spacing
        if(age<0||age>=length)continue
        const env=Math.min(1,age/.012,(length-age)/.07)*Math.exp(-age*3)
        value+=(Math.sin(tau*notes[j]*age)+.16*Math.sin(tau*notes[j]*2*age))*.22*env
      }
    }
    const edge=Math.max(0,Math.min(1,t/.004,(duration-t)/.035))
    samples[i]=Math.max(-.95,Math.min(.95,value*edge))
  }
  samples[0]=0
  samples[samples.length-1]=0
  return samples
}

function fleetSnapshot(state) {
  if(state?.mode!=='BATTLESHIP'||!state.party)return null
  const party=state.party
  const target=party.lastTarget
  const cell=party.lastShot
  const mark=Number.isInteger(cell)&&target ? party.fleets?.[target]?.[cell] : null
  return {
    match:state.roomId+':'+state.gameId,
    stage:party.stage,
    shot:['hit','miss','sunk'].includes(mark)?{key:target+':'+cell,mark}:null,
    ready:state.players?.filter(player=>player.participating&&player.answered).length||0
  }
}

// Compare accepted state snapshots, not DOM renders or heartbeat counts.
export function fleetCues(previous,current) {
  const before=fleetSnapshot(previous),after=fleetSnapshot(current)
  if(!before||!after||before.match!==after.match)return []
  const cues=[]
  if(after.stage==='FLEET_SETUP'&&after.ready>before.ready)cues.push({name:'ready',delay:0})
  if(before.stage==='FLEET_SETUP'&&after.stage==='FLEET_FIRE')cues.push({name:'start',delay:0})
  const newShot=after.shot&&after.shot.key!==before.shot?.key
  if(newShot)cues.push({name:'shot',delay:0},{name:after.shot.mark,delay:.27})
  if(after.stage==='RESULTS'&&before.stage!=='RESULTS')cues.push({name:'victory',delay:newShot?1.45:0})
  return cues
}
