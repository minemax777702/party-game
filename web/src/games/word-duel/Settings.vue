<script setup>
import { ref } from 'vue'
import UiButton from '../../components/UiButton.vue'

const props = defineProps({ state: Object, disabled: Boolean })
const emit = defineEmits(['save'])
const seconds = ref(props.state.wordSeconds || 45)
</script>

<template>
  <form class="settings-form" @submit.prevent="emit('save', { seconds })">
    <label class="field">Время раунда
      <select v-model.number="seconds">
        <option v-for="option in [30, 45, 60, 90, 120, 180]" :key="option" :value="option">{{ option }} с</option>
      </select>
    </label>
    <UiButton variant="primary" icon="check" type="submit" :disabled="disabled">Сохранить</UiButton>
  </form>
</template>
