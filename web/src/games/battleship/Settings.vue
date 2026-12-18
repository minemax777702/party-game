<script setup>
import { ref } from 'vue'
import UiButton from '../../components/UiButton.vue'

const props = defineProps({ state: Object, disabled: Boolean })
const emit = defineEmits(['save'])
const seconds = ref(props.state.fleetSeconds || 30)
</script>

<template>
  <form class="settings-form" @submit.prevent="emit('save', { seconds })">
    <label class="field">Время хода
      <select v-model.number="seconds">
        <option v-for="option in [15, 20, 30, 45, 60]" :key="option" :value="option">{{ option }} с</option>
      </select>
    </label>
    <UiButton variant="primary" icon="check" type="submit" :disabled="disabled">Сохранить</UiButton>
  </form>
</template>
