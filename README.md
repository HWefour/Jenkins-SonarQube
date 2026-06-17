# TP Intégration Continue — Jenkins + SonarQube

Microservice d'authentification Java/Maven servant de support à un pipeline CI/CD
(Jenkins) avec audit qualité/sécurité (SonarQube) et conteneurisation (Docker).

📄 **Le rendu détaillé se trouve dans [`COMPTE-RENDU.md`](COMPTE-RENDU.md)** (état des
lieux, journal des corrections, résultats, bilan CI/CD).

## Structure du projet

```
.
├── Jenkinsfile                 # Pipeline CI : build, test, Sonar, Quality Gate, Docker
├── Dockerfile                  # Image de l'application
├── pom.xml                     # Build Maven + JUnit 5 + JaCoCo
├── sonar-project.properties    # Configuration de l'analyse SonarQube
├── deploy/docker-compose.yml   # Stack locale Jenkins + SonarQube (pour reproduire)
├── COMPTE-RENDU.md             # Rapport du TP
├── evidence/                   # Preuves d'exécution (docker ps, tests, couverture)
└── src/
    ├── main/java/com/epsi/tp/  # UserService.java, Main.java (corrigés)
    └── test/java/com/epsi/tp/  # UserServiceTest.java (7 tests)
```

## Build & test en local

```bash
mvn clean test          # compile + 7 tests + rapport JaCoCo (target/site/jacoco)
mvn package -DskipTests # produit target/bad-practices-app-1.0-SNAPSHOT.jar
java -jar target/bad-practices-app-1.0-SNAPSHOT.jar
```

## Conteneurisation

```bash
mvn package -DskipTests
docker build -t epsi/bad-practices-app:latest .
docker run -d --name epsi-auth -e DB_PASSWORD="secret_runtime" epsi/bad-practices-app:latest
docker ps        # le conteneur doit apparaître "Up"
```
> Le mot de passe BDD est fourni **au runtime** (`-e DB_PASSWORD=…`), jamais codé en dur.

## Stack CI complète (pour les captures d'écran)

```bash
docker compose -f deploy/docker-compose.yml up -d
```
- **Jenkins** : http://localhost:8080 — mot de passe initial : `docker logs jenkins`
- **SonarQube** : http://localhost:9000 — `admin` / `admin`

Puis : générer un token Sonar → l'enregistrer dans Jenkins comme secret texte
`sonar-token` → créer un job *Pipeline* pointant sur ce dépôt → lancer le build.

## Pré-requis Jenkins

Dans *Manage Jenkins → Tools*, configurer :
- un JDK nommé **`JDK 17`**
- une installation Maven nommée **`Maven`**

Plugins requis : *Pipeline*, *Git*, *JUnit*, *SonarQube Scanner*.
