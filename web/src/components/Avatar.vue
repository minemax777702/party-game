<script setup>
import Icon from './Icon.vue'
import { computed } from 'vue'
const props = defineProps({ value: Number, name: String })
const icons = ['star','bolt','moon','sun','heart','diamond','flame','orbit']
const icon = computed(() => icons[props.value] || icons[0])
</script>
<template><span class="avatar" :data-avatar="value ?? 0"><Icon :name="icon" size="21"/></span></template>
