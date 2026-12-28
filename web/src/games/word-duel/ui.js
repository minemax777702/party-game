export const descriptor = {id:'WORD_DUEL',title:'Словесная дуэль',minimum:2,maximum:2,icon:'info',rounds:5,description:'Составляйте слова из общего набора букв.'}

export default {
  lobby: (state, game) => [{icon:'star',text:game.rounds+' раундов'},{icon:'timer',text:(state.wordSeconds||45)+' с'},{icon:'users',text:'2 игрока'}],
  pause: state => ['WORDS','WORD_REVIEW'].includes(state.party?.stage),
  skip: state => state.party?.stage==='WORDS',
  nativeAction: {label:'Словарь',icon:'info',url:'partygame://dictionary'},
  privatePolling: state => ['WORDS','WORD_REVIEW','REVEAL'].includes(state.party?.stage),
  privateOnce: state => state.party?.stage==='REVEAL',
  refreshAfterCommand: action => action==='word'
}
