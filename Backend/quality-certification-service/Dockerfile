# Étape de compilation : Maven et Java 21 sont utilisés pour construire MS6.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
# Copie le fichier Maven pour préparer les dépendances.
COPY pom.xml .

# Télécharge les dépendances à l’avance et échoue clairement si Maven n’y arrive pas.
RUN mvn -B dependency:go-offline

# Copie le code source, puis construit le JAR sans lancer les tests.
COPY src ./src
RUN mvn -B -DskipTests package


# Étape d’exécution : image Java 21 plus légère, sans Maven.
FROM eclipse-temurin:21-jre
WORKDIR /app

# Installe curl pour le contrôle de santé.
# Prépare les dossiers de données et de fichiers, puis donne leur accès à l’utilisateur non-root.
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && mkdir -p /data /uploads/rapports /uploads/certifications \
    && chown -R 10001:10001 /app /data /uploads

# Copie le JAR produit à l’étape Maven et attribue sa propriété à l’utilisateur d’exécution.
COPY --from=build --chown=10001:10001 /build/target/quality-certification-service-0.0.1-SNAPSHOT.jar app.jar

# Exécute MS6 sans les privilèges root.
USER 10001:10001

# Documente le port écouté par l’application.
EXPOSE 8086

# Vérifie périodiquement que l’API de santé de MS6 répond.
HEALTHCHECK --interval=15s --timeout=5s --retries=10 --start-period=45s \
    CMD curl -fsS http://localhost:8086/actuator/health || exit 1

# Démarre l’application Spring Boot.
ENTRYPOINT ["java", "-jar", "app.jar"]
