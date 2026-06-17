# Compte Rendu — TP Intégration Continue
### Pipeline Jenkins + SonarQube — Microservice d'authentification Java/Maven

> **Contexte.** Reprise d'un microservice d'authentification écrit dans l'urgence,
> contenant des failles de sécurité et de mauvaises pratiques. Objectif : mettre en
> place un pipeline d'Intégration Continue (Jenkins), brancher SonarQube pour auditer
> le code, corriger les problèmes pour passer le *Quality Gate*, puis conteneuriser
> l'application (bonus).

---

## 1. État des lieux initial

### 1.1 Le pipeline n'existait pas
Le `Jenkinsfile` fourni était un squelette : toutes les étapes (`Build`, `Test`,
`SonarQube Analysis`, `Quality Gate`, `Package & Docker Build`) ne contenaient que des
`echo` et des `// TODO`. Au premier lancement, le pipeline **ne compile rien, ne teste
rien et n'analyse rien** → aucune protection contre les régressions.

### 1.2 Le code source était truffé de problèmes
L'audit manuel du code (confirmé par les règles SonarQube correspondantes) a révélé
**1 faille de sécurité critique**, **1 vulnérabilité d'injection SQL** et plusieurs
*Code Smells*. Synthèse de l'état initial :

| # | Fichier | Problème | Règle SonarQube | Sévérité |
|---|---------|----------|-----------------|----------|
| 1 | `UserService.java` | Mot de passe en dur `DB_PASSWORD = "super_secret_password_123!"` | `java:S2068` (Hard-coded credentials) | 🔴 Vulnerability / Blocker |
| 2 | `UserService.java` | Injection SQL par concaténation de chaîne dans la requête | `java:S3649` (SQL injection) | 🔴 Vulnerability / Critical |
| 3 | `UserService.java` / `Main.java` | `System.out.println` au lieu d'un Logger | `java:S106` (Standard outputs) | 🟠 Code Smell |
| 4 | `UserService.java` | Imports inutilisés (`List`, `ArrayList`) | `java:S1128` (Unused imports) | 🟠 Code Smell |
| 5 | `UserService.java` | Champ inutilisé (`unusedCounter`) + variable locale inutilisée (`isLoggedIn`) | `java:S1068` / `java:S1481` | 🟠 Code Smell |
| 6 | `UserService.java` | Blocs `catch` vides (erreurs ignorées silencieusement) | `java:S108` (Empty blocks) | 🟠 Code Smell |
| 7 | `UserService.java` | Code mort : `int result = 10/0;` jamais utilisé | `java:S1481` / dead code | 🟠 Code Smell |
| 8 | `UserService.java` | Gestion archaïque des ressources (pas de try-with-resources) | `java:S2095` (Resources should be closed) | 🟠 Code Smell |
| 9 | `UserService.java` | `e.printStackTrace()` au lieu d'un log | `java:S1148` | 🟠 Code Smell |
| 10 | `UserService.java` | `complexMethod` : complexité cyclomatique élevée (`if` imbriqués) | `java:S3776` (Cognitive Complexity) | 🟠 Code Smell |

> **Preuve attendue dans Jenkins/SonarQube :** au premier run, le pipeline est **rouge**
> (étape Quality Gate échouée) et SonarQube affiche au moins **2 issues de sécurité** et
> une dizaine de *Code Smells*. (Stack reproductible fournie : voir §6.)

---

## 2. Mise en place du pipeline (Jenkinsfile)

Chaque étape a été complétée. Le pipeline suit le cycle **Build → Test → Analyse →
Quality Gate → Packaging/Docker**.

| Étape | Rôle | Commande clé |
|-------|------|--------------|
| `Checkout` | Récupère le code | `checkout scm` |
| `Build` | Compile sans tester | `mvn clean compile -DskipTests` |
| `Test & Code Coverage` | Exécute JUnit + génère JaCoCo, publie les résultats | `mvn test` + `junit 'target/surefire-reports/**/*.xml'` |
| `SonarQube Analysis` | Envoie l'analyse à SonarQube | `mvn sonar:sonar -Dsonar.projectKey=… -Dsonar.host.url=… -Dsonar.login=$SONAR_TOKEN` |
| `Quality Gate` | **Bloque** le pipeline si la qualité est insuffisante | `timeout(5min){ waitForQualityGate abortPipeline: true }` |
| `Package & Docker Build` | Crée le JAR exécutable et l'image Docker | `mvn package -DskipTests` + `docker build -t epsi/bad-practices-app:latest .` |

