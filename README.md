# Pronostics du foyer

Pronostics entre les membres du foyer sur les matchs de **foot**, de **tennis** et de **LoL**, lus dans les trois
applis de résultats (`foot-results`, `tennis-results`, `lol-results`) par leur API. Chacun choisit son profil,
pronostique avant le coup d'envoi, et un tableau de bord compte les bons et les mauvais pronostics, sport par sport.
Backend Java 21 / Spring Boot 3, frontend Vue 3 + Vite, base PostgreSQL.

Ports : backend **8092**, front **8192** (nginx) ; HTTPS via Tailscale : **8392** et **8292** ; en dev, Vite sur 5183.

## 1. Principe

- **Profils** : un nom par personne, sans mot de passe, retenu par le navigateur.
- **Ce qu'on pronostique** :
  - **foot** : le score exact (ex. 2 – 1) ;
  - **tennis** : le vainqueur et le score en sets. Le format vient du tournoi : 3 sets gagnants en Grand Chelem
    (hors qualifications) et aux Next Gen ATP Finals, 2 ailleurs ;
  - **LoL** : le vainqueur et le score en manches, selon le format du match (BO1, BO3, BO5). Les BO2, qui
    peuvent finir 1 – 1, ne sont pas proposés.
- **Points** :
  - 0 pour un mauvais vainqueur ;
  - 1 pour le bon vainqueur avec un score faux ;
  - 3 pour le score exact.

  Au foot, trouver le bon 1/N/2 rapporte le point, match nul compris. Le barème se change dans **Réglages**
  (table `scoring_rule`). Les points se calculent à la lecture : un changement vaut aussi pour les pronostics
  déjà notés.
- **Verrouillage** : un pronostic se ferme au **coup d'envoi** (foot et LoL : date et heure de l'appli source,
  heure de Paris ; sans heure, dès le début de la journée). L'appli tennis n'a **pas d'horaire** de match : le
  pronostic reste possible tant que le résultat n'est pas saisi. Juste avant de l'accepter, le serveur relit le
  match dans tennis-results. Limite assumée : entre la fin réelle du match et sa saisie, un pronostic reste
  possible.
- **Abandon, forfait** : le bon vainqueur rapporte son point ; le score exact est impossible.
- **Tableau de bord** : une colonne par sport (tennis, foot, LoL) et une colonne total, par profil :
  « 17 pronostics, 15 bons, 2 faux, dont 4 scores exacts » (les bons comprennent les scores exacts), avec les
  points et les pronostics en attente. Les profils sont classés par points.

## 2. Synchronisation avec les applis de résultats

Toutes les 10 minutes (et sur « Relire maintenant » dans Réglages, ou `POST /api/sync`), pour chaque appli :

1. les matchs à jouer d'aujourd'hui à J+7 sont recopiés (table `match`) ;
2. les matchs déjà recopiés et pas encore joués sont relus : leur résultat arrive, et les pronostics sont notés.
   Un score corrigé dans la source renote les pronostics.

Une appli en panne n'empêche pas les deux autres ; son état est affiché dans Réglages. Les applis sources ne sont
jamais modifiées : seulement des `GET`.

| Appli | Matchs à venir | Résultats |
|---|---|---|
| foot-results | `GET /api/matches/upcoming` (paginé, trié par date) | `GET /api/matches?competitionId=` |
| lol-results | `GET /api/matches?status=SCHEDULED&from=` | `GET /api/matches/{id}` |
| tennis-results | `GET /api/tournaments`, puis `GET /api/tournaments/{id}/matches` (tournois en cours ou de la semaine) | idem |

Les équipes pas encore connues (« A DETERMINER (1) », « TBD »), les byes et les poules (ATP Finals) ne sont pas
proposés. La Coupe Davis (rencontres par équipes) non plus.

Testé contre les vraies applis le 27/12/2026 : 121 matchs de foot sur 7 jours. Aucun en LoL (la LEC reprend le
15 janvier) ni en tennis (saison 2027 pas encore saisie).

