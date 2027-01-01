import { chromium } from 'playwright'
import assert from 'node:assert/strict'
import { createServer } from 'node:http'
import { readFile, mkdir } from 'node:fs/promises'
import { join, extname, resolve } from 'node:path'

const dist=resolve('dist')
await mkdir('test-output',{recursive:true})
const mime={'.html':'text/html; charset=utf-8','.js':'application/javascript','.css':'text/css','.wav':'audio/wav'}
const server=createServer(async(req,res)=>{
  const path=new URL(req.url,'http://localhost').pathname
  if(path==='/qr'){res.writeHead(200,{'Content-Type':'image/svg+xml'});res.end('<svg xmlns="http://www.w3.org/2000/svg" width="280" height="280"><rect width="280" height="280" fill="white"/></svg>');return}
  try {
    const file=join(dist,['/','/tv','/play','/host'].includes(path)?'index.html':path.replace(/^\//,''))
    const contents=await readFile(file)
    res.writeHead(200,{'Content-Type':mime[extname(file)]||'application/octet-stream'})
    res.end(contents)
  } catch {res.writeHead(404);res.end()}
})
await new Promise(resolve=>server.listen(0,'127.0.0.1',resolve))
const origin='http://127.0.0.1:'+server.address().port
const players=[{id:'host',name:'Администратор',host:true,connected:true,avatar:0}]
let browser
try {
  browser=await chromium.launch({headless:true,executablePath:process.env.PLAYWRIGHT_CHROMIUM_EXECUTABLE || undefined})
  for(const [role,width,height] of [['tv',1024,768],['tv',1280,720],['tv',1366,768],['tv',1920,1080],['tv',3840,2160],['host',320,640],['host',360,800],['play',320,640],['play',390,844],['play',768,1024]]){
    const context=await browser.newContext({viewport:{width,height}})
    await context.route('**/*', route => route.request().url().startsWith(origin + '/') ? route.continue() : route.abort())
    const page=await context.newPage()
    const errors=[]
    page.on('pageerror',error=>errors.push(error.message))
    const state={protocolVersion:1,type:'state',roomId:'room',gameId:'',sequence:1,phase:'LOBBY',round:0,total:0,paused:false,remaining:0,players:[...players],mode:'',games:[],party:null,code:'4827',joinUrl:origin+'/play',locked:false,musicEnabled:true,musicVolume:35,history:[]}
    if((role==='tv' && width===1280) || role==='host'){
      for(let index=1;index<=7;index++){
        state.players.push({id:'player-'+index,name:'Игрок '+index+' с длинным именем',connected:index!==7,avatar:index})
      }
    }
    if(role==='host') await page.addInitScript(()=>sessionStorage.setItem('party-session:host',JSON.stringify({id:'host',token:'test'})))
    let disconnected=false
    await page.route('**/api/state',route=>disconnected ? route.abort() : route.fulfill({json:state}))
    await page.route('**/api/clock',route=>route.fulfill({json:{protocolVersion:1,roomId:'room',serverNow:0}}))
    await page.route('**/api/command',async route=>{
      const request=route.request().postDataJSON()
      assert.equal(request.protocolVersion,1)
      if(request.action==='join'){assert.equal(request.avatar,1);state.players.push({id:'guest',name:request.name,connected:true,avatar:request.avatar});state.sequence++;await route.fulfill({json:{protocolVersion:1,id:'guest',token:'guest',state}})}
      else if(request.action==='history') await route.fulfill({json:{protocolVersion:1,history:[{gameId:'history-test',mode:'example',date:0,rounds:1,players:[{id:'host',name:'Запись истории',participating:true,score:10}]}]}})
      else await route.fulfill({json:{protocolVersion:1,ok:true,state}})
    })
    await page.routeWebSocket(/:8081\/?$/, ws=>{ if(disconnected) ws.close(); else ws.send(JSON.stringify(state)) })
    await page.goto(origin+'/'+role+'?code=4827')
    await page.waitForFunction(()=>document.querySelector('.connection.connected')!==null)
    if(role==='tv'){
      await page.keyboard.press('ArrowRight')
      assert.equal(await page.getByRole('button',{name:'Полноэкранный режим'}).evaluate(button=>button===document.activeElement),true)
      const bounds=await page.locator('.television').boundingBox()
      assert.ok(bounds.x>=-1 && bounds.y>=-1 && bounds.x+bounds.width<=width+1 && bounds.y+bounds.height<=height+1)
      const qr=page.getByRole('img',{name:'QR-код подключения'})
      assert.equal(await qr.evaluate(image=>image.offsetWidth),490)
      const qrBounds=await qr.boundingBox()
      const welcome=await page.locator('.tv-welcome').boundingBox()
      const details=await page.locator('.tv-welcome .room-details').boundingBox()
      assert.ok(qrBounds.x>=details.x+details.width-1,'QR must not overlap connection details')
      assert.ok(qrBounds.y>=welcome.y&&qrBounds.y+qrBounds.height<=welcome.y+welcome.height+1,'QR must fit lobby panel')
      assert.ok(qrBounds.x+qrBounds.width<=welcome.x+welcome.width+1)
    }else{
      assert.ok(await page.evaluate(()=>document.documentElement.scrollWidth<=window.innerWidth))
    }
    if(role==='play'){
      assert.equal(await page.getByRole('button',{name:'Аватар 1 — занят',exact:true}).isDisabled(),true)
      assert.equal(await page.getByRole('button',{name:'Аватар 2',exact:true}).getAttribute('aria-pressed'),'true')
      await page.getByPlaceholder('Например, Алексей').fill('Гость')
      await page.getByRole('button',{name:'Подключиться'}).click()
      await page.getByRole('heading',{name:'Лобби'}).waitFor()
    }
    await page.getByText(/нет доступных игр/i).first().waitFor()
    if(role==='host'){
      const roster=page.locator('.roster-panel')
      const ownRow=roster.locator('.player-self')
      const guestRow=roster.locator('.player').nth(1)
      const kick=guestRow.getByRole('button',{name:/Исключить/})
      const rowBounds=await guestRow.boundingBox()
      const kickBounds=await kick.boundingBox()
      const iconBounds=await kick.locator('.app-icon').boundingBox()
      assert.ok(kickBounds.width>=48&&kickBounds.height>=48,'Kick must retain its touch target')
      assert.ok(rowBounds.x+rowBounds.width-iconBounds.x-iconBounds.width<=18,'Kick icon must be close to the right edge')
      assert.ok(Math.abs((await ownRow.boundingBox()).height-rowBounds.height)<=1,'Lobby player rows must have consistent height')
      const settingsButton=page.getByRole('button',{name:'Настройки комнаты'})
      const closeBounds=await settingsButton.boundingBox()
      assert.ok(closeBounds.width>=48 && closeBounds.height>=48)
      await page.evaluate(()=>{
        Object.defineProperty(navigator,'clipboard',{configurable:true,value:{writeText:async value=>{window.copiedRoomValue=value}}})
      })
      await page.getByRole('button',{name:'Копировать код'}).click()
      await page.getByText('Код скопирован').waitFor()
      assert.equal(await page.evaluate(()=>window.copiedRoomValue),'4827')
      await page.getByRole('button',{name:'Копировать адрес'}).click()
      await page.getByText('Адрес скопирован').waitFor()
      assert.equal(await page.evaluate(()=>window.copiedRoomValue),origin+'/tv')
      assert.ok(await page.evaluate(()=>document.documentElement.scrollWidth<=window.innerWidth))
      assert.equal(await page.getByRole('button',{name:'История игр'}).count(),0)
      await page.locator('.lobby-scroll').evaluate(element=>{element.scrollTop=element.scrollHeight})
      assert.equal(await page.evaluate(()=>window.scrollY),0)
      assert.ok(await page.locator('.lobby-scroll').evaluate(element=>element.scrollTop>0))
      const headerBounds=await page.locator('.app-header').boundingBox()
      assert.ok(Math.abs(headerBounds.y)<=1,'Mobile header must stay visible')
      await settingsButton.click()
      await page.getByRole('dialog',{name:'Настройки комнаты'}).waitFor()
      await page.getByRole('checkbox',{name:'Разрешить вход игроков'}).waitFor()
      await page.getByRole('checkbox',{name:'Музыка'}).waitFor()
      await page.getByRole('button',{name:'Закрыть комнату'}).waitFor()
      assert.equal(await page.getByRole('button',{name:'Настройки игры',exact:true}).count(),0)
      await page.getByRole('button',{name:'История игр'}).click()
      await page.getByText('Запись истории').waitFor()
      const modalBounds=await page.getByRole('dialog').boundingBox()
      assert.ok(modalBounds.y>=0 && modalBounds.y+modalBounds.height<=height+1)
      assert.equal(await page.evaluate(()=>localStorage.getItem('party-session:host')),null)
    }
    assert.equal(await page.getByRole('button',{name:'Начать игру'}).count(),0)
    assert.equal(await page.getByRole('button',{name:/Выбрать игру/}).count(),0)
    if(role==='tv' && width===1280){
      const roster=page.locator('.tv-roster')
      const lastPlayer=roster.locator('.player').last()
      assert.equal(await roster.locator('.player').count(),8)
      assert.equal(await lastPlayer.locator('.player-offline-label').textContent(),'Нет связи')
      assert.equal(await lastPlayer.evaluate(element=>element.classList.contains('player-offline')),true)
      const playerBounds=await lastPlayer.boundingBox()
      const footerBounds=await roster.locator('.tv-roster-footer').boundingBox()
      assert.ok(playerBounds.y+playerBounds.height<=footerBounds.y+1,'TV roster must not overlap footer')
      disconnected=true
      await page.getByText('Связь потеряна. Восстанавливаем соединение…').waitFor({timeout:15000})
      disconnected=false
      state.sequence++
      await page.evaluate(()=>window.dispatchEvent(new Event('online')))
      await page.waitForFunction(()=>document.querySelector('.connection.connected')!==null)
      assert.equal(await page.locator('.connection-warning').count(),0)
    }
    assert.deepEqual(errors,[])
    await page.screenshot({path:'test-output/'+role+'-'+width+'.png'})
    await context.close()
  }
  for(const [role,width] of [['host',320],['host',390],['play',390]]){
    const context=await browser.newContext({viewport:{width,height:800}})
    const page=await context.newPage()
    const errors=[]
    page.on('pageerror',error=>errors.push(error.message))
    const state={protocolVersion:1,type:'state',roomId:'catalog-room',gameId:'',sequence:1,phase:'LOBBY',round:0,total:0,paused:false,remaining:0,mode:'',games:[{id:'who-am-i'},{id:'unknown-game'}],party:null,players:[...players,{id:'guest',name:'Гость',connected:true,avatar:1}],code:'4827',joinUrl:origin+'/play',locked:false,musicEnabled:true,musicVolume:35,history:[]}
    if(role==='host')await page.addInitScript(()=>sessionStorage.setItem('party-session:host',JSON.stringify({id:'host',token:'test'})))
    else await page.addInitScript(()=>localStorage.setItem('party-session:player',JSON.stringify({id:'guest',token:'test'})))
    let selections=0
    let settingsSaves=0
    let starts=0
    await page.route('**/api/state',route=>route.fulfill({json:state}))
    await page.route('**/api/clock',route=>route.fulfill({json:{protocolVersion:1,roomId:state.roomId,serverNow:0}}))
    await page.route('**/api/command',route=>{
      const body=route.request().postDataJSON()
      if(body.action==='selectGame'){
        assert.equal(body.mode,'who-am-i')
        selections++
        state.mode=body.mode
        state.sequence++
      }
      if(body.action==='start'){
        starts++
        assert.equal(body.mode,'who-am-i')
        assert.equal(body.settingsAction,'whoSettings')
        assert.equal(body.settings.variant,'chaos')
        assert.equal(body.settings.finish,'quick')
      }
      if(body.action==='whoSettings'){
        settingsSaves++
        assert.equal(body.finish,'quick')
        state.whoSettings={category:body.category,difficulty:body.difficulty,assignment:body.assignment,turnSeconds:body.turnSeconds,questions:body.questions,finish:body.finish,rounds:body.rounds,variant:body.variant}
        state.sequence++
      }
      return route.fulfill({json:{protocolVersion:1,ok:true,state}})
    })
    await page.routeWebSocket(/:8081\/?$/,ws=>ws.send(JSON.stringify(state)))
    await page.goto(origin+'/'+role)
    await page.getByRole('heading',{name:'Лобби'}).waitFor()
    if(role==='host'){
      const tile=page.getByRole('button',{name:'Кто я?',exact:true})
      await tile.waitFor()
      assert.equal(await page.locator('.game-tile').count(),1)
      assert.equal(await tile.getAttribute('aria-pressed'),'false')
      assert.equal(await page.locator('.roster-panel').evaluate(element=>Boolean(element.compareDocumentPosition(document.querySelector('.game-library'))&Node.DOCUMENT_POSITION_FOLLOWING)),true)
      assert.equal(await page.getByRole('button',{name:'Начать игру'}).count(),0)
      await tile.click({delay:650})
      const settingsDialog=page.getByRole('dialog',{name:'Настройки «Кто я?»'})
      await settingsDialog.waitFor()
      const saveSettings=settingsDialog.getByRole('button',{name:'Сохранить настройки'})
      const closeSettings=settingsDialog.getByRole('button',{name:'Закрыть'})
      for(const size of [{width,height:800},{width,height:568},{width:568,height:320}]){
        await page.setViewportSize(size)
        await page.waitForFunction(()=>document.querySelector('.modal-card')?.getAnimations().every(animation=>animation.playState!=='running'))
        const modalBounds=await settingsDialog.boundingBox()
        const saveBounds=await saveSettings.boundingBox()
        const closeBounds=await closeSettings.boundingBox()
        assert.ok(modalBounds.x>=0&&modalBounds.y>=0&&modalBounds.x+modalBounds.width<=size.width+1&&modalBounds.y+modalBounds.height<=size.height+1,'Settings dialog must fit viewport')
        assert.ok(saveBounds.y>=modalBounds.y&&saveBounds.y+saveBounds.height<=modalBounds.y+modalBounds.height,'Save must stay within dialog')
        assert.ok(closeBounds.y>=modalBounds.y&&closeBounds.y+closeBounds.height<=modalBounds.y+modalBounds.height,'Close must stay within dialog')
        const rules=settingsDialog.locator('.rule-scroll')
        assert.ok(await rules.evaluate(element=>element.clientHeight>0&&element.scrollHeight>element.clientHeight))
        await rules.evaluate(element=>{element.scrollTop=element.scrollHeight})
        assert.ok(await rules.evaluate(element=>element.scrollTop>0))
        const scrolledSaveBounds=await saveSettings.boundingBox()
        assert.equal(scrolledSaveBounds.y,saveBounds.y,'Save must not move when rules scroll')
        assert.equal((await closeSettings.boundingBox()).y,closeBounds.y,'Header must not move when rules scroll')
      }
      await page.setViewportSize({width,height:800})
      await settingsDialog.getByText('Первый угадает',{exact:true}).click()
      await settingsDialog.getByRole('button',{name:'Сохранить настройки'}).click()
      await settingsDialog.waitFor({state:'hidden'})
      await page.waitForFunction(()=>document.querySelector('.game-tile')?.getAttribute('aria-pressed')==='true')
      assert.equal(settingsSaves,1)
      await tile.click({delay:650})
      await settingsDialog.waitFor()
      assert.equal(await settingsDialog.getByRole('radio',{name:'Первый угадает'}).isChecked(),true)
      await settingsDialog.getByRole('button',{name:'Закрыть'}).click()
      await settingsDialog.waitFor({state:'hidden'})
      await page.getByRole('button',{name:'Начать игру'}).waitFor()
      assert.equal(await page.getByRole('button',{name:'Начать игру'}).isEnabled(),true)
      const footerBefore=await page.locator('.lobby-footer').boundingBox()
      await page.locator('.lobby-scroll').evaluate(element=>{element.scrollTop=element.scrollHeight})
      const footerAfter=await page.locator('.lobby-footer').boundingBox()
      assert.equal(footerBefore.y,footerAfter.y)
      assert.ok(footerAfter.y+footerAfter.height<=800)
      assert.equal(await page.evaluate(()=>window.scrollY),0)
      await tile.click()
      assert.equal(selections,1)
      assert.equal(await page.getByRole('dialog').count(),0)
      assert.ok(await page.evaluate(()=>document.documentElement.scrollWidth<=window.innerWidth))
      await page.screenshot({path:'test-output/catalog-'+width+'.png'})
      await page.getByRole('button',{name:'Начать игру',exact:true}).click()
      const launchDialog=page.getByRole('dialog',{name:'Режим игры «Кто я?»'})
      await launchDialog.waitFor()
      const launchButton=launchDialog.getByRole('button',{name:'Начать игру',exact:true})
      assert.equal(await launchButton.isDisabled(),true)
      await launchDialog.getByRole('button',{name:'Закрыть'}).click()
      await launchDialog.waitFor({state:'hidden'})
      assert.equal(starts,0)
      await page.getByRole('button',{name:'Начать игру',exact:true}).click()
      await launchDialog.getByRole('button',{name:/Хаос/}).click()
      assert.equal(await launchButton.isEnabled(),true)
      await launchButton.click()
      await page.waitForFunction(()=>!document.querySelector('.launch-variant>.ui-button')?.disabled)
      assert.equal(starts,1)
      assert.equal(settingsSaves,1)
      await launchDialog.getByRole('button',{name:'Закрыть'}).click()
    }else{
      assert.equal(await page.locator('.game-tile').count(),0)
      assert.equal(selections,0)
    }
    assert.deepEqual(errors,[])
    await context.close()
  }
  for(const [role,width,height,count] of [['host',320,640,8],['host',390,844,2],['play',320,640,8],['tv',1280,720,8],['tv',1920,1080,2]]){
    const context=await browser.newContext({viewport:{width,height}})
    const page=await context.newPage()
    const errors=[]
    page.on('pageerror',error=>errors.push(error.message))
    const gameState={protocolVersion:1,type:'state',roomId:'room',gameId:'match',sequence:1,phase:'QUESTION',round:1,total:1,paused:false,remaining:60000,mode:'who-am-i',games:[{id:'who-am-i'}],code:'4827',joinUrl:origin+'/play',locked:true,musicEnabled:true,musicVolume:35,players:[{id:'host',name:'Ведущий',host:true,connected:true,participating:true,score:0,avatar:0},{id:'guest',name:'Гость',connected:true,participating:true,score:0,avatar:1}],party:{stage:'WHO_PLAY',step:'ask',revision:4,current:'host',order:['host','guest'],places:[],votes:[],assigned:[],questionsAsked:0,questionCounts:{},last:'Нет',rounds:1,duration:60,timed:true}}
    for(let index=2;index<count;index++){
      const id='player-'+index
      gameState.players.push({id,name:'Участник '+index+' с длинным именем',connected:index!==count-1,participating:true,score:0,avatar:index})
      gameState.party.order.push(id)
    }
    if(role==='host')await page.addInitScript(()=>sessionStorage.setItem('party-session:host',JSON.stringify({id:'host',token:'test'})))
    if(role==='play'){
      await page.addInitScript(()=>localStorage.setItem('party-session:player',JSON.stringify({id:'guest',token:'test'})))
      gameState.party.step='vote'
      gameState.party.duration=20
      gameState.remaining=20000
    }
    let received, socket
    function pushState(){
      gameState.sequence++
      socket?.send(JSON.stringify(gameState))
    }
    await page.route('**/api/state',route=>route.fulfill({json:gameState}))
    await page.route('**/api/clock',route=>route.fulfill({json:{protocolVersion:1,roomId:'room',serverNow:0}}))
    await page.route('**/api/command',route=>{
      const body=route.request().postDataJSON()
      if(body.action==='private'){
        const characters=Object.fromEntries(gameState.players.filter(player=>player.id!==body.id).map(player=>[player.id,player.id==='host'||player.id==='guest'?'Секретный персонаж':'Карточка '+player.id]))
        return route.fulfill({json:{protocolVersion:1,roomId:'room',gameId:'match',round:1,stage:'WHO_PLAY',characters}})
      }
      if(body.action==='whoQuestion'){
        received=body
        gameState.party={...gameState.party,step:'vote',revision:5,questionsAsked:1,duration:20}
        gameState.sequence++
      }else if(body.action==='whoVote'){
        received=body
        gameState.party={...gameState.party,votes:['guest']}
        gameState.sequence++
      }
      return route.fulfill({json:{protocolVersion:1,ok:true,state:gameState}})
    })
    await page.routeWebSocket(/:8081\/?$/,ws=>{socket=ws;ws.send(JSON.stringify(gameState))})
    await page.goto(origin+'/'+role)
    await page.getByRole('heading',{name:role==='host'?'Твой ход!':role==='play'?'Что ответим?':'Сейчас ходит',exact:true}).waitFor()
    assert.equal(await page.locator('.who-feedback').count(),0)
    assert.equal(await page.getByText('Ответ: нет',{exact:true}).count(),0)
    assert.ok(await page.evaluate(()=>document.documentElement.scrollWidth<=window.innerWidth))
    assert.equal(await page.getByText(/Угадали \d+\s*\/|Ответили \d+\s*\//).count(),0)
    if(role!=='tv'){
      const primary=page.getByRole('button',{name:role==='host'?'Вопрос задан':'Да',exact:true})
      const bounds=await primary.boundingBox()
      assert.ok(bounds && bounds.height>=48 && bounds.y+bounds.height<=height,'Primary action must fit in the initial viewport')
    }
    if(role==='host'){
      await page.getByRole('button',{name:'Персонажи игроков'}).click()
      await page.getByText('Секретный персонаж').waitFor()
      await page.getByRole('button',{name:'Закрыть',exact:true}).click()
      await page.getByRole('button',{name:'Вопрос задан'}).click()
      await page.getByRole('heading',{name:'Игроки отвечают',exact:true}).waitFor()
      assert.equal(received.gameId,'match')
      assert.equal(received.revision,4)
      assert.equal(received.round,1)
      assert.equal(await page.locator('.who-focus .avatar').count(),0)
      assert.equal(await page.locator('.who-progress-person').count(),count===2?0:count-1)
      gameState.party={...gameState.party,step:'guess',duration:20}
      pushState()
      await page.getByRole('heading',{name:'Проверяем догадку',exact:true}).waitFor()
      assert.equal(await page.locator('.who-focus .avatar').count(),0)
      assert.equal(await page.locator('.who-progress-person').count(),count===2?0:count-1)
      if(count===2){
        gameState.party={...gameState.party,step:'ask',places:['guest']}
        pushState()
        await page.getByRole('heading',{name:'Твой ход!',exact:true}).waitFor()
        assert.equal(await page.getByRole('button',{name:'Передать ход',exact:true}).count(),0)
        gameState.party={...gameState.party,current:'guest',places:['host'],last:'Нет ответов — ход передан'}
        pushState()
        await page.getByRole('heading',{name:'Ты уже угадал!',exact:true}).waitFor()
        assert.equal(await page.locator('.who-earned .app-icon').count(),1)
        assert.equal(await page.locator('.who-focus .avatar').count(),0)
        assert.equal(await page.locator('.who-feedback').count(),0)
        gameState.party={...gameState.party,step:'guess',current:'host',places:[],last:''}
        pushState()
        await page.getByRole('heading',{name:'Проверяем догадку',exact:true}).waitFor()
      }
    }else if(role==='play'){
      await page.getByText('Секретный персонаж',{exact:true}).waitFor()
      await page.getByRole('button',{name:'Да',exact:true}).click()
      await page.getByRole('heading',{name:'Ответ принят!',exact:true}).waitFor()
      assert.equal(received.answer,'yes')
      assert.equal(received.revision,4)
      assert.equal(await page.locator('.who-progress-person.done').count(),1)
      assert.equal(await page.getByRole('button',{name:'Да',exact:true}).count(),0)
    }else{
      assert.equal(await page.getByText('Секретный персонаж').count(),0)
      assert.equal(await page.getByRole('button',{name:'Вопрос задан'}).count(),0)
      assert.equal(await page.locator('.tv-roster').count(),0)
      assert.equal(await page.locator('.who-roster-item').count(),count)
      assert.equal(await page.locator('.who-progress').count(),0)
      gameState.party={...gameState.party,step:'guess',places:['guest'],votes:['guest'],duration:20}
      pushState()
      await page.getByRole('heading',{name:'Проверяем догадку',exact:true}).waitFor()
      assert.equal(await page.locator('.who-progress').count(),0)
      assert.equal(await page.locator('.who-roster-item.is-solved').getByText('Ответил',{exact:true}).count(),1)
      const board=await page.locator('.who-board').boundingBox()
      const last=await page.locator('.who-roster-item').last().boundingBox()
      assert.ok(last.y+last.height<=board.y+board.height+1,'Roster must fit TV stage')
    }
    await page.screenshot({path:'test-output/who-am-i-'+role+'-'+width+'.png'})
    await page.waitForFunction(()=>document.querySelector('.connection.connected')!==null)
    gameState.paused=true
    pushState()
    await page.getByRole('heading',{name:'Небольшая пауза',exact:true}).waitFor()
    const ring=await page.locator('.who-timer-ring').boundingBox()
    const pause=await page.locator('.who-timer-value .app-icon').boundingBox()
    assert.ok(pause.width<ring.width/2&&pause.height<ring.height/2,'Pause icon must not inherit ring size')
    if(role==='tv'){
      const row=await page.locator('.who-roster-item').first().boundingBox()
      const board=await page.locator('.who-board').boundingBox()
      assert.ok(row.height<board.height/7,'Roster rows must not stretch with few players')
    }
    await page.screenshot({path:'test-output/who-am-i-paused-'+role+'-'+width+'.png'})
    gameState.paused=false
    gameState.phase='RESULTS'
    gameState.party={...gameState.party,stage:'RESULTS',step:'finished',timed:false,current:null,places:['host'],characters:Object.fromEntries(gameState.players.map(p=>[p.id,'Финальный персонаж '+p.id]))}
    gameState.players[0].score=800
    await page.waitForTimeout(100)
    pushState()
    await page.getByRole('heading',{name:'Победа!',exact:true}).waitFor()
    assert.equal(await page.locator('.who-result-row').count(),count)
    assert.equal(await page.locator('.podium-panel').count(),0)
    if(role==='tv'){
      const board=await page.locator('.who-board').boundingBox()
      const last=await page.locator('.who-result-row').last().boundingBox()
      assert.ok(last.y+last.height<=board.y+board.height+1,'Final list must fit TV stage')
    }
    assert.deepEqual(errors,[])
    await page.screenshot({path:'test-output/who-am-i-results-'+role+'-'+width+'.png'})
    await context.close()
  }
} finally {
  await browser?.close()
  await new Promise(resolve=>server.close(resolve))
}
