# Image de validation SmartMigrate

Construire depuis la racine avec `docker build -f compiler/Dockerfile -t smartmigrate-compiler:local .`.
L'image précharge les dépendances du POM fixe utilisé par le générateur. Si le POM généré évolue, mettre à jour le POM pilote et reconstruire l'image.
Le backend monte uniquement le projet généré en lecture seule. Le conteneur copie ce projet dans un tmpfs et compile hors ligne. Les tests et les processeurs d'annotations sont désactivés.
