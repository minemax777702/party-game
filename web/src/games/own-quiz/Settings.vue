<script setup>
import { reactive, computed, ref, watch } from 'vue'
import UiButton from '../../components/UiButton.vue'
import Icon from '../../components/Icon.vue'
import { quizDefaults } from './definition.js'

const props = defineProps({ state: Object, disabled: Boolean, importPackage: Function, gameRequest: Function })
const emit = defineEmits(['save'])
const settings = reactive({ ...quizDefaults, ...props.state.quizSettings })
const pack = computed(() => props.state.quizSettings?.package)
const library = computed(() => props.state.quizSettings?.library || [])
const deleteId = ref(null)
const libraryOpen = ref(false)
const importing = ref(false)
const message = ref('')
const failed = ref(false)
const picker = ref(null)
const busy = computed(() => props.disabled || importing.value)
const groups = [
  { key: 'rounds', label: 'Раунды', options: [1, 2, 3] },
  { key: 'categories', label: 'Темы в раунде', options: [3, 4, 5, 6] },
  { key: 'questions', label: 'Вопросы в теме', options: [3, 4, 5] },
  { key: 'answerSeconds', label: 'Время на ответ', options: [10, 20, 30, 45, 60, 90, 120], suffix: ' с' }
]
const switches = [
  { key: 'specials', title: 'Особые вопросы', description: 'Аукцион, блиц, кот в мешке и другие сюрпризы.' },
  { key: 'final', title: 'Финальный раунд', description: 'Секретные ставки и решающий вопрос.' },
  { key: 'negative', title: 'Отрицательный счёт', description: 'За ошибку можно уйти в минус.' },
  { key: 'review', title: 'Спорные ответы', description: 'Остальные игроки решают, засчитать ли ответ.' }
]

watch(() => props.state.quizSettings, value => {
  if (value) Object.assign(settings, value)
})

function chooseFile() {
  if (!busy.value) picker.value?.click()
}

async function upload(event) {
  const file = event.target.files?.[0]
  event.target.value = ''
  if (!file || importing.value || !props.importPackage) return
  message.value = ''
  failed.value = false
  if (!file.name.toLowerCase().endsWith('.siq') || file.size < 1 || file.size > 512 * 1024 * 1024) {
    failed.value = true
    message.value = 'Выберите файл .siq размером до 512 МБ.'
    return
  }
  importing.value = true
  try {
    const result = await props.importPackage(file)
    failed.value = !result?.ok
    message.value = result?.ok ? 'Пакет готов к игре.' : result?.error || 'Не удалось загрузить пакет. Попробуйте ещё раз.'
  } catch (error) {
    failed.value = true
    message.value = error.message || 'Ошибка импорта.'
  } finally { importing.value = false }
}

async function choosePack(id) {
  if (!props.gameRequest || busy.value) return
  const result = await props.gameRequest('quizChoosePack', {packageId:id})
  failed.value = !result?.ok
  message.value = result?.ok ? 'Пакет выбран.' : result?.error || 'Не удалось выбрать пакет.'
  if (result?.ok) deleteId.value = null
}

async function deletePack(id) {
  if (!props.gameRequest || busy.value) return
  const result = await props.gameRequest('quizDeletePack', {packageId:id})
  failed.value = !result?.ok
  message.value = result?.ok ? 'Пакет удалён.' : result?.error || 'Не удалось удалить пакет.'
  deleteId.value = null
}

async function builtin() {
  if (!props.gameRequest || busy.value) return
  const result = await props.gameRequest('quizBuiltin')
  if (result?.ok) {
    failed.value = false
    message.value = 'Выбраны встроенные вопросы.'
  }
}

function save() {
  if (busy.value) return
  const payload = Object.fromEntries(Object.keys(quizDefaults).map(key => [key, settings[key]]))
  emit('save', payload)
}
</script>

