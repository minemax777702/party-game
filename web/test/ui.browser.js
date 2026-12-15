import { chromium } from 'playwright'
import assert from 'node:assert/strict'
import { createServer } from 'node:http'
import { readFile, mkdir } from 'node:fs/promises'
import { join, extname, resolve } from 'node:path'

const dist=resolve('dist')
const output=resolve('test-output')
await mkdir(output,{recursive:true})
const mime={'.html':'text/html; charset=utf-8','.js':'application/javascript','.css':'text/css','.wav':'audio/wav'}
const qr='<svg xmlns="http://www.w3.org/2000/svg" width="188" height="188" viewBox="0 0 188 188"><rect width="188" height="188" fill="white"/><g fill="#111"><path d="M12 12h48v48H12zM128 12h48v48h-48zM12 128h48v48H12zM72 72h24v24H72zM108 108h24v24h-24zM144 84h32v24h-32zM80 144h28v32H80z"/><path fill="white" d="M20 20h32v32H20zM136 20h32v32h-32zM20 136h32v32H20z"/></g></svg>'
const server=createServer(async(req,res)=>{
  const path=new URL(req.url,'http://localhost').pathname
  if(path==='/qr'){res.writeHead(200,{'Content-Type':'image/svg+xml'});res.end(qr);return}
  try {
    const file=join(dist,['/','/tv','/play','/host'].includes(path)?'index.html':path.replace(/^\//,''))
    const contents=await readFile(file)
    res.writeHead(200,{'Content-Type':mime[extname(file)]||'application/octet-stream'})
    res.end(contents)
  } catch {res.writeHead(404);res.end()}
})
await new Promise(resolve=>server.listen(0,'127.0.0.1',resolve))
const origin='http://127.0.0.1:'+server.address().port
const names=['Александр Александрович','Екатерина','Константин','Анастасия','Владимир','Станислав','Елизавета','Максим']
const basePlayers=names.map((name,index)=>({
  id:'p'+index,name,host:index===0,connected:index!==6,avatar:index,participating:true,
  score:1000-index*100,answered:index%2===0,correctCount:8-index,bestStreak:3,fastest:750+index*100,
  result:index>=6?null:{correct:index%2===0,option:index%4,points:index%2===0?100:0,millis:1500}
}))
const settings={rounds:15,seconds:20,category:'all',difficulty:'mixed',speedBonus:true,streakBonus:true,automatic:true}
const categories={all:'Все категории',science:'Наука'}
const counts={all:{mixed:520,easy:100,medium:200,hard:150},science:{mixed:56,easy:10,medium:20,hard:26}}
let seq=0
function snapshot(phase,overrides={}){
  return {
    type:'state',roomId:'room',gameId:'match',sequence:++seq,phase,round:phase==='LOBBY'?0:4,total:15,paused:false,
    remaining:phase==='COUNTDOWN'?3000:phase==='REVEAL'?7000:13000,settings,categories,counts,
    category:'science',question:'Какой из перечисленных химических элементов используется в производстве жаропрочных сплавов?',
    options:['Вольфрам','Молибден','Углерод','Железо'],correct:phase==='REVEAL'?0:null,
    explanation:phase==='REVEAL'?'Вольфрам обладает очень высокой температурой плавления и используется для создания жаропрочных сплавов.':null,
    players:basePlayers.map(p=>({...p,score:phase==='QUESTION'?null:p.score,answered:phase==='LOBBY'?false:p.answered,result:phase==='REVEAL'?p.result:null})),
    code:'4827',joinUrl:origin+'/play',locked:false,musicEnabled:true,musicVolume:35,history:[],...overrides
  }
}
let browser
try {
  browser=await chromium.launch({headless:true})
  async function createPage(viewport,path,initial,identity){
    const context=await browser.newContext({viewport})
    const page=await context.newPage()
    const errors=[]
    page.on('pageerror',error=>errors.push(error.message))
    let state=initial, socket
    if(identity) await page.addInitScript(({role,id})=>localStorage.setItem('party-session:'+role,JSON.stringify({id,token:'test'})),identity)
    await page.route('**/api/state',route=>route.fulfill({json:state}))
    await page.route('**/api/command',route=>route.fulfill({json:{ok:true,state}}))
    await page.routeWebSocket(/:8081\/?$/, ws=>{socket=ws;ws.send(JSON.stringify(state))})
    await page.goto(origin+path)
    await page.locator('.panel').first().waitFor()
    await page.waitForFunction(()=>document.querySelector('.connection.connected')!==null)
    return {
      page,context,errors,
      async push(next){state=next;if(socket)socket.send(JSON.stringify(next));else await page.waitForTimeout(1700)},
      async close(){assert.deepEqual(errors,[]);await context.close()}
    }
  }
  async function noHorizontalOverflow(page){
    const result=await page.evaluate(()=>({width:innerWidth,scroll:document.documentElement.scrollWidth}))
    assert.ok(result.scroll<=result.width+1,JSON.stringify(result))
  }
  async function tvFits(page,phase,viewport){
    const result=await page.evaluate(()=>{
      const stage=document.querySelector('.television')
      const box=stage.getBoundingClientRect()
      const panels=[...document.querySelectorAll('.tv-layout>.panel')]
      const overflow=panels.filter(p=>p.scrollHeight>p.clientHeight+2||p.scrollWidth>p.clientWidth+2).map(p=>({class:p.className,height:p.clientHeight,scroll:p.scrollHeight,width:p.clientWidth,scrollWidth:p.scrollWidth}))
      const outside=[...document.querySelectorAll('.tv-layout .player,.tv-layout .answer,.tv-layout .qr,.tv-layout .podium-step,.tv-layout .question-feedback')].filter(el=>{const r=el.getBoundingClientRect();return r.left<box.left-1||r.top<box.top-1||r.right>box.right+1||r.bottom>box.bottom+1}).map(el=>el.className)
      const question=document.querySelector('.question-text'),answers=document.querySelector('.answers')
      return {bounds:{left:box.left,top:box.top,right:box.right,bottom:box.bottom},w:innerWidth,h:innerHeight,
        docWidth:document.documentElement.scrollWidth,docHeight:document.documentElement.scrollHeight,
        overflow,outside,questionOverlap:!!(question&&answers&&question.getBoundingClientRect().bottom>answers.getBoundingClientRect().top+1)}
    })
    assert.ok(result.bounds.left>=-1&&result.bounds.top>=-1&&result.bounds.right<=result.w+1&&result.bounds.bottom<=result.h+1,JSON.stringify(result))
    assert.ok(result.docWidth<=result.w+1&&result.docHeight<=result.h+1,JSON.stringify(result))
    assert.deepEqual(result.overflow,[],phase+' '+JSON.stringify(viewport)+' '+JSON.stringify(result.overflow))
    assert.deepEqual(result.outside,[],phase+' '+JSON.stringify(viewport))
    assert.equal(result.questionOverlap,false)
  }
  for(const viewport of [{width:960,height:540},{width:1280,height:720},{width:1920,height:1080},{width:3840,height:2160},{width:1280,height:640}]){
    const tv=await createPage(viewport,'/tv',snapshot('LOBBY'))
    for(const phase of ['LOBBY','COUNTDOWN','QUESTION','REVEAL','RESULTS']){
      await tv.push(snapshot(phase))
      await tv.page.waitForFunction(phase=>{
        if(phase==='LOBBY')return !!document.querySelector('.tv-welcome')
        if(phase==='COUNTDOWN')return !!document.querySelector('.countdown-panel')
        if(phase==='RESULTS')return !!document.querySelector('.podium-panel')
        if(phase==='REVEAL')return !!document.querySelector('.answer.correct')
        return !!document.querySelector('.question-panel')&&!document.querySelector('.answer.correct')
      },phase)
      await tvFits(tv.page,phase,viewport)
      if(phase==='LOBBY') assert.equal(await tv.page.locator('.qr img').evaluate(el=>el.clientWidth),280)
      if(phase==='QUESTION') assert.equal(await tv.page.locator('.outcome-icon').count(),0)
      if(phase==='REVEAL') {
        assert.equal(await tv.page.locator('.player.outcome-correct').count(),3)
        assert.equal(await tv.page.locator('.player.outcome-incorrect').count(),3)
        assert.equal(await tv.page.locator('.player.outcome-missed').count(),2)
      }
      if(viewport.width===1280&&viewport.height===720)await tv.page.screenshot({path:join(output,'tv-'+phase.toLowerCase()+'.png')})
    }
    await tv.push(snapshot('QUESTION'))
    await tv.page.locator('.question-panel').waitFor()
    await tv.page.evaluate(()=>{window.savedNodes=[document.querySelector('.question-panel'),document.querySelector('.answer'),document.querySelector('.player'),document.querySelector('.tv-roster')];window.savedBox=document.querySelector('.answers').getBoundingClientRect().toJSON()})
    for(let i=0;i<5;i++){
      await tv.push(snapshot('QUESTION',{remaining:12000-i*500}))
      await tv.page.waitForTimeout(150)
    }
    assert.equal(await tv.page.evaluate(()=>window.savedNodes.every((node,index)=>node===[document.querySelector('.question-panel'),document.querySelector('.answer'),document.querySelector('.player'),document.querySelector('.tv-roster')][index])),true)
    assert.equal(await tv.page.evaluate(()=>{const now=document.querySelector('.answers').getBoundingClientRect();return Math.abs(now.y-window.savedBox.y)<1&&Math.abs(now.height-window.savedBox.height)<1}),true)
    await tv.close()
  }
  for(const viewport of [{width:320,height:640},{width:390,height:844},{width:430,height:932}]){
    const client=await createPage(viewport,'/play?code=4827',snapshot('LOBBY'))
    await client.page.getByPlaceholder('Например, Алексей').fill('Иван')
    assert.equal(await client.page.getByPlaceholder('0000').inputValue(),'4827')
    await client.page.getByRole('button',{name:'Аватар 4'}).click()
    await client.push(snapshot('LOBBY',{remaining:0}))
    await client.page.waitForTimeout(200)
    assert.equal(await client.page.getByPlaceholder('Например, Алексей').inputValue(),'Иван')
    assert.equal(await client.page.getByPlaceholder('0000').inputValue(),'4827')
    assert.equal(await client.page.getByRole('button',{name:'Аватар 4'}).getAttribute('aria-pressed'),'true')
    assert.ok(await client.page.getByRole('button',{name:'Подключиться'}).evaluate(el=>el.getBoundingClientRect().height>=48&&getComputedStyle(el).backgroundColor!=='rgba(0, 0, 0, 0)'))
    await noHorizontalOverflow(client.page)
    if(viewport.width===390)await client.page.screenshot({path:join(output,'mobile-join.png')})
    await client.close()

    const host=await createPage(viewport,'/host',snapshot('LOBBY'),{role:'host',id:'p0'})
    await host.page.getByRole('button',{name:'Настройки',exact:true}).click()
    await host.page.getByRole('dialog',{name:'Настройки игры'}).waitFor()
    await host.page.getByLabel('Время ответа').selectOption('30')
    await host.push(snapshot('LOBBY',{remaining:0}))
    await host.page.waitForTimeout(150)
    assert.equal(await host.page.getByLabel('Время ответа').inputValue(),'30')
    await host.page.getByRole('button',{name:'Закрыть',exact:true}).click()
    await noHorizontalOverflow(host.page)
    if(viewport.width===390)await host.page.screenshot({path:join(output,'mobile-admin.png'),fullPage:true})
    await host.push(snapshot('QUESTION',{players:basePlayers.map(p=>({...p,answered:false,score:null}))}))
    await host.page.locator('.question-panel').waitFor()
    await noHorizontalOverflow(host.page)
    assert.equal(await host.page.locator('button.answer').count(),4)
    await host.page.locator('button.answer').nth(1).click()
    await host.push(snapshot('QUESTION',{players:basePlayers.map((p,index)=>({...p,answered:index===0,score:null,result:null}))}))
    await host.page.locator('button.answer.selected').waitFor()
    assert.equal(await host.page.locator('button.answer.selected').evaluate(el=>getComputedStyle(el).backgroundColor),'rgb(36, 58, 88)')
    assert.equal(await host.page.locator('.question-feedback.waiting').count(),1)
    assert.equal(await host.page.locator('.answer.correct,.answer.incorrect').count(),0)
    await host.push(snapshot('REVEAL',{players:basePlayers.map((p,index)=>({...p,result:index===0?{correct:false,option:1,points:0,millis:1500}:p.result}))}))
    await host.page.locator('.answer.incorrect').waitFor()
    assert.equal(await host.page.locator('.answer.correct').evaluate(el=>getComputedStyle(el).backgroundColor),'rgb(43, 60, 42)')
    assert.equal(await host.page.locator('.answer.incorrect').evaluate(el=>getComputedStyle(el).backgroundColor),'rgb(62, 45, 49)')
    assert.equal(await host.page.locator('.answer.selected,.question-feedback.waiting').count(),0)
    const end=host.page.getByRole('button',{name:'Завершить игру',exact:true})
    assert.equal(await end.locator('svg path').count(),2)
    await end.click()
    await host.page.getByRole('dialog',{name:'Завершить игру?'}).waitFor()
    await host.page.getByRole('button',{name:'Отмена',exact:true}).click()
    if(viewport.width===390)await host.page.screenshot({path:join(output,'mobile-question.png')})
    await host.close()
  }
  const partyPlayers=basePlayers.map(p=>({...p,answered:false,partyResult:{points:100,message:'Голос учтён'}}))
  const partyState=(mode,stage,overrides={})=>snapshot(stage==='REVEAL'?'REVEAL':'QUESTION',{
    mode,players:partyPlayers,party:{stage,prompt:mode==='REACTION'?'Ждите сигнала':'Самый странный подарок на день рождения',timed:!['WAIT','REVEAL'].includes(stage),summary:stage==='REVEAL'?'Результаты голосования':'',choices:['VOTE','REVEAL'].includes(stage)?Array.from({length:mode==='BLUFF'?9:8},(_,i)=>({id:'c'+i,text:'Вариант '+i+' — '.padEnd(10)+'Длинный ответ игрока для проверки отображения',...(stage==='REVEAL'?{author:'Александр Александрович',truth:i===0,votes:2}:{})})):[]},...overrides
  })
  const partyTv=await createPage({width:1280,height:720},'/tv',partyState('REACTION','WAIT'))
  for(const [mode,stages] of [['REACTION',['WAIT','SIGNAL','REVEAL']],['BLUFF',['WRITE','VOTE','REVEAL']],['FUNNY',['WRITE','VOTE','REVEAL']],['SPY',['DISCUSS','VOTE','REVEAL']]]){
    for(const stage of stages){
      await partyTv.push(partyState(mode,stage))
      await partyTv.page.locator('.party-'+stage.toLowerCase()).waitFor()
      await tvFits(partyTv.page,mode+' '+stage,{width:1280,height:720})
      assert.equal(await partyTv.page.locator('.secret-card').count(),0)
      await partyTv.page.screenshot({path:join(output,'party-'+mode.toLowerCase()+'-'+stage.toLowerCase()+'.png')})
    }
  }
  const duelPlayers=partyPlayers.slice(0,2)
  for(const [mode,stage,data] of [
    ['AUCTION','BID',{prompt:'Старинные часы',budgets:{p0:500,p1:400},estimate:'100–149',accounts:{p0:{cash:500,assets:0,balance:500,purchases:[]},p1:{cash:400,assets:150,balance:550,purchases:[{round:1,title:'Монета',price:100,value:150}]}}}],
    ['TERRITORY','CLAIM',{board:Array.from({length:36},(_,i)=>i===0?'p0':i===35?'p1':null),turn:'p0',legalCells:[1,6]}],
    ['WORD_DUEL','WORDS',{letters:'ДЕЛОПРОИЗВОДСТВО'}],
    ['COLOR_TRAP','COLOR',{colorWord:'Красный',ink:'#83b5ff',choices:['Красный','Синий','Зелёный','Жёлтый'].map((text,index)=>({id:String(index),text}))}]
  ]){
    const value=partyState(mode,stage,{players:duelPlayers})
    Object.assign(value.party,data)
    await partyTv.push(value)
    await partyTv.page.locator('.party-'+stage.toLowerCase()).waitFor()
    await tvFits(partyTv.page,mode,{width:1280,height:720})
    await partyTv.page.screenshot({path:join(output,'duel-'+mode.toLowerCase()+'.png')})
  }
  const fleetPlayers=duelPlayers.map(p=>({...p,participating:true}))
  const fleetMarks=Object.fromEntries(fleetPlayers.map(p=>[p.id,Array(100).fill('unknown')]))
  fleetMarks[fleetPlayers[0].id][12]='hit'
  const fleetState=partyState('BATTLESHIP','FLEET_FIRE',{players:fleetPlayers,fleetSeconds:30})
  Object.assign(fleetState.party,{fleets:fleetMarks,shipsLeft:Object.fromEntries(fleetPlayers.map(p=>[p.id,10])),turn:fleetPlayers[0].id,lastShot:12,lastTarget:fleetPlayers[0].id})
  await partyTv.push(fleetState)
  await partyTv.page.locator('.party-fleet_fire').waitFor()
  assert.equal(await partyTv.page.locator('.fleet-cell').count(),200)
  assert.equal(await partyTv.page.locator('.fleet-cell.ship').count(),0)
  assert.equal(await partyTv.page.locator('.fleet-cell.hit').count(),1)
  await tvFits(partyTv.page,'BATTLESHIP',{width:1280,height:720})
  await partyTv.page.screenshot({path:join(output,'battleship.png')})
  await partyTv.close()
  console.log('TV: 5 viewport sizes × 5 phases; stable DOM; mobile: 3 viewport sizes; settings and form retention.')
} finally {
  await browser?.close()
  await new Promise(resolve=>server.close(resolve))
}
