<template>
  <h1>Mes pronostics</h1>
  <div class="tabs" role="tablist">
    <button v-for="t in TABS" :key="t.id" type="button" role="tab" class="tab" :class="{ active: sport === t.id }" :aria-selected="sport === t.id" @click="sport = t.id">{{ t.label }}</button>
  </div>
  <p v-if="loading" class="muted">Chargement…</p>
  <p v-if="error" class="error" role="alert">{{ error }}</p>
  <p v-if="!loading && !shown.length" class="muted">Aucun pronostic ici pour l'instant.</p>
  <table v-if="shown.length" class="table">
    <thead>
      <tr><th>Match</th><th>Mon pronostic</th><th>Résultat</th><th>Points</th></tr>
    </thead>
    <tbody>
      <tr v-for="l in shown" :key="l.match.id" :class="l.outcome?.toLowerCase()">
        <td>
          <div>{{ sportOf(l.match.sport).icon }} <strong>{{ l.match.side1 }}</strong> – <strong>{{ l.match.side2 }}</strong></div>
          <div class="muted small">{{ l.match.competition }}<template v-if="l.match.round"> · {{ l.match.round }}</template><template v-if="l.match.kickoff"> · {{ day(l.match.kickoff) }} {{ time(l.match.kickoff) }}</template></div>
        </td>
        <td class="num">{{ l.prediction.score1 }} – {{ l.prediction.score2 }}</td>
        <td>
          <template v-if="l.match.status === 'FINISHED'">
            <span class="num">{{ l.match.score1 }} – {{ l.match.score2 }}</span>
            <span v-if="!l.match.exactKnown" class="muted small"> (abandon ou forfait)</span>
            <div class="small badge">{{ OUTCOMES[l.outcome] }}</div>
          </template>
          <span v-else class="muted">{{ l.match.locked ? 'En cours ou en attente du résultat' : 'À venir' }}</span>
        </td>
        <td class="num">{{ l.points ?? '' }}</td>
      </tr>
    </tbody>
  </table>
</template>

<script setup>
import { computed, ref } from 'vue'
import { profile } from '../profile'
import api, { errorMessage } from '../services/api'
import { OUTCOMES, SPORTS, day, sportOf, time } from '../sports'

const TABS = [{ id: '', label: 'Tous' }, ...SPORTS.map(s => ({ id: s.id, label: `${s.icon} ${s.label}` }))]
const lines = ref([])
const loading = ref(true)
const error = ref('')
const sport = ref('')
const shown = computed(() => lines.value.filter(l => !sport.value || l.match.sport === sport.value))

async function load() {
  try {
    lines.value = await api.getPredictions(profile.value.id)
  } catch (e) {
    error.value = errorMessage(e)
  } finally {
    loading.value = false
  }
}
void load()
</script>

<style scoped>
tr.exact td:first-child { box-shadow: inset 4px 0 var(--good); }
tr.winner td:first-child { box-shadow: inset 4px 0 #f0b429; }
tr.wrong td:first-child { box-shadow: inset 4px 0 var(--bad); }
.badge { font-weight: 700; }
</style>
