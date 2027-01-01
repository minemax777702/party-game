import { pluralRu } from './presentation.js'

export const whoDefaults=Object.freeze({variant:'classic',category:'all',difficulty:'normal',assignment:'automatic',turnSeconds:60,questions:0,finish:'full',rounds:1})
export const whoVariants=Object.freeze([{value:'classic',label:'Классический'},{value:'chaos',label:'Хаос'}])

export const whoAmI = /* @__PURE__ */ Object.freeze({
  id:'who-am-i',title:'Кто я?',minimum:2,maximum:8,icon:'users',
  description:'Угадай своего персонажа, задавая вопросы друзьям.',
  cover:{symbol:'?',background:'#392e59',accent:'#c9b8ff'},
  ui:{
    lobby:state=>{
      const rounds=state.whoSettings?.rounds||1
      return [{icon:'star',text:rounds+' '+pluralRu(rounds,'раунд','раунда','раундов')},{icon:'users',text:'2–8 игроков'},{icon:'bolt',text:state.whoSettings?.variant==='chaos'?'Хаос':'Классический'}]
    },
    lobbyVariant:state=>({value:state.whoSettings?.variant||'classic',options:whoVariants,payload:value=>({...whoDefaults,...state.whoSettings,variant:value})}),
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
