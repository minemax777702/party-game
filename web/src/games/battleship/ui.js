export const descriptor = {id:'BATTLESHIP',title:'Морской бой',minimum:2,maximum:2,icon:'flag',description:'Расставьте флот и потопите все корабли соперника.'}

export default {
  lobby: () => [{icon:'star',text:'Поле 10 × 10'},{icon:'users',text:'2 игрока'}],
  pause: state => ['FLEET_SETUP','FLEET_FIRE'].includes(state.party?.stage),
  resultsBoard: true,
  rosterPhase: state => state.party ? 'PARTY_SCORE' : state.phase,
  questionStatus: (state, answered) => state.party?.stage==='FLEET_SETUP' ? answered+' / 2 готовы' : 'Выстрел '+state.round,
  privatePolling: state => !!state.party
}
