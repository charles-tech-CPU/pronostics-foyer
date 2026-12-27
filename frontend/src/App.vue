<template>
  <nav class="topbar">
    <span class="brand">🎯 Pronostics</span>
    <template v-if="profile">
      <router-link to="/" class="nav-link" exact-active-class="active">À pronostiquer</router-link>
      <router-link to="/mes-pronostics" class="nav-link" active-class="active">Mes pronostics</router-link>
      <router-link to="/tableau-de-bord" class="nav-link" active-class="active">Tableau de bord</router-link>
      <router-link to="/reglages" class="nav-link" active-class="active">Réglages</router-link>
      <button type="button" class="who" title="Changer de profil" @click="profile = null">{{ profile.name }} ✕</button>
    </template>
  </nav>
  <main>
    <PlayerPicker v-if="!profile" @pick="p => (profile = p)" />
    <router-view v-else :key="`${profile.id}-${$route.fullPath}`" />
  </main>
</template>

<script setup>
import PlayerPicker from './components/PlayerPicker.vue'
import { profile } from './profile'
</script>
