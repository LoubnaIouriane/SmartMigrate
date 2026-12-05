# Contrat REST SmartMigrate

Le préfixe des routes est `/api/projects`. `{id}` est l’identifiant UUID du projet. Le schéma machine est servi sur `/v3/api-docs` et Swagger UI sur `/swagger-ui/index.html`.

| Méthode et route | Entrée | Réponse |
| --- | --- | --- |
| POST `/upload` | multipart avec la partie `file` (.zip) | 201, Project |
| POST `/import-git` | `{"url":"https://github.com/organisation/depot"}` | 201, Project |
| GET `/` | — | 200, Project[] |
| GET `/{id}` | — | 200, Project |
| POST `/{id}/analyze` | — | 200, Analysis |
| GET `/{id}/analysis` | — | 200, Analysis |
| GET `/{id}/dependencies` | — | 200, Edge[] |
| POST `/{id}/decomposition` | — | 200, Plan (calcule la proposition initiale) |
| GET `/{id}/decomposition` | — | 200, Plan |
| PUT `/{id}/decomposition` | `{"groups":[{"name":"shipment-service","components":["com.example.Shipment"]}]}` | 200, Plan avec `approved=false` |
| POST `/{id}/decomposition/validate` | — | 200, Plan avec `approved=true` |
| POST `/{id}/transform` | — | 202, Job |
| GET `/{id}/transformation` | — | 200, Job |
| POST `/{id}/validate` | — | 202, Job |
| GET `/{id}/report` | — | 200, Report |
| GET `/{id}/download` | — | 200, `application/zip` |

`Project` contient `id`, `name`, `source` (ZIP/GIT) et `stage`. Les étapes sont `IMPORTED`, `ANALYZED`, `PLANNED`, `APPROVED`, `TRANSFORMING`, `GENERATED`, `VALIDATING`, `VALIDATED` et `FAILED`.

`Analysis` contient `components`, `edges` et `notes`. Un composant contient `id` (nom qualifié), `name`, `packageName`, `kind`, `file` (relatif au projet importé), `annotations`, `imports`, `bootstrap` et `interfaceType`. Une relation `Edge` contient `from`, `to`, `relation` et `weight`. Les types de démarrage sont exclus des groupes.

`Plan` contient `groups`, `approved`, `crossings`, `internalWeight` et `crossWeight`. Un groupe porte un nom unique en minuscules avec tirets et des identifiants de composants. Chaque composant métier figure exactement une fois. L’interface retire les groupes vidés par un déplacement au moment de l’enregistrement. Après génération, un nouvel import est requis pour tester un découpage différent.

`Job` contient `status`, `message`, `runId`, `services` et `notes`. Interrogez la route de consultation pendant les opérations asynchrones. `Report` contient `builds` et `notes`. Chaque résultat indique `service`, `status` (PASSED, FAILED, TIMEOUT ou UNAVAILABLE) et `log`. `VALIDATED` signifie que le rapport a été produit. Le statut de chaque service indique le résultat de sa compilation.

Les erreurs de workflow sont `400` pour les entrées invalides, `404` si le projet est inconnu, `409` pour une étape manquante ou une opération concurrente, `413` si le fichier dépasse la limite et `503` si la capacité d’exécution est atteinte. Les erreurs métier utilisent Problem Details et fournissent notamment `status` et `detail`.
