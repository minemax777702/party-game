<script setup>
import Icon from './Icon.vue'
defineProps({
  title: String,
  message: String,
  icon: String,
  variant: { type: String, default: 'empty' },
  panel: Boolean
})
</script>
<template>
  <section :class="[panel ? 'panel empty-screen' : 'empty-state', 'status-' + variant]" :role="variant === 'error' ? 'alert' : 'status'" :aria-busy="variant === 'loading'">
    <Icon v-if="icon" :name="icon" size="32"/>
    <h1 v-if="title">{{ title }}</h1>
    <p v-if="message">{{ message }}</p>
    <slot/>
  </section>
</template>
