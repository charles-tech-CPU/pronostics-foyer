<template>
  <h1>À pronostiquer</h1>
  <p class="muted">Les matchs des 7 prochains jours, lus dans les applis de résultats. Un pronostic se ferme au coup d'envoi (au tennis, qui n'a pas d'horaire, quand le résultat est saisi).</p>

  <div class="tabs" role="tablist">
    <button v-for="t in TABS" :key="t.id" type="button" role="tab" class="tab" :class="{ active: sport === t.id }" :aria-selected="sport === t.id" @click="sport = t.id">{{ t.label }}</button>
  </div>
  <div class="filters">
    <select v-model="competition" aria-label="Compétition">
      <option value="">Toutes les compétitions ({{ forSport.length }})</option>
      <option v-for="c in competitions" :key="c.name" :value="c.name">{{ c.name }} ({{ c.count }})</option>
    </select>
    <input v-model="query" placeholder="Chercher une équipe, un joueur…" aria-label="Chercher" />
    <label class="check"><input v-model="onlyTodo" type="checkbox" /> Sans pronostic seulement</label>
  </div>

  <p v-if="loading" class="muted">Chargement…</p>
  <p v-if="error" class="error" role="alert">{{ error }}</p>
  <p v-if="!loading && !error && !shown.length" class="muted">Aucun match à pronostiquer ici pour l'instant.</p>

  <section v-for="g in groups" :key="g.day" class="day">
    <h2>{{ g.day }}</h2>
    <ul class="matches">
      <li v-for="l in g.lines" :key="l.match.id" class="card match" :class="{ done: l.prediction }">
        <div class="meta">
          <span>{{ sportOf(l.match.sport).icon }} {{ l.match.competition }}</span>
          <span v-if="l.match.round" class="muted"> · {{ l.match.round }}</span>
          <span v-if="l.match.kickoff" class="time">{{ time(l.match.kickoff) }}</span>
          <span v-if="l.match.toWin" class="muted"> · {{ l.match.toWin }} {{ sportOf(l.match.sport).unit }} gagnant{{ l.match.toWin > 1 ? 's' : '' }}</span>
        </div>
        <div class="sides"><strong>{{ l.match.side1 }}</strong> <span class="muted">contre</span> <strong>{{ l.match.side2 }}</strong></div>
        <GuessForm :match="l.match" :prediction="l.prediction" :busy="busy === l.match.id" @save="s => save(l, s)" @cancel="cancel(l)" />
        <p v-if="l.prediction" class="small ok">Ton pronostic : {{ l.prediction.score1 }} – {{ l.prediction.score2 }}</p>
        <p v-if="lineError[l.match.id]" class="small error">{{ lineError[l.match.id] }}</p>
      </li>
    </ul>
  </section>
</template>

<script setup>
import { computed, reactive, ref } from 'vue'
import GuessForm from '../components/GuessForm.vue'
import { profile } from '../profile'
import api, { errorMessage } from '../services/api'
import { SPORTS, day, sportOf, time } from '../sports'

const TABS = [{ id: '', label: 'Tous' }, ...SPORTS.map(s => ({ id: s.id, label: `${s.icon} ${s.label}` }))]
const lines = ref([])
const loading = ref(true)
const error = ref('')
const sport = ref('')
const competition = ref('')
const query = ref('')
const onlyTodo = ref(false)
const busy = ref(null)
const lineError = reactive({})

const forSport = computed(() => lines.value.filter(l => !sport.value || l.match.sport === sport.value))
const competitions = computed(() => {
  const counts = new Map()
  forSport.value.forEach(l => counts.set(l.match.competition, (counts.get(l.match.competition) ?? 0) + 1))
  return [...counts].map(([name, count]) => ({ name, count })).sort((a, b) => a.name.localeCompare(b.name))
})
const shown = computed(() => {
  const q = query.value.trim().toLowerCase()
  return forSport.value.filter(l =>
    (!competition.value || l.match.competition === competition.value) &&
    (!onlyTodo.value || !l.prediction) &&
    (!q || `${l.match.side1} ${l.match.side2} ${l.match.competition}`.toLowerCase().includes(q)))
})
const groups = computed(() => {
  const byDay = new Map()
  shown.value.forEach(l => {
    const d = day(l.match.kickoff)
    if (!byDay.has(d)) byDay.set(d, [])
    byDay.get(d).push(l)
  })
  return [...byDay].map(([d, ls]) => ({ day: d, lines: ls }))
})

async function load() {
  try {
    lines.value = await api.getOpenMatches(profile.value.id)
  } catch (e) {
    error.value = errorMessage(e)
  } finally {
    loading.value = false
  }
}

function replace(updated) {
  const i = lines.value.findIndex(l => l.match.id === updated.match.id)
  if (i >= 0) lines.value[i] = updated
}
async function save(line, [s1, s2]) {
  busy.value = line.match.id
  delete lineError[line.match.id]
  try {
    replace(await api.predict(profile.value.id, line.match.id, s1, s2))
  } catch (e) {
    lineError[line.match.id] = errorMessage(e)
  } finally {
    busy.value = null
  }
}
async function cancel(line) {
  busy.value = line.match.id
  try {
    await api.cancel(profile.value.id, line.match.id)
    replace({ ...line, prediction: null })
  } catch (e) {
    lineError[line.match.id] = errorMessage(e)
  } finally {
    busy.value = null
  }
}
void load()
</script>

<style scoped>
.day h2 { text-transform: capitalize; font-size: 1.05rem; margin: 20px 0 8px; }
.matches { list-style: none; padding: 0; margin: 0; display: grid; gap: 8px; grid-template-columns: repeat(auto-fill, minmax(320px, 1fr)); }
.match { display: flex; flex-direction: column; gap: 6px; }
.match.done { border-color: var(--good); }
.meta { font-size: 0.85rem; }
.time { margin-left: 6px; font-weight: 700; }
.sides { font-size: 1.02rem; }
</style>
