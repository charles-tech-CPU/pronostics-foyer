<template>
  <form class="guess" @submit.prevent="submit">
    <!-- Foot : le score exact -->
    <template v-if="!match.toWin">
      <input v-model.number="s1" type="number" min="0" max="20" :aria-label="`Buts de ${match.side1}`" />
      <span>–</span>
      <input v-model.number="s2" type="number" min="0" max="20" :aria-label="`Buts de ${match.side2}`" />
    </template>
    <!-- Tennis et LoL : le vainqueur, puis ce que l'autre gagne -->
    <template v-else>
      <select v-model.number="winner" aria-label="Vainqueur">
        <option :value="0" disabled>Vainqueur…</option>
        <option :value="1">{{ match.side1 }}</option>
        <option :value="2">{{ match.side2 }}</option>
      </select>
      <select v-model.number="loser" :aria-label="`Score (${unit})`">
        <option v-for="n in match.toWin" :key="n" :value="n - 1">{{ match.toWin }} – {{ n - 1 }}</option>
      </select>
    </template>
    <button type="submit" class="btn small" :disabled="busy || !valid">{{ prediction ? 'Modifier' : 'Valider' }}</button>
    <button v-if="prediction" type="button" class="btn small ghost" :disabled="busy" @click="$emit('cancel')">Retirer</button>
  </form>
</template>

<script setup>
import { computed, ref } from 'vue'
import { sportOf } from '../sports'

const props = defineProps({
  match: { type: Object, required: true },
  prediction: { type: Object, default: null },
  busy: { type: Boolean, default: false }
})
const emit = defineEmits(['save', 'cancel'])
const unit = computed(() => sportOf(props.match.sport).unit)

const p = props.prediction
const s1 = ref(p ? p.score1 : '')
const s2 = ref(p ? p.score2 : '')
const toWin = props.match.toWin
const winner = ref(p && toWin ? (p.score1 === toWin ? 1 : 2) : 0)
const loser = ref(p && toWin ? Math.min(p.score1, p.score2) : 0)

const valid = computed(() => (toWin ? winner.value > 0 : Number.isInteger(s1.value) && Number.isInteger(s2.value) && s1.value >= 0 && s2.value >= 0))

function submit() {
  if (!valid.value) return
  if (toWin) {
    emit('save', winner.value === 1 ? [toWin, loser.value] : [loser.value, toWin])
  } else {
    emit('save', [s1.value, s2.value])
  }
}
</script>

<style scoped>
.guess { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }
.guess input { width: 3.6em; text-align: center; }
.guess select { max-width: 14em; }
</style>
