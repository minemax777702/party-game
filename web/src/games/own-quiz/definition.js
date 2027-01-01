export const quizDefaults=Object.freeze({
  rounds:2,categories:5,questions:4,answerSeconds:20,negative:true,specials:true,final:true,review:false
})
export const ownQuiz=Object.freeze({
  id:'own-quiz',title:'Своя игра',minimum:2,maximum:8,icon:'bolt',
  description:'Выбирай вопросы, отвечай быстрее соперников и рискуй очками.',
  cover:{symbol:'★',background:'#263766',accent:'#ffd77d'},
  ui:{
    lobby:state=>[{icon:'star',text:(state.quizSettings?.rounds??2)+' раунда'},{icon:'users',text:'2–8 игроков'}],
    pause:state=>state.phase==='QUESTION'&&Boolean(state.party?.timed),
    skip:state=>state.phase==='QUESTION',
    resultsBoard:true,ownsResults:true,ownsTvLayout:true,compactHostControls:true,
    questionStatus:()=> 'Своя игра'
  }
})