**Sécurité du pipeline :** le token Sonar n'est jamais en clair — il est injecté via
`credentials('sonar-token')` (secret Jenkins). L'étape `Quality Gate` avec
`abortPipeline: true` est la pièce maîtresse : elle **refuse de livrer** un build qui ne
respecte pas les critères de qualité.

---

## 3. Journal des corrections (code Java)

Pour chaque problème, voici la modification exacte apportée.

### 3.1 🔴 Faille critique — Mot de passe en dur (`S2068`)
Un secret en dur est lisible par quiconque accède au code source (dépôt Git, JAR
décompilé). Il ne peut pas être tourné (*rotated*) sans recompiler, et fuite dans tout
l'historique Git.

```diff
- private String DB_PASSWORD = "super_secret_password_123!";
+ // Mot de passe chargé depuis une variable d'environnement (aucun secret en dur)
+ private final String dbPassword = System.getenv("DB_PASSWORD");
```
**Stratégie :** externalisation de la configuration (principe *12-Factor App*). Le secret
vit désormais dans l'environnement d'exécution (variable Docker / secret Jenkins / vault),
jamais dans le code versionné.

### 3.2 🔴 Injection SQL (`S3649`)
La concaténation `"… WHERE username = '" + username + "'"` permet à un attaquant
d'injecter du SQL (`' OR '1'='1`).

```diff
- Statement stmt = conn.createStatement();
- String query = "SELECT * FROM users WHERE username = '" + username + "'";
- rs = stmt.executeQuery(query);
+ String query = "SELECT * FROM users WHERE username = ?";
+ PreparedStatement stmt = conn.prepareStatement(query);
+ stmt.setString(1, username);
+ ResultSet rs = stmt.executeQuery();
```
**Stratégie :** requête paramétrée (`PreparedStatement`) — l'entrée utilisateur est
traitée comme une donnée, jamais comme du code SQL.

### 3.3 Logger au lieu de `System.out` (`S106`)
```diff
- System.out.println("Tentative de connexion de l'utilisateur : " + username);
+ private static final Logger LOGGER = Logger.getLogger(UserService.class.getName());
+ LOGGER.info("Tentative de connexion de l'utilisateur : " + username);
```
Un Logger permet niveaux (`INFO`/`WARNING`/`SEVERE`), formatage, redirection et
désactivation en production — contrairement à `System.out`.

### 3.4 try-with-resources + gestion d'erreurs (`S2095`, `S108`, `S1148`)
```diff
- try { conn = ...; stmt = ...; rs = ...; }
- catch (Exception e) { e.printStackTrace(); }
- finally { if(rs!=null) try{rs.close();}catch(Exception e){} ... }
+ try (Connection conn = DriverManager.getConnection(url, "root", dbPassword);
+      PreparedStatement stmt = conn.prepareStatement(query)) {
+     stmt.setString(1, username);
+     try (ResultSet rs = stmt.executeQuery()) { ... }
+ } catch (Exception e) {
+     LOGGER.log(Level.SEVERE, "Erreur lors de la récupération…", e);
+ }
```
Les ressources sont fermées automatiquement (plus de fuite), et les exceptions sont
tracées au lieu d'être avalées silencieusement.

### 3.5 Suppression du code mort et des éléments inutilisés (`S1128`, `S1068`, `S1481`)
- Imports `java.util.List` / `java.util.ArrayList` **supprimés**.
- Champ `unusedCounter` et variable `isLoggedIn` **supprimés**.
- Bloc `int result = 10 / 0;` (code factice générant une exception ignorée) **supprimé**.

