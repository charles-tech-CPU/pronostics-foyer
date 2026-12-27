import { api, data } from './http'

export { errorMessage } from './http'

export default {
  getPlayers: () => api.get('/players').then(data),
  createPlayer: name => api.post('/players', { name }).then(data),
  getOpenMatches: (playerId, sport) => api.get(`/players/${playerId}/open-matches`, { params: sport ? { sport } : {} }).then(data),
  getPredictions: playerId => api.get(`/players/${playerId}/predictions`).then(data),
  predict: (playerId, matchId, score1, score2) => api.put(`/players/${playerId}/predictions/${matchId}`, { score1, score2 }).then(data),
  cancel: (playerId, matchId) => api.delete(`/players/${playerId}/predictions/${matchId}`),
  getDashboard: () => api.get('/dashboard').then(data),
  getScoring: () => api.get('/scoring').then(data),
  setScoring: points => api.put('/scoring', points).then(data),
  getSync: () => api.get('/sync').then(data),
  // La synchronisation interroge les trois applis de resultats : plus de marge
  syncNow: () => api.post('/sync', null, { timeout: 120_000 }).then(data)
}
