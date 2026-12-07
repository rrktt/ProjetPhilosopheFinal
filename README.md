# Le dîner des philosophes en microservices

Projet Master Informatique — Spring Boot 3 (Java 17), Maven multi-modules, Kafka, ZooKeeper, Docker.

## Structure

| Module | Rôle | Port local |
|---|---|---|
| `monitor-service` | Reçoit `HUNGRY` / `EATING` / `DONE` (HTTP ou Kafka), tableau de bord, détection d'anomalies | 8090 |
| `supervisor-service` | Superviseur central des fourchettes (parties 2 et 3.1/3.2) | 8080 |
| `philosopher-service` | Le philosophe. **Un seul code, 6 modes** (`philosopher.mode`) | 8100 + id |

| `philosopher.mode` | Partie du sujet |
|---|---|
| `spoiled` | 1 – philosophes gâtés (aucune ressource partagée) |
| `supervisor-naive` | 2 – superviseur naïf, une fourchette à la fois (interblocage possible) |
| `supervisor-nolock` | 3.1 – deux fourchettes d'un coup, superviseur **sans** verrou (race condition) |
| `supervisor-lock` | 3.2 – idem **avec** verrou |
| `token` | 3.3 – protocole distribué par jetons, sans superviseur |
| `zookeeper` | 3.4 – verrou distribué ZooKeeper (Curator) |

Conteneurisation : `Dockerfile` et `docker-compose.yml` (Kafka, ZooKeeper, 5 philosophes).
Le rapport est dans `RAPPORT.md`.

## IntelliJ

`File > Open` sur le `pom.xml` à la racine (Open as Project). Les 3 modules sont importés par Maven.
Pour lancer plusieurs philosophes depuis IntelliJ : créer une configuration *Spring Boot* par instance
(ou dupliquer et cocher *Allow multiple instances*) avec les **Program arguments** :

```
--server.port=8100 --philosopher.id=0 --philosopher.mode=token
--server.port=8101 --philosopher.id=1 --philosopher.mode=token
...                                            (jusqu'à l'id 4)
```
Le moniteur (`MonitorApplication`, port 8090) et, pour les modes `supervisor-*`, le superviseur (port 8080) se lancent sans argument.

## Lancer en local (sans Docker)

```bash
scripts/run-local.sh token          # Linux / macOS / Git Bash
scripts\run-local.bat token         # Windows
```
puis ouvrir http://localhost:8090 (tableau de bord : état de chacun, nombre de repas, violations, interblocage).
Modes : `spoiled`, `supervisor-naive`, `supervisor-nolock`, `supervisor-lock`, `token`, `zookeeper`
(ce dernier demande `docker run -p 2181:2181 zookeeper:3.9`).

Observer : `curl localhost:8100/philosopher`, `curl localhost:8100/token/state`, `curl localhost:8080/forks`,
`curl localhost:8090/history`. Les logs de chaque philosophe sont les « traces d'exécution » à analyser.

Jeu de tests pour la partie 2 (failles de la version naïve) : lancer `supervisor-naive` et attendre ;
l'interblocage apparaît quand les 5 philosophes ont pris leur 1ʳᵉ fourchette (le tableau de bord affiche
« interblocage probable »). Pour le provoquer plus vite : `--philosopher.think-min-ms=0 --philosopher.think-max-ms=10`.
Pour la partie 3.1 : `supervisor-nolock` fait monter le compteur de violations (`/forks` et tableau de bord) ;
`supervisor-lock` le laisse à 0.

## Lancer avec Docker (Kafka + ZooKeeper + 5 philosophes)

```bash
MODE=token docker compose up --build          # PowerShell : $env:MODE="token"; docker compose up --build
```
Les événements passent alors par **Kafka** (`TRANSPORT=http` pour revenir à HTTP). Changer de mode = relancer avec un autre `MODE`.
Simuler une panne : `docker compose stop philosopher-3` puis `docker compose start philosopher-3`.

## Tests

```bash
mvn verify
```
- `supervisor-service` : `ForkTableTest` (race condition sans verrou / exclusion avec verrou, concurrence), `ForkControllerTest` (intégration HTTP).
- `monitor-service` : `MonitorServiceTest`.
- `philosopher-service` : `TokenNodeTest` (unitaire, JUnit 5 + Mockito), `TokenProtocolConcurrencyTest` (concurrence : 5 philosophes simultanés),
  `TokenControllerTest` et `PhilosopherApplicationTest` (intégration Spring Boot).
