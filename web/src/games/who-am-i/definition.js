export const whoAmI = /* @__PURE__ */ Object.freeze({
  id:'who-am-i',title:'Кто я?',minimum:2,maximum:8,icon:'users',
  description:'Угадайте своего персонажа, задавая вопросы остальным.',
  ui:{
    lobby:state=>[{icon:'star',text:(state.whoSettings?.rounds||1)+' раунд(а)'},{icon:'users',text:'2–8 игроков'}],
    pause:state=>state.phase==='QUESTION' && Boolean(state.party?.timed),
    skip:state=>state.phase==='QUESTION',
    privatePolling:state=>state.phase==='QUESTION' && ['WHO_ASSIGN','WHO_PLAY'].includes(state.party?.stage),
    privateOnce:()=>true,
    resultsBoard:true,
    ownsResults:true,
    ownsTvLayout:true,
    compactHostControls:true,
    questionStatus:state=>state.party?.step==='assign'?'Придумываем персонажей':'Играем'
  }
})
