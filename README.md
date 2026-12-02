# JJKCRAFT — Fabric Mod (Minecraft 26.3)

Mod Minecraft Fabric ajoutant l'orbe d'énergie animée **Blue Orb** (5 frames à **8 FPS**, rendu lumineux émissif + additif) avec ses textures espacées sur deux axes orthogonaux :
- `assets/jjkcraft/textures/entity/blue_orb.png` (19×95 px — orbe de base 19×19 px × 5 frames, 2× moins de pixels tout en gardant la taille en jeu)
- `assets/jjkcraft/textures/entity/blue_orb_electric.png` (79×395 px — éclairs internes anti-horaires espacés face caméra)
- `assets/jjkcraft/textures/entity/blue_orb_arcs.png` (79×395 px — arcs externes horaires tournés à 90° sur l'axe horizontal XZ)
- `assets/jjkcraft/textures/entity/blue_orb_aura.png` (79×395 px — aura double couche combinée de référence)

## Prérequis
- **Java 25** (JDK 25)
- **Minecraft 26.3** + **Fabric Loader 0.20.1+** + **Fabric API**

## Compiler le mod (.jar)
```bash
./gradlew build
```
Le fichier `.jar` compilé se trouvera dans `build/libs/jjkcraft-1.0.0.jar`.

## Lancer Minecraft en développement
```bash
./gradlew runClient
```

## Utilisation en jeu
Exécutez l'une des commandes suivantes (mode OP / commandes activées) :
- `/summon blueorb` — fait apparaître l'orbe flottante devant vous
- `/summon blueorb ~ ~1.5 ~` — fait apparaître l'orbe aux coordonnées indiquées
- `/summon jjkcraft:blueorb` — identifiant complet Fabric également supporté

L'orbe est purement visuelle, sans gravité ni collision, et flotte doucement sur place à 8 images par seconde.
Pour la retirer, utilisez `/kill @e[type=jjkcraft:blueorb]`.
