<template>
  <section class="card picker">
    <h1>Qui pronostique ?</h1>
    <p v-if="error" class="error">{{ error }}</p>
    <div class="players">
      <button v-for="p in players" :key="p.id" type="button" class="btn big" @click="$emit('pick', p)">{{ p.name }}</button>
    </div>
    <form class="row" @submit.prevent="create">
      <input v-model="name" maxlength="30" placeholder="Nouveau profil" aria-label="Nom du nouveau profil" />
      <button type="submit" class="btn" :disabled="!name.trim()">Créer</button>
    </form>
  </section>
</template>

<script setup>
import { ref } from 'vue'
import api, { errorMessage } from '../services/api'

const emit = defineEmits(['pick'])
const players = ref([])
const name = ref('')
const error = ref('')

async function load() {
  try {
    players.value = await api.getPlayers()
  } catch (e) {
    error.value = errorMessage(e)
  }
}
async function create() {
  error.value = ''
  try {
    emit('pick', await api.createPlayer(name.value.trim()))
  } catch (e) {
    error.value = errorMessage(e)
  }
}
void load()
</script>

<style scoped>
.picker { max-width: 460px; margin: 40px auto; text-align: center; }
.players { display: flex; flex-wrap: wrap; gap: 10px; justify-content: center; margin: 18px 0; }
.big { font-size: 1.1rem; padding: 12px 22px; }
.row { display: flex; gap: 8px; justify-content: center; }
</style>
