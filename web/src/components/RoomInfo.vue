<script setup>
import { ref } from 'vue'
import Icon from './Icon.vue'
import UiButton from './UiButton.vue'
defineProps({ state: Object, administrator: Boolean })
const feedback = ref('')
async function copy(value, label) {
  feedback.value = ''
  try {
    if (navigator.clipboard?.writeText) {
      await navigator.clipboard.writeText(value)
      feedback.value = label + ' скопирован'
      return
    }
  } catch {}
  const previous = document.activeElement
  const field = document.createElement('textarea')
  field.value = value
  field.readOnly = true
  field.style.cssText = 'position:fixed;left:0;top:0;opacity:0;pointer-events:none'
  document.body.appendChild(field)
  let copied = false
  try {
    field.focus({preventScroll:true})
    field.select()
    field.setSelectionRange(0, field.value.length)
    copied = document.execCommand('copy')
  } catch {} finally {
    field.remove()
    if(previous?.isConnected)previous.focus({preventScroll:true})
  }
  feedback.value = copied ? label + ' скопирован' : 'Не удалось скопировать. Выделите текст вручную.'
}
</script>
<template>
  <section class="room-info">
    <div class="room-details">
      <span class="eyebrow">Код комнаты</span>
      <strong class="room-code">{{ state.code }}</strong>
      <div class="room-address"><span class="eyebrow">{{ administrator ? 'Экран телевизора' : 'Подключение с телефона' }}</span><strong>{{ administrator ? state.joinUrl.replace(/\/play$/, '/tv') : state.joinUrl }}</strong></div>
      <small v-if="!administrator" class="room-scan-hint">Код уже включён в QR</small>
    </div>
    <div v-if="!administrator" class="qr"><img :src="'/qr?room='+state.roomId" alt="QR-код подключения" width="280" height="280"></div>
    <span v-else class="room-tv-icon"><Icon name="screen" size="28"/></span>
  </section>
  <div v-if="administrator" class="room-copy-actions">
    <UiButton icon="copy" @click="copy(state.code, 'Код')">Копировать код</UiButton>
    <UiButton icon="copy" @click="copy(state.joinUrl.replace(/\/play$/, '/tv'), 'Адрес')">Копировать адрес</UiButton>
  </div>
  <small v-if="administrator && feedback" class="room-copy-feedback" role="status">{{feedback}}</small>
</template>
