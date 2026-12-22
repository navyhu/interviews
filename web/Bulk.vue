<script setup lang="ts">
import {useI18n} from 'vue-i18n'
const {locale}=useI18n()
const emit=defineEmits(['apply'])
</script>
<template>
<div class="bulk">
<button v-for="(label,n) in locale==='en'?['Select all','Clear','Invert']:['全选','全取消','反选']" :key="n" @click="emit('apply',n)">{{label}}</button>
</div>
</template>
