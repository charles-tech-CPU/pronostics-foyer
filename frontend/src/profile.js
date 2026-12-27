// Profil choisi sur cet appareil (garde dans le navigateur) : chacun pronostique sous son nom.
import { ref, watch } from 'vue'

const KEY = 'pronostics-profil'
const saved = JSON.parse(localStorage.getItem(KEY) || 'null')

export const profile = ref(saved)
watch(profile, p => localStorage.setItem(KEY, JSON.stringify(p)))