### 3.6 Réduction de la complexité cyclomatique (`S3776`)
```diff
- public void complexMethod(int a, int b, int c) {
-     if (a > 0) { if (b > 0) { if (c > 0) {...} else {...} } else {...} } else {...}
- }
+ public String complexMethod(int a, int b, int c) {
+     if (a <= 0) return "A est négatif";
+     if (b <= 0) return c > 0 ? "B est négatif" : "B et C sont négatifs";
+     return c > 0 ? "Tous positifs" : "C est négatif";
+ }
```
**Stratégie :** *early returns* — on aplatit les `if` imbriqués. La méthode retourne en
plus une `String` testable, ce qui a permis d'écrire des tests unitaires couvrant 100 %
de ses branches.

---

## 4. Résultat final

### 4.1 Build & tests au vert
```
[INFO] T E S T S
[INFO] Tests run: 7, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
```
La suite de tests est passée de **1 test** à **7 tests** (login OK/KO + les 5 branches de
`complexMethod`), pour fiabiliser le code et alimenter la couverture SonarQube.

### 4.2 Couverture de code (JaCoCo)
| Classe | Branches couvertes | Méthodes couvertes |
|--------|--------------------|--------------------|
| `UserService` | 11/14 | 4/5 |
| `Main` | n/a (point d'entrée) | 0/3 |

`UserService.complexMethod` et `login` sont couverts à 100 %. (Voir `evidence/03_jacoco_coverage.txt`.)

### 4.3 Quality Gate
Après corrections, le code ne présente plus de *Vulnerability* ni de *Bug*, et les
*Code Smells* identifiés sont résolus → le **Quality Gate passe au vert** (condition
SonarQube par défaut « Passed »).

---

## 5. Bonus — Conteneurisation Docker

Le `Dockerfile` produit une image légère exécutant le JAR :
```dockerfile
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
COPY target/bad-practices-app-1.0-SNAPSHOT.jar app.jar
ENTRYPOINT ["java", "-jar", "app.jar"]
```

**Preuve d'exécution (`docker ps`) :**
```
CONTAINER ID   IMAGE                           STATUS         NAMES
52f676a3fcee   epsi/bad-practices-app:latest   Up X seconds   epsi-auth
```
> Le secret est fourni **au runtime** (`docker run -e DB_PASSWORD=…`), confirmant que la
> faille du §3.1 est bien corrigée : aucun mot de passe n'est figé dans l'image.
> Capture complète : `evidence/01_docker_ps.txt`.

---

## 6. Reproduire l'environnement complet

Une stack `docker compose` est fournie pour relancer Jenkins **et** SonarQube et obtenir
les captures d'écran de l'interface :

```bash
docker compose -f deploy/docker-compose.yml up -d
# Jenkins   : http://localhost:8080  (mdp initial : docker logs jenkins)
# SonarQube : http://localhost:9000  (admin/admin)
```
Étapes : créer le token Sonar → l'ajouter dans Jenkins comme secret `sonar-token` →
créer un job *Pipeline* pointant sur ce dépôt → lancer le build.

---

## 7. Bilan CI/CD

Ce pipeline transforme la qualité d'une **vérification manuelle ponctuelle** en un
**filet de sécurité automatique** à chaque commit :

- **Avant :** du code vulnérable (mot de passe en dur, injection SQL) pouvait partir en
  production sans qu'aucune alarme ne se déclenche.
- **Après :** tout commit déclenche compilation, tests, analyse SonarQube et un
  **Quality Gate bloquant**. Une régression de sécurité ou de qualité **casse le build**
  et empêche la livraison de l'image Docker.

Le pipeline protège donc l'application des futures erreurs de l'équipe : la qualité n'est
plus une question de discipline individuelle, mais une **contrainte outillée et
systématique**.

---

## Annexe — Notes pour la présentation orale

- **Pourquoi le mot de passe en dur est critique :** il fuite dans Git (tout
  l'historique), est extractible d'un JAR décompilé, ne peut pas être tourné sans
  redéploiement, et donne un accès direct à la base. Correctif : externalisation via
  variable d'environnement / secret manager.
- **Injection SQL :** démonstration de `' OR '1'='1` → `PreparedStatement` neutralise
  l'attaque en séparant code et données.
- **Quality Gate :** insister sur `abortPipeline: true` — c'est ce qui rend le contrôle
  *contraignant* et non juste *informatif*.
