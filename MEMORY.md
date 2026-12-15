# Mémoire du projet JJKCRAFT

- Malevolent Shrine passe par `MalevolentShrineManager` / `DomainStatePayload`, avec le mudra Sukuna déjà animé par `HumanoidModelMixin`.
- L'aptitude est le dernier sort Sukuna, touche 7, `slotIndex=10`; garder `AbilityState.SLOT_COUNT` et les tableaux de cooldowns dimensionnés pour 11 slots.
- Paramètres actuels : invocation 16 ticks, émergence 8 ticks, activité 200 ticks, effondrement 12 ticks; dégâts 3 % de la vie max d'un joueur par seconde pendant l'activité.
- Les SFX suivent les phases avec `SoundSource.PLAYERS`; la musique `SUKUNA_DOMAIN` est streamée côté client sur RECORDS à volume 1, puis s'arrête à l'effondrement ou après la durée maximale du domaine.
- Ne jamais appeler `carveShrineFootprint` ou `sliceWholeZonePaced` pour Malevolent Shrine : ces anciens chemins suppriment des blocs. Les slashes aériens sont visuels.
- Le validateur `CastCombatSlotPayload` doit utiliser `CombatSpell.SLOT_COUNT`; Shrine est le slot 10 et la touche 7.
- Reality Slash et Fuga chargent avant de tirer : l'orientation du projectile doit être lue avec `player.getLookAngle()` au tick de libération, pas mémorisée au déclenchement.
- Les impacts de Malevolent Shrine touchent toutes les entités vivantes dans le rayon sauf le lanceur et les spectateurs; appliquer 3 % de vie max par pulse en contournant armor/i-frames/PvP.
- La musique démarre localement à l'appui de 7 puis se synchronise avec l'état serveur; la fermeture lance un fondu audio de 1,2 s.
- `SukunaAnimationHelper.syncAbilityBodyMotion` partage le rythme des M1 (anticipation, impact-stop, suivi) pour les modes d'attaque X/projetée, maintien, Cleave, Reality Slash, Fuga et le mudra du domaine; les poses de bras propres à chaque geste restent dans `HumanoidModelMixin`.
- Cutting Dash et Spider Cut utilisent déjà les poses complètes des variantes M1 5 et 6.
