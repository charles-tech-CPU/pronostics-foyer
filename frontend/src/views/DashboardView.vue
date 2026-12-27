<template>
  <h1>Tableau de bord</h1>
  <p class="muted">Pour chaque profil : les pronostics notés (« bons » comprend les scores exacts), puis les points selon le barème des Réglages.</p>
  <p v-if="loading" class="muted">Chargement…</p>
  <p v-if="error" class="error" role="alert">{{ error }}</p>
  <div v-if="board.length" class="scroll">
    <table class="table">
      <thead>
        <tr>
          <th>Profil</th>
          <th v-for="s in COLUMNS" :key="s.id">{{ s.icon }} {{ s.label }}</th>
          <th>Total</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="(p, i) in board" :key="p.playerId" :class="{ me: p.playerId === profile.id }">
          <th scope="row">{{ i + 1 }}. {{ p.name }}</th>
          <td v-for="s in COLUMNS" :key="s.id"><TallyCell :tally="p.sports[s.id]" /></td>
          <td class="total"><TallyCell :tally="p.total" /></td>
        </tr>
      </tbody>
    </table>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import TallyCell from '../components/TallyCell.vue'
import { profile } from '../profile'
import api, { errorMessage } from '../services/api'
import { sportOf } from '../sports'

// Colonnes dans l'ordre demande : tennis, foot, LoL, puis le total
const COLUMNS = ['TENNIS', 'FOOT', 'LOL'].map(sportOf)

const board = ref([])
const loading = ref(true)
const error = ref('')

async function load() {
  try {
    board.value = await api.getDashboard()
  } catch (e) {
    error.value = errorMessage(e)
  } finally {
    loading.value = false
  }
}
void load()
</script>

<style scoped>
.scroll { overflow-x: auto; }
tr.me th { color: var(--accent); }
.total { background: var(--soft); }
</style>
