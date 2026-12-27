export const SPORTS = [
  { id: 'FOOT', label: 'Foot', icon: '⚽', unit: 'buts' },
  { id: 'TENNIS', label: 'Tennis', icon: '🎾', unit: 'sets' },
  { id: 'LOL', label: 'LoL', icon: '🎮', unit: 'manches' }
]
export const sportOf = id => SPORTS.find(s => s.id === id)

export const OUTCOMES = {
  WRONG: 'Mauvais vainqueur',
  WINNER: 'Bon vainqueur',
  EXACT: 'Score exact'
}

const dayFormat = new Intl.DateTimeFormat('fr-FR', { weekday: 'long', day: 'numeric', month: 'long', timeZone: 'Europe/Paris' })
const timeFormat = new Intl.DateTimeFormat('fr-FR', { hour: '2-digit', minute: '2-digit', timeZone: 'Europe/Paris' })
export const day = iso => (iso ? dayFormat.format(new Date(iso)) : 'Sans horaire (tennis)')
export const time = iso => (iso ? timeFormat.format(new Date(iso)) : '')

// "Champions : 2 – 1 · LEC" etc.
export const score = (a, b) => `${a} – ${b}`