## 3. Configuration (variables d'environnement)

| Variable | Défaut | Rôle |
|---|---|---|
| `DB_HOST`, `DB_NAME`, `DB_USER`, `DB_PASSWORD` | localhost, pronostics_foyer, pronostics_user, pronostics_password | Base PostgreSQL |
| `LOL_API_URL` | `http://lol-backend:8080/api` | API de lol-results (réseau Docker) |
| `FOOT_API_URL` | `http://foot-backend:8081/api` | API de foot-results |
| `TENNIS_API_URL` | `http://tennis-backend:8082/api` | API de tennis-results |
| `SYNC_ENABLED` | true | Synchronisation automatique |
| `SYNC_INTERVAL` | PT10M | Délai entre deux synchronisations |
| `SYNC_HORIZON_DAYS` | 7 | Matchs proposés jusqu'à J+N |
| `CORS_ALLOWED_ORIGINS` | Vite 5183, nginx 8192, Tailscale | Origines autorisées |

## 4. API

| Méthode | URL | Description |
|---|---|---|
| GET / POST | `/api/players` | Profils : liste / création (`{"name"}`) |
| GET | `/api/players/{id}/open-matches?sport=FOOT\|TENNIS\|LOL` | Matchs à pronostiquer, avec le pronostic du profil |
| GET | `/api/players/{id}/predictions` | Tous ses pronostics, résultat et points |
| PUT / DELETE | `/api/players/{id}/predictions/{matchId}` | Pronostiquer (`{"score1", "score2"}`) / retirer, avant le coup d'envoi |
| GET | `/api/dashboard` | Tableau de bord de tous les profils |
| GET / PUT | `/api/scoring` | Barème (`{"WRONG": 0, "WINNER": 1, "EXACT": 3}`) |
| GET / POST | `/api/sync` | État des trois sources / synchroniser maintenant |

## 5. Lancer en local

```bash
cd backend
mvn spring-boot:test-run      # PostgreSQL temporaire, rien à installer (effacé à l'arrêt)
# ou, avec un PostgreSQL installé : mvn spring-boot:run
```

Les sources par défaut sont les noms Docker du serveur ; en local, les pointer vers le serveur via Tailscale :
`LOL_API_URL=https://serveur-foyer.tail0af124.ts.net:8380/api` (8381 pour le foot, 8382 pour le tennis).

```bash
cd frontend
npm install
npm run dev                   # http://localhost:5183
```

## 6. Serveur

```sql
CREATE USER pronostics_user WITH PASSWORD '...';
CREATE DATABASE pronostics_foyer OWNER pronostics_user;
```

Dans le `docker-compose.yml` du serveur, sur le même réseau que les applis de résultats :

```yaml
  pronostics-backend:
    build: ./pronostics-foyer/backend
    container_name: pronostics-backend
    restart: unless-stopped
    mem_limit: 512m
    ports: ["8092:8092"]
    environment:
      DB_HOST: <hote postgres>
      DB_PASSWORD: <mot de passe>
  pronostics-frontend:
    build: ./pronostics-foyer/frontend
    container_name: pronostics-frontend
    restart: unless-stopped
    ports: ["8192:80"]
```

```bash
sudo tailscale serve --bg --https=8392 http://localhost:8092
sudo tailscale serve --bg --https=8292 http://localhost:8192
```

## 7. Qualité

- `mvn verify` : formatage Spotless (`mvn spotless:apply` pour corriger), tests sur un vrai PostgreSQL embarqué
  (sources et horloge simulées), couverture JaCoCo.
- `npm run lint` et `npm run build` côté frontend.
- GitHub Actions (`.github/workflows/ci.yml`) : les deux, puis SonarQube Cloud si le secret `SONAR_TOKEN` existe.

## Structure du repo

```
backend/   Spring Boot : source/ (clients des 3 applis), service/ (synchro, pronostics, tableau de bord), web/
frontend/  Vue 3 : À pronostiquer, Mes pronostics, Tableau de bord, Réglages
```