<template>
  <form class="quiz-settings" @submit.prevent="save">
    <div class="quiz-settings-content">
      <section class="quiz-package">
        <div class="package-heading">
          <span class="package-icon"><Icon name="star" size="24"/></span>
          <div class="package-text">
            <span class="section-caption">Пакет вопросов</span>
            <strong>{{ pack ? pack.name : 'Встроенные вопросы' }}</strong>
            <span v-if="pack">{{pack.rounds}} раундов · {{pack.themes}} тем · {{pack.questions}} вопросов</span>
            <span v-else>Играйте сразу или загрузите свой набор.</span>
          </div>
        </div>
        <input ref="picker" class="file-input" type="file" accept=".siq,application/zip,application/octet-stream" tabindex="-1" aria-label="Файл пакета SIQ" :disabled="busy" @change="upload">
        <UiButton icon="arrow" type="button" class="package-import" :disabled="busy" @click="chooseFile">
          {{importing?'Загрузка пакета…':'Выбрать файл .siq'}}
        </UiButton>
        <UiButton v-if="pack" type="button" :disabled="busy" @click="builtin">Вернуться к встроенным</UiButton>
        <button type="button" class="library-toggle" :aria-expanded="libraryOpen" @click="libraryOpen=!libraryOpen;deleteId=null">
          <span>Мои пакеты <small>{{library.length}}</small></span><Icon :name="libraryOpen?'close':'arrow'" size="17"/>
        </button>
        <div v-if="libraryOpen" class="library-list">
          <p v-if="!library.length" class="package-note">Загруженные пакеты сохраняются здесь даже после закрытия комнаты.</p>
          <article v-for="item in library" :key="item.id" class="library-item" :class="{selected:pack?.id===item.id}">
            <div class="library-info">
              <strong>{{item.name}}</strong>
              <small>{{item.rounds}} раундов · {{item.themes}} тем · {{item.questions}} вопросов</small>
              <small v-if="item.skipped">Пропущено: {{item.skipped}}</small>
              <small v-if="pack?.id===item.id" class="library-active">Выбран</small>
            </div>
            <div v-if="deleteId===item.id" class="library-actions">
              <UiButton type="button" :disabled="busy" @click="deleteId=null">Отмена</UiButton>
              <UiButton type="button" variant="danger" :disabled="busy" @click="deletePack(item.id)">Удалить</UiButton>
            </div>
            <div v-else class="library-actions">
              <UiButton type="button" :disabled="busy||pack?.id===item.id" @click="choosePack(item.id)">Выбрать</UiButton>
              <UiButton type="button" :disabled="busy" @click="deleteId=item.id">Удалить</UiButton>
            </div>
          </article>
        </div>
        <small v-if="pack?.skipped" class="package-note">Пропущено несовместимых вопросов: {{pack.skipped}}</small>
        <small v-if="message" :class="['package-message',{failed}]" :role="failed?'alert':'status'">{{message}}</small>
        <small v-else class="package-note">SIQ · до 512 МБ</small>
      </section>

      <section class="quiz-settings-section">
        <h3>Игровое поле</h3>
        <p v-if="pack" class="package-note">Структура выбранного пакета сохраняется. Большие поля делятся на страницы.</p>
        <div v-if="pack" class="pack-stats">
          <div><strong>{{pack.rounds}}</strong><small>Раунды</small></div>
          <div><strong>{{pack.themes}}</strong><small>Темы</small></div>
          <div><strong>{{pack.questions}}</strong><small>Вопросы</small></div>
        </div>
        <fieldset v-for="group in groups.filter(group=>!pack||group.key==='answerSeconds')" :key="group.key" :disabled="busy">
          <legend>{{group.label}}</legend>
          <div class="quiz-options">
            <label v-for="option in group.options" :key="option" :class="{active:settings[group.key]===option}">
              <input v-model="settings[group.key]" type="radio" :name="group.key" :value="option">
              <span>{{option}}{{group.suffix||''}}</span>
            </label>
          </div>
        </fieldset>
      </section>

      <section class="quiz-settings-section rules">
        <h3>Правила игры</h3>
        <label v-for="option in switches" :key="option.key" class="quiz-option">
          <span class="option-text"><strong>{{option.title}}</strong><small>{{option.description}}</small></span>
          <input v-model="settings[option.key]" class="quiz-switch" type="checkbox" :disabled="busy||(option.key==='final'&&Boolean(pack)&&!pack.finals)">
        </label>
      </section>
    </div>
    <div class="quiz-settings-save">
      <UiButton type="submit" variant="primary" icon="check" :disabled="busy">Сохранить настройки</UiButton>
    </div>
  </form>
</template>

