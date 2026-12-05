# SmartMigrate

SmartMigrate analyse un monolithe Java/Spring Boot, propose des frontières de services, transforme les dépendances prises en charge et exporte des projets Spring Boot séparés avec leur rapport de compilation.

## Démarrer en local

Prérequis de développement · Java 17, Maven 3.9+, Node.js 20.19+ ou 22, npm. Docker avec un moteur Linux est requis pour la compilation isolée et pour le PostgreSQL fourni dans Compose. Python 3.10+ sert aux scripts de démonstration.

Dans deux terminaux, depuis la racine du dépôt.

```sh
cd backend
mvn spring-boot:run
```

```sh
cd frontend
npm ci
npm run dev
```

L’interface est accessible sur [localhost:5173](http://localhost:5173). Vite transmet les requêtes à [localhost:8080](http://localhost:8080). Swagger UI est disponible sur [localhost:8080/swagger-ui/index.html](http://localhost:8080/swagger-ui/index.html). Le backend écoute en local par défaut. Lancez une seule instance du backend sur le même stockage.

Le profil par défaut persiste les métadonnées dans H2 sous `backend/data` lorsque le backend est lancé depuis `backend`. `SMARTMIGRATE_STORAGE` permet de choisir le répertoire de stockage des fichiers. Les sources importées et les sources générées restent dans des répertoires distincts.

Pour PostgreSQL, copiez `.env.example` en `.env`, renseignez le mot de passe, puis lancez `docker compose up -d postgres`. Exportez les mêmes variables `DATABASE_USER`, `DATABASE_PASSWORD` et, si nécessaire, `DATABASE_URL` dans le terminal du backend. Compose lit `.env`, tandis que Spring lit l’environnement du processus.

```sh
cd backend
mvn spring-boot:run "-Dspring-boot.run.profiles=postgres"
```

## Démonstration Shipment et Billing

Le dépôt contient **Smart Postal Demo**, un projet de démonstration original créé pour reproduire une dépendance entre la facturation et le suivi des expéditions. Le monolithe Smart Postal de l’équipe est à fournir séparément.

1. Construisez l’image de compilation depuis la racine du dépôt avec `docker build -f compiler/Dockerfile -t smartmigrate-compiler:local .`.
2. Préparez l’archive avec `python scripts/archive-demo.py`, puis importez `smart-postal-demo.zip` depuis l’interface.
3. Lancez l’analyse et ouvrez le graphe. La classe `BillingService` dépend de `ShipmentLookup`.
4. Proposez le découpage. Conservez le découpage par défaut pour cette démonstration, puis validez-le.
5. Générez les services, compilez-les et téléchargez le ZIP. Le rapport contient l’opération REST effectuée et le statut réel de chaque compilation.
6. Après vérification des sources, démarrez les deux services exportés avec `mvn spring-boot:run` dans leurs dossiers respectifs. Billing écoute sur 9001 et Shipment sur 9002. Créez une expédition avec `curl -X POST http://localhost:9002/shipments/DEMO-01`, puis appelez `curl http://localhost:9001/billing/DEMO-01`. La réponse attendue est `MAD 25`. Une référence inconnue renvoie `UNKNOWN SHIPMENT`.

`python scripts/verify_demo.py --output migration-demo.zip` automatise les étapes d’import, d’analyse, de génération, de validation et d’export. Il échoue si une compilation n’a pas réussi. L’option `--allow-unavailable` vérifie le reste du parcours lorsqu’il manque le moteur Docker ou son image.

## Analyse et transformation

- **Analyse.** JavaParser lit Java 17 et produit des sommets pour les types de premier niveau. Les annotations, types, imports et appels résolus par le type d’un champ alimentent les relations. Chaque occurrence de type vaut 3, une annotation ou un appel détecté vaut 2, un import explicite vaut 1.
- **Décomposition.** Les sous-packages métier après les trois premiers segments nomment les groupes. Les segments techniques connus sont ignorés. Les types restants rejoignent le groupe de départ avec lequel leurs références pondérées sont les plus fortes ou le groupe `core-service`. Un ordre stable départage les égalités. Le serveur calcule les liens interservices et vérifie la couverture exacte des types métier. La classe de démarrage est remplacée par une classe propre à chaque service.
- **Transformation.** JavaParser réécrit le code importé vers des espaces de noms distincts dans des dossiers de génération par exécution. La conversion HTTP couvre un champ `@Autowired` d’un service ou repository concret annoté, utilisé par des appels directs du type `champ.méthode(argument)`. La méthode publique doit être unique pour ce nom et accepter et retourner chacun une valeur simple parmi `String`, `boolean`, `int`, `long` et `double`. Le générateur émet un contrat Java, un client Spring RestClient, des DTO et un contrôleur HTTP dans le service cible. L’URL est configurable par `migration.remotes.<service>`.
- **Compilation.** Le POM généré contient un ensemble fixe de starters Spring Web, Spring Data JPA, Validation et H2. Le POM et les plugins de l’import restent dans l’original. Le backend lance Maven dans une image préparée, sans réseau, avec temps et ressources limités. Le ZIP contient les sources organisées sous `services/` et `rapport-migration.json`.
- **Erreurs et limites.** Les références interservices hors du sous-ensemble REST sont consignées. Une compilation peut échouer et reste consultable et exportable. La résolution statique est approximative et ne remplace pas le compilateur Java. Les beans à injection complexe, les configurations personnalisées, la réflexion, les ressources, le partage des données, les contrats transactionnels et les bibliothèques externes demandent une intervention. Chaque service généré utilise une base H2 en mémoire par défaut. La compilation vérifie la syntaxe et les types, tandis que la démonstration HTTP vérifie un comportement métier ciblé.

Les imports ZIP et Git sont limités. Git accepte les dépôts GitHub publics via HTTPS sur la branche par défaut, sans redirections ni secrets. La compilation retourne `UNAVAILABLE` si Docker ou l’image est inaccessible. L’application est prévue pour une démonstration locale, avec stockage et opérations partagés par les utilisateurs ayant accès à l’instance.

## Tests et documentation

```sh
mvn -f backend/pom.xml test
cd frontend
npm ci
npm test
npm run build
```

Les tests Java vérifient l’import ZIP et Git, la classification, l’analyse des dépendances, la validation des groupes, la transformation et l’export. Le test HTTP remplace le compilateur par un double. Le script de démonstration vérifie séparément la compilation Docker avec l’application en cours d’exécution.

```text
backend/                      API Spring Boot, persistance JPA et tests JUnit
frontend/                     interface React / TypeScript, Vite, Tailwind, Radix et React Flow
compiler/                     image de compilation Maven isolée
demo/smart-postal-demo/       monolithe de démonstration Shipment / Billing
docs/                         contrat REST et répartition du travail
scripts/                      archive et vérification de la démonstration
docker-compose.yml            PostgreSQL local
.env.example                  variables PostgreSQL sans identifiants sensibles
```

### Vérification de l’interface dans Chromium

Depuis la racine, installez les dépendances frontend et le navigateur de test.

```sh
cd frontend
npm ci
npx playwright install chromium --only-shell
npm run test:e2e
```

La suite démarre Vite et Spring Boot avec H2 en mémoire. Elle utilise les ports 5173 et 8080. Fermez les instances qui occupent ces ports avant de la lancer. Python est requis pour préparer le ZIP pilote. Si les deux serveurs de test tournent déjà, définissez SMARTMIGRATE_E2E_EXTERNAL=1 pour utiliser ces instances. Pour des ports différents, définissez SMARTMIGRATE_E2E_URL côté Playwright et SMARTMIGRATE_API_TARGET côté Vite.

Le test traverse les écrans React et appelle les vraies API. Il vérifie l’import ZIP, le filtre, le graphe, les relations, le renommage et le déplacement persistés, la validation du plan, la génération, le rapport, le journal et le téléchargement. Un scénario mobile vérifie le formulaire Git et la réponse du serveur à une URL incompatible.

La compilation Docker doit réussir pour les deux services lorsque `SMARTMIGRATE_REQUIRE_DOCKER=1`. L’intégration continue utilise ce mode. L’option `SMARTMIGRATE_TEST_PUBLIC_GIT=1` ajoute un scénario d’import public qui requiert l’accès à GitHub.

Voir le [contrat REST](docs/API.md) et la [répartition du travail](docs/repartition.md).
