<template>
  <h1>Réglages</h1>
  <section class="card">
    <h2>Barème</h2>
    <p class="muted">Vaut pour tous les profils, et aussi pour les pronostics déjà notés.</p>
    <form class="scoring" @submit.prevent="saveScoring">
      <label v-for="(label, key) in OUTCOMES" :key="key">
        <span>{{ label }}</span>
        <input v-model.number="points[key]" type="number" min="-100" max="100" />
      </label>
      <button type="submit" class="btn" :disabled="saving">Enregistrer</button>
      <span v-if="saved" class="ok small">Enregistré</span>
    </form>
  </section>

  <section class="card">
    <h2>Applis de résultats</h2>
    <p class="muted">Lues toutes les 10 minutes : les matchs des 7 prochains jours et les résultats des matchs pronostiqués.</p>
    <ul class="sources">
      <li v-for="s in sources" :key="s.sport">
        <strong>{{ s.label }}</strong>
        <span v-if="!s.at" class="muted"> : pas encore lue</span>
        <span v-else-if="s.ok"> : lue {{ when(s.at) }}, {{ s.upcoming }} match{{ s.upcoming > 1 ? 's' : '' }} à venir, {{ s.finished }} résultat{{ s.finished > 1 ? 's' : '' }}</span>
        <span v-else class="error"> : {{ s.error }} ({{ when(s.at) }})</span>
      </li>
    </ul>
    <button type="button" class="btn" :disabled="syncing" @click="syncNow">{{ syncing ? 'Lecture en cours…' : 'Relire maintenant' }}</button>
  </section>
  <p v-if="error" class="error" role="alert">{{ error }}</p>
</template>

<script setup>
import { reactive, ref } from 'vue'
import api, { errorMessage } from '../services/api'
import { OUTCOMES } from '../sports'

const points = reactive({})
const sources = ref([])
const saving = ref(false)
const saved = ref(false)
const syncing = ref(false)
const error = ref('')
const format = new Intl.DateTimeFormat('fr-FR', { dateStyle: 'short', timeStyle: 'short', timeZone: 'Europe/Paris' })
const when = iso => format.format(new Date(iso))

async function load() {
  try {
    const [p, s] = await Promise.all([api.getScoring(), api.getSync()])
    Object.assign(points, p)
    sources.value = s
  } catch (e) {
    error.value = errorMessage(e)
  }
}
async function saveScoring() {
  saving.value = true
  saved.value = false
  error.value = ''
  try {
    Object.assign(points, await api.setScoring({ ...points }))
    saved.value = true
  } catch (e) {
    error.value = errorMessage(e)
  } finally {
    saving.value = false
  }
}
async function syncNow() {
  syncing.value = true
  error.value = ''
  try {
    sources.value = await api.syncNow()
  } catch (e) {
    error.value = errorMessage(e)
  } finally {
    syncing.value = false
  }
}
void load()
</script>

<style scoped>
.card { margin-bottom: 16px; }
.scoring { display: flex; gap: 14px; align-items: flex-end; flex-wrap: wrap; }
.scoring label { display: flex; flex-direction: column; gap: 4px; }
.scoring input { width: 6em; }
.sources { padding-left: 18px; }
</style>
