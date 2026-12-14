# Assistant Modding — JJKCRAFT (Fabric MC 26.3 / Java 25)

## Architecture (Ne pas re-scanner tout le projet inutilement)
- Build : Gradle + Fabric Loom (`splitEnvironmentSourceSets`: `src/main` et `src/client`).
- Entrées : `com.jjkcraft.JjkcraftMod` (commun) et `com.jjkcraft.client.JjkcraftClient` (client).
- Packages `src/main/java/com/jjkcraft/` : `character`, `combat`, `entity`, `mixin` (2 communs), `network` (payloads C2S/S2C), `sound`, `spell`.
- Packages `src/client/java/com/jjkcraft/client/` : `audio`, `character`, `cloth`, `combat`, `render`, `sixeyes`, et `../mixin` (17 client).
- Ressources `src/main/resources/assets/jjkcraft/` : `textures/`, `sounds/` (`.ogg` + `sounds.json`), `shaders/core/`, `lang/` (`en_us.json`, `fr_fr.json`).

## Règles de travail long & sécurité
1. **Mémoire & Plan (`TODO.md` / `MEMORY.md` / MCP `memory`) :**
   - Avant toute grosse tâche, écris le plan étape par étape dans `TODO.md` et coche `[x]` au fur et à mesure.
   - Note les décisions importantes, nouveaux IDs et corrections dans `MEMORY.md` et dans le serveur MCP `memory`.
2. **Lecture ciblée :** Utilise `grep` pour trouver les fichiers précis. Ne lis jamais des dizaines de fichiers sans raison.
3. **Sauvegardes Git :** Avant une modification risquée, vérifie `git status`. Ne supprime jamais de fichiers existants sans confirmation.
4. **Compilation & Fix :** Après chaque modification Java, lance `.\gradlew.bat compileJava --console=plain`. Si une erreur apparaît, corrige-la et recompile jusqu'à succès.
