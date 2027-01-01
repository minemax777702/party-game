<script setup>
import { onMounted, onUnmounted, ref } from 'vue'
import UiButton from './UiButton.vue'
defineProps({ title: String, contained: Boolean, tall: Boolean })
const emit = defineEmits(['close'])
const dialog = ref(null)
let previousFocus
function keydown(event) {
  if (event.key === 'Escape') { event.preventDefault(); emit('close') }
  if (event.key !== 'Tab') return
  const items = [...dialog.value.querySelectorAll('button:not(:disabled),input:not(:disabled),select:not(:disabled),[tabindex="0"]')]
  if (!items.length) return
  if (event.shiftKey && document.activeElement === items[0]) { event.preventDefault(); items[items.length-1].focus() }
  else if (!event.shiftKey && document.activeElement === items[items.length-1]) { event.preventDefault(); items[0].focus() }
}
onMounted(() => {
  previousFocus = document.activeElement
  document.body.classList.add('modal-open')
  dialog.value.focus({preventScroll:true})
  document.addEventListener('keydown',keydown)
})
onUnmounted(() => {
  document.body.classList.remove('modal-open')
  document.removeEventListener('keydown',keydown)
  if(previousFocus?.isConnected)previousFocus.focus({preventScroll:true})
})
</script>
<template>
  <Teleport to="body">
    <div class="modal-backdrop" @click.self="emit('close')">
      <section ref="dialog" class="modal-card" :class="{'modal-card--tall':tall}" role="dialog" aria-modal="true" :aria-label="title" tabindex="-1">
        <header class="modal-header"><h2>{{title}}</h2><UiButton variant="icon" icon="close" label="Закрыть" @click="emit('close')"/></header>
        <div class="modal-body" :class="{'modal-body-contained':contained}"><slot/></div>
      </section>
    </div>
  </Teleport>
</template>
