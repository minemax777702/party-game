<script setup>
import Icon from './Icon.vue'
defineProps({ variant: {type:String,default:'secondary'}, icon: String, label: String, disabled: Boolean, type: {type:String,default:'button'} })
</script>
<template>
  <button :type="type" class="ui-button" :class="'ui-button--'+variant" :disabled="disabled" :aria-label="label" :title="label">
    <Icon v-if="icon" :name="icon" :size="variant==='icon'?20:19"/>
    <slot/>
  </button>
</template>
