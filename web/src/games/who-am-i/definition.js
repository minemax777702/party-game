export const whoAmI = /* @__PURE__ */ Object.freeze({
  id:'who-am-i',title:'Кто я?',minimum:2,maximum:8,icon:'users',
  description:'Угадай своего персонажа, задавая вопросы друзьям.',
  cover:{symbol:'?',background:'#392e59',accent:'#c9b8ff'},
  ui:{
    lobby:state=>[{icon:'star',text:(state.whoSettings?.rounds||1)+' раунд(а)'},{icon:'users',text:'2–8 игроков'}],
    pause:state=>state.phase==='QUESTION' && Boolean(state.party?.timed),
    skip:state=>state.phase==='QUESTION' && state.party?.step!=='duel',
    privatePolling:state=>state.phase==='QUESTION' && ['WHO_ASSIGN','WHO_PLAY'].includes(state.party?.stage),
    privateOnce:()=>true,
    resultsBoard:true,
    ownsResults:true,
    ownsTvLayout:true,
    compactHostControls:true,
    questionStatus:state=>state.party?.step==='assign'?'Придумываем персонажей':'Играем'
  }
})
