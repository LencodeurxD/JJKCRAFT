# AnimeCraft — source

## Organisation des paramètres de combat

Les valeurs qui règlent les attaques de Gojo et Sukuna sont regroupées dans `src/main/java/com/jjkcraft/parameter/` :

- `GojoParameters.java` : M1, dégâts, portées, cooldowns, timings d'action (startup/active/recovery), ticks d'impact et immobilisations de Gojo.
- `SukunaParameters.java` : M1 à quatre coups, dégâts, cooldowns, délais, portée, déplacements et paramètres du Cutting Dash et des attaques tranchantes.

Les cooldowns et durées sont exprimés en ticks (20 ticks = 1 seconde). Les distances sont en blocs. Les classes de combat et d'entités lisent ces valeurs depuis les classes de paramètres. Lorsqu'on ajuste l'équilibrage, modifier la valeur dans cette classe centrale plutôt que de dupliquer un nombre dans un gestionnaire.

## Règle obligatoire pour toute nouvelle attaque

**Toute attaque ajoutée au projet doit avoir ses paramètres déclarés dans le fichier de paramètres du personnage concerné (`GojoParameters.java` ou `SukunaParameters.java`) et son code d'exécution doit utiliser ces paramètres.** Cela inclut les M1, compétences, ultimes, attaques de domaine et variantes : dégâts, cooldown, startup/lag frames, frame d'impact, durée, portée, stun, recul et toute autre valeur d'équilibrage pertinente. Ne pas laisser ces valeurs uniquement codées en dur dans le gestionnaire de l'attaque.

Pour un nouveau personnage, créer une classe de paramètres dédiée dans le même dossier et y enregistrer les paramètres de toutes ses attaques.

## Vitalité de Gojo et Sukuna

En mode Gojo ou Sukuna, la faim vanilla est désactivée et sa barre est cachée. La régénération naturelle de Minecraft est remplacée par un soin de 1 point de vie toutes les 100 ticks (5 secondes). L'intervalle est réglable avec `HEALTH_REGEN_INTERVAL_TICKS` dans la classe de paramètres du personnage. Les autres personnages conservent la faim et la régénération vanilla.
