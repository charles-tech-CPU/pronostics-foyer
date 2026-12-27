<template>
  <div class="tally">
    <strong class="points">{{ tally.points }} pt{{ Math.abs(tally.points) > 1 ? 's' : '' }}</strong>
    <span>{{ tally.predictions }} pronostic{{ s(tally.predictions) }}, {{ tally.good }} bon{{ s(tally.good) }}, {{ tally.wrong }} faux, dont {{ tally.exact }} score{{ s(tally.exact) }} exact{{ s(tally.exact) }}</span>
    <span v-if="tally.pending" class="muted small">+ {{ tally.pending }} en attente</span>
  </div>
</template>

<script setup>
defineProps({ tally: { type: Object, required: true } })
const s = n => (n > 1 ? 's' : '')
</script>

<style scoped>
.tally { display: flex; flex-direction: column; gap: 2px; font-size: 0.88rem; min-width: 150px; }
.points { font-size: 1.05rem; }
</style>
