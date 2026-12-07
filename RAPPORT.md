# Rapport technique — Le dîner des philosophes en microservices

> Binôme : _noms_ — Master Informatique. Les sections marquées **[À COMPLÉTER]** demandent vos propres mesures et traces
> (lancez les scénarios du README, copiez 10-15 lignes de logs significatives et commentez-les).

## 1. Architecture

```
philosopher-0..N-1  --(HTTP | Kafka: topic philosopher-events)-->  monitor-service  --> tableau de bord
        |  \__ mode supervisor-*  --HTTP-->  supervisor-service (état des fourchettes)
        |  \__ mode token         --HTTP--> les autres philosophes (REQUEST / RELEASE / TOKEN)
        |  \__ mode zookeeper     --------> ZooKeeper (verrous /philosophers/forks/<i>)
```
Un seul `philosopher-service` : la boucle de vie (penser → faim → manger) est identique, seule la `ForkStrategy` change selon `philosopher.mode`
(patron *Strategy*). Choix de simplicité : un seul code à maintenir, comparaison des modes à boucle identique.

Le moniteur reçoit les événements estampillés par l'**horloge logique locale** du philosophe (Lamport) et reconstruit l'historique de chacun
(`/history/{id}` trié par horloge). Il détecte aussi deux anomalies : une fourchette « mangeant » pour deux philosophes (violation d'exclusion mutuelle)
et l'interblocage probable (tous affamés, plus d'événement depuis 15 s). L'émission est synchrone et `DONE` précède la restitution des fourchettes,
ce qui rend la détection de violations fiable.

## 2. Philosophes gâtés (partie 1)
Aucune ressource partagée : tout le monde mange quand il veut. Sert de référence pour le tableau de bord et les horloges.

## 3. Superviseur naïf (partie 2) — failles recensées
Protocole : `GET /forks/i/available` puis `POST /forks/i/take` pour F_i, puis idem pour F_(i+1). Le superviseur ne contrôle rien d'autre.
1. **Interblocage** : si les N philosophes prennent F_i en même temps, chacun attend F_(i+1) tenue par son voisin : attente circulaire. Reproductible
   (la pause `pause-between-forks-ms` élargit la fenêtre) ; le moniteur affiche « interblocage probable ». **[À COMPLÉTER : trace]**
2. **Non-atomicité** : « libre ? » puis « prends » sont deux requêtes ; entre les deux, un voisin peut prendre la fourchette (le `take` échoue alors et le philosophe redemande).
   Dans `ForkTable.take` le test et l'affectation ne sont eux-mêmes pas atomiques.
3. **Pas de libération sur panne** : un philosophe qui tombe en tenant une fourchette la bloque pour toujours (pas de bail/expiration).
4. **Famine possible** : aucune file d'attente, le philosophe réessaie au hasard ; un voisin peut gagner systématiquement.
5. **Point unique de défaillance** : le superviseur.

## 4. Section critique (partie 3.1 / 3.2)
Le philosophe demande les deux fourchettes en un appel. **Sans verrou** (`acquireBothNoLock`), deux requêtes simultanées passent toutes les deux le test « F_i et F_(i+1) libres ? »
avant que l'une ne réserve : la fourchette commune est attribuée deux fois (compteur `violations`, test `ForkTableTest.withoutLockTwoNeighboursCanGetTheSameFork`).
**Avec verrou** (`ReentrantLock` autour du test + réservation), l'opération est atomique : exactement un des deux voisins réussit.
Le verrou supprime la violation d'exclusion mutuelle et l'interblocage (réservation « tout ou rien »), mais pas la famine : un voisin peut perdre indéfiniment (réessais aléatoires).

## 5. Protocole distribué par jetons (partie 3.3)
Code : `TokenNode` (Java pur, réseau abstrait par `Network`), exposé en HTTP par `TokenController`.

**Règle d'attribution des fourchettes.** Le philosophe i a besoin de F_i et F_((i+1) mod N). Le protocole est générique : n'importe quel couple convient.
**Jetons.** Un jeton par fourchette ; au départ P_i détient le jeton de F_i. Le jeton passe de main en main, jamais dupliqué.
**Messages** : `REQUEST(demandeur, ts, fourchettes)` diffusé à tous quand on a faim ; `RELEASE(demandeur, ts)` diffusé après le repas ; `TOKEN(fourchette, version)` envoyé directement au bénéficiaire.
**Règle de transfert.** Chacun mémorise les requêtes en attente (`pending`). Dès qu'un événement survient (requête, release, jeton reçu, fin de repas), tout détenteur d'un jeton qui ne mange pas avec
l'envoie à la requête en attente la plus prioritaire parmi celles qui le demandent. Priorité = (ts de Lamport, identifiant) : ordre total. On mange dès qu'on détient les deux jetons ; un repas n'est jamais interrompu.