<style scoped>
.quiz-settings{display:flex;flex-direction:column;flex:1 1 auto;min-height:0;min-width:0;overflow:hidden}
.quiz-settings-content{display:flex;flex-direction:column;flex:1 1 auto;gap:18px;padding:16px;overflow-y:auto;overflow-x:hidden;min-height:0;overscroll-behavior:contain}
.quiz-settings-content>*{flex:none}
.quiz-package{display:flex;flex-direction:column;gap:10px;padding:14px;border:1px solid var(--stroke);border-radius:16px;background:var(--panel)}
.package-heading{display:flex;align-items:center;gap:12px;min-width:0}
.package-icon{display:grid;place-items:center;flex:none;width:44px;height:44px;border-radius:12px;background:#c5f47717;color:var(--accent)}
.package-text{display:flex;flex-direction:column;gap:4px;min-width:0;overflow-wrap:anywhere}
.package-text strong{font-size:17px;line-height:1.3}
.package-text>span,.package-note{font-size:12px;line-height:1.45;color:var(--muted);margin:0}
.section-caption{font-weight:600}
.file-input{position:absolute;width:1px;height:1px;opacity:0;pointer-events:none}
.package-import{border-color:#637b50;background:#c5f47714;color:var(--accent)}
.package-message{color:var(--accent);font-size:13px;overflow-wrap:anywhere}.package-message.failed{color:#ffb1ab}
.quiz-settings-section{display:flex;flex-direction:column;gap:12px;padding:0;border:0;background:transparent;min-width:0}
.quiz-settings-section h3{margin:0;font-size:17px;font-weight:750;color:#f4f5f7;line-height:1.35}
fieldset{border:0;margin:0;padding:0;min-width:0}
legend{font-size:13px;font-weight:650;color:var(--muted);margin-bottom:7px}
.quiz-options{display:flex;gap:5px;flex-wrap:wrap}
.quiz-options label{position:relative;display:grid;place-items:center;flex:1 1 54px;min-width:0;min-height:44px;padding:8px 3px;text-align:center;border:1px solid var(--stroke);border-radius:10px;background:#121620;font-size:13px;font-weight:650;cursor:pointer}
.quiz-options input{position:absolute;opacity:0;width:1px;height:1px}
.quiz-options label.active{border-color:var(--accent);color:var(--accent);background:#c5f47712}
.quiz-options label:focus-within{outline:2px solid var(--accent)}
fieldset:disabled{opacity:.55}
.rules{gap:0;padding-top:16px;border-top:1px solid var(--stroke)}
.rules h3{margin-bottom:5px}
.quiz-option{display:flex;align-items:center;justify-content:space-between;gap:14px;padding:12px 0;border-bottom:1px solid var(--stroke);min-width:0}
.quiz-option:last-child{border-bottom:0}
.option-text{display:grid;gap:4px;min-width:0;line-height:1.35}
.option-text strong{font-size:14px}
.option-text small{color:var(--muted);font-size:12px}
.quiz-switch{appearance:none;flex:none;width:44px;height:26px;margin:0;border:1px solid #697181;border-radius:20px;background:#343a48;position:relative;cursor:pointer;transition:background .15s}
.quiz-switch::after{content:'';position:absolute;top:3px;left:3px;width:18px;height:18px;border-radius:50%;background:#c9cdd5;transition:transform .15s}
.quiz-switch:checked{background:var(--accent);border-color:var(--accent)}
.quiz-switch:checked::after{transform:translateX(18px);background:#17210e}
.quiz-switch:focus-visible{outline:2px solid var(--accent);outline-offset:3px}
.quiz-switch:disabled{opacity:.45}
.quiz-settings-save{flex:none;padding:10px 16px 14px;border-top:1px solid var(--stroke);background:#1a1e29}
.quiz-settings-save>*{width:100%}
.library-toggle{display:flex;align-items:center;justify-content:space-between;gap:8px;min-height:44px;padding:8px 10px;border:1px solid var(--stroke);border-radius:10px;background:#1a2229;color:#edf0f5;font-weight:650;text-align:left}
.library-toggle small{display:inline-block;margin-left:4px;padding:2px 6px;border-radius:6px;background:#ffffff10;color:var(--muted)}
.library-list{display:grid;gap:8px;min-width:0}
.library-item{display:grid;gap:8px;min-width:0;padding:10px;border:1px solid var(--stroke);border-radius:12px;background:#181e27}
.library-item.selected{border-color:#637b50}
.library-info{display:grid;gap:4px;min-width:0;overflow-wrap:anywhere}
.library-info strong{font-size:14px;line-height:1.35}
.library-info small{color:var(--muted);font-size:11px;line-height:1.4}
.library-info .library-active{color:var(--accent)}
.library-actions{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:7px}
.library-actions :deep(.ui-button){min-width:0;padding:8px;min-height:42px;font-size:12px}
.pack-stats{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:6px}
.pack-stats>div{display:grid;gap:4px;text-align:center;padding:10px 4px;min-width:0;border:1px solid var(--stroke);border-radius:10px;background:var(--panel)}
.pack-stats strong{font-size:19px;color:var(--accent);font-variant-numeric:tabular-nums}
.pack-stats small{font-size:11px;color:var(--muted)}
.quiz-settings-content{flex-basis:0;background:var(--panel);scrollbar-width:thin}
@media(max-height:420px){.quiz-settings-content{padding:10px 12px;gap:14px}.quiz-settings-save{padding:6px 12px}}
</style>