**Propriétés.**
- *Exclusion mutuelle* : un seul exemplaire de chaque jeton. Pendant un transfert, le jeton reste dans la boîte d'envoi de l'expéditeur jusqu'à l'acquittement HTTP ; le récepteur ignore un jeton dont la version est ≤ à celle déjà vue (doublons).
- *Pas d'interblocage* : soit R* la requête minimale pour l'ordre (ts, id). Personne n'est prioritaire sur R*, donc aucun détenteur ne lui retire un jeton et tous ceux qui connaissent R* lui envoient les jetons qu'ils ont ; R* finit par manger, puis disparaît (RELEASE) et la suivante devient minimale. Il n'y a pas d'attente circulaire car l'attente est ordonnée par une priorité totale.
- *Pas de famine / équité* : ordre FIFO sur l'horloge de Lamport. Une requête n'est précédée que par au plus N−1 autres (une par philosophe), l'attente est bornée.
- *Messages concurrents / retards / pertes* : boîte d'envoi avec renvoi toutes les secondes jusqu'à acquittement ; timeouts HTTP courts (300 ms connexion, 1 s lecture) ; traitements idempotents
  (requête déjà connue ignorée, `RELEASE` mémorisé pour rejeter une requête « fantôme » arrivée après sa libération, jeton dédoublonné par version).

**Limites assumées.** Pas de tolérance à la panne d'un philosophe détenteur de jetons (ils disparaissent : il faudrait un mécanisme de régénération/élection) ; diffusion à tous donc 2(N−1) messages par repas ; pas de réémission en cas de redémarrage d'un pair (état en mémoire).

## 6. Comparaison avec ZooKeeper (partie 3.4)
`ZookeeperForkStrategy` : un verrou Curator `InterProcessMutex` par fourchette, pris ensemble par `InterProcessMultiLock` **dans l'ordre croissant des numéros** (hiérarchie des ressources : sans cet ordre, P_(N-1) prenant F_(N-1) puis F_0 recréerait une attente circulaire).

| | Protocole à jetons maison | ZooKeeper |
|---|---|---|
| Coordination | pair à pair, aucun composant central | ensemble ZooKeeper (centralisé logiquement, répliqué) |
| Messages / repas | 2(N−1) diffusions + jetons | quelques écritures/notifications sur les znodes |
| Équité | FIFO global (Lamport) | FIFO par verrou (nœuds séquentiels), pas global entre verrous |
| Interblocage | évité par priorité totale | évité par l'ordre de prise des verrous |
| Panne d'un philosophe | jetons perdus → blocage | nœud éphémère supprimé à l'expiration de session → verrou libéré automatiquement |
| Code à écrire / à tester | beaucoup (protocole, retransmissions) | très peu |
| Dépendance | aucune | cluster ZooKeeper à exploiter (point de défaillance si non répliqué) |
| Intérêt pédagogique | comprend le protocole | outil de production |

Conclusion : ZooKeeper est plus simple et plus robuste aux pannes grâce aux sessions/nœuds éphémères ; le protocole maison supprime la dépendance externe et montre le mécanisme, mais doit gérer lui-même pertes et pannes. **[À COMPLÉTER : mesures de débit (repas/min) des deux modes avec les mêmes durées]**

## 7. Stratégie de tests (partie 4)
| Type | Classe | Ce qui est vérifié |
|---|---|---|
| Unitaire (JUnit 5, Mockito) | `TokenNodeTest` | diffusion de la requête, priorité (ts puis id), jeton conservé pendant le repas, doublons et requêtes périmées ignorés, horloge de Lamport |
| Unitaire | `MonitorServiceTest`, `ForkTableTest` | détection de violations, reconstruction d'historique, tout-ou-rien |
| Intégration (Spring Boot) | `ForkControllerTest`, `TokenControllerTest`, `PhilosopherApplicationTest` | API HTTP réelle / MockMvc, mémorisation des requêtes, transfert du jeton |
| Concurrence | `ForkTableTest`, `TokenProtocolConcurrencyTest` | jamais deux utilisateurs d'une même fourchette ; tous les repas servis |

**Ce que les tests établissent / n'établissent pas.** Ils montrent l'absence de violation, d'interblocage et de famine *sur les exécutions testées* (entrelacements pseudo-aléatoires, graine fixe).
Ils ne prouvent pas ces propriétés pour *toutes* les exécutions : exclusion mutuelle, absence d'interblocage et borne d'attente sont des propriétés de sûreté/vivacité à vérifier par
model checking (TLA+/TLC, SPIN) ou preuve ; la vivacité suppose de plus des canaux « équitables » (un message renvoyé infiniment souvent finit par arriver), hypothèse que les tests ne peuvent pas garantir.
Limites supplémentaires : aucun test de résilience n'est fourni (pas de simulation de délais, d'indisponibilités ou de coupures réseau) ; réseau simulé en mémoire ; pas de panne d'un détenteur de jeton ; détection de violations par le moniteur dépendante de l'ordre d'arrivée des événements.

## 8. Conteneurisation
- **Docker** : une `Dockerfile` multi-étapes pour les 3 services (`--build-arg MODULE=...`) ; `docker-compose.yml` lance Kafka, ZooKeeper, le moniteur, le superviseur et 5 philosophes (`MODE=token docker compose up --build`).
- **Kafka** : canal philosophes → moniteur (topic `philosopher-events`, clé = id du philosophe, une partition donc ordre total d'arrivée) ; Kafka tamponne les événements si le moniteur est arrêté.

## 9. Difficultés rencontrées **[À COMPLÉTER]**
Exemples probables : interblocage réparti si on envoie des messages HTTP pendant qu'on tient un verrou local (le protocole envoie hors verrou, via une file d'envoi) ; requêtes « fantômes » après inversion de messages ; doublons de jetons si l'acquittement est perdu.

## 10. Utilisation de l'IA
Une partie du code de ce projet a été produite avec l'aide d'un assistant IA. Nous l'avons relu, compris, testé et nous sommes en mesure d'expliquer chaque choix. **[À ADAPTER]**
