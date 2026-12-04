package com.jjkcraft.client.combat;

import com.jjkcraft.entity.DomainExpansionEntity;
import com.jjkcraft.entity.ModEntityTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.Deque;

/**
 * "Monde d'ailleurs" du Vide Illimite : pendant la transition, la VICTIME voit deux endroits a la fois.
 *
 * - Le joueur n'est JAMAIS teleporte (ni sa position, ni sa vue cote serveur) : seule la CAMERA locale est
 *   posee ailleurs, via une entite locale jamais ajoutee au monde (Minecraft#setCameraEntity).
 * - Aucune capture d'ecran : c'est le VRAI rendu du jeu, en direct (terrain, ciel, ombres, mobs qui bougent).
 * - La transition (tunnel violet, faisceaux, encre) est dessinee par-dessus avec une opacite qui baisse
 *   (voir DomainExpansionEntityRenderer et DomainMemoryHud#ghostOpacity) : double exposition.
 *
 * Les endroits sont choisis dans les chunks deja charges, hors du domaine, et regardent vers l'exterieur.
 * La camera est toujours rendue au joueur a la fin (et par securite des qu'un probleme survient).
 */
public final class DomainWorldTour {
	private static final Logger LOGGER = LoggerFactory.getLogger("jjkcraft/world-tour");
	private static final RandomSource RNG = RandomSource.create();

	/** Marge entre le bord du domaine et la camera distante (le domaine efface les blocs dans son rayon). */
	private static final double MARGIN_OUT = 10.0;
	/** Portee max des cameras : on va chercher les endroits LOIN, jusqu'au bord du monde charge. */
	private static final double MAX_DIST_CAP = 144.0;
	/** Nombre de biomes recents evites pour varier les decors. */
	private static final int RECENT_BIOMES = 4;
	/** Panoramique tres lent : le monde d'ailleurs est vivant, pas une image figee. */
	private static final float PAN_DEG_PER_TICK = 0.45f;

	private static final Deque<Holder<Biome>> RECENT = new ArrayDeque<>();
	/** Montee lente (blocs par tick) de la vue en cours : un peu de parallaxe pour que le monde vive. */
	private static double climbPerTick = 0.0;

	private static Entity marker = null;
	private static ClientLevel markerLevel = null;
	private static boolean active = false;
	private static boolean failed = false;

	private static Method setOldPosAndRotMethod = null;
	private static boolean setOldLookupDone = false;

	private DomainWorldTour() {}

	/** Vrai tant que la camera locale est posee ailleurs que sur le joueur. */
	public static boolean isActive() {
		return active;
	}

	/** Opacite du monde d'ailleurs (0 = invisible, la transition seule ; plus haut = plus present). */
	public static float ghostOpacity(float partialTick) {
		return active ? DomainMemoryHud.ghostOpacity(partialTick) : 0.0f;
	}

	public static void begin() {
		Minecraft mc = Minecraft.getInstance();
		if (active || failed || mc == null || mc.level == null || mc.player == null) {
			return;
		}
		try {
			// Entite locale jamais ajoutee au monde : sert uniquement de camera
			marker = new DomainExpansionEntity(ModEntityTypes.DOMAIN_EXPANSION, mc.level);
			markerLevel = mc.level;
			RECENT.clear();
			if (!placeAtNewView(mc)) {
				// aucun endroit valable : la transition reste normale, sans monde d'ailleurs
				marker = null;
				markerLevel = null;
				return;
			}
			active = true;
			mc.setCameraEntity(marker);
		} catch (Throwable t) {
			failed = true;
			LOGGER.warn("Monde d'ailleurs impossible : la camera reste sur le joueur", t);
			end();
		}
	}

	/** Cut vers un autre endroit du monde. */
	public static void nextView() {
		if (!active) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		try {
			placeAtNewView(mc);
		} catch (Throwable t) {
			failed = true;
			LOGGER.warn("Monde d'ailleurs interrompu", t);
			end();
		}
	}

	/** A appeler a chaque tick client : garde-fous + panoramique lent. */
	public static void tick() {
		if (!active) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.player == null || mc.level == null || mc.level != markerLevel
				|| !mc.player.isAlive() || marker == null) {
			end();
			return;
		}
		try {
			if (mc.getCameraEntity() != marker) {
				mc.setCameraEntity(marker);
			}
			// ancienne = nouvelle, puis on tourne un peu : l'interpolation entre deux ticks reste douce
			syncOldPosAndRot(marker, marker.getX(), marker.getY(), marker.getZ(), marker.getYRot(), marker.getXRot());
			marker.setYRot(marker.getYRot() + PAN_DEG_PER_TICK);
			if (climbPerTick > 0.0) {
				marker.setPos(marker.getX(), marker.getY() + climbPerTick, marker.getZ());
			}
		} catch (Throwable t) {
			failed = true;
			LOGGER.warn("Monde d'ailleurs interrompu", t);
			end();
		}
	}

	/** Rend la camera au joueur. Sans danger a appeler plusieurs fois. */
	public static void end() {
		boolean wasActive = active;
		active = false;
		marker = null;
		markerLevel = null;
		climbPerTick = 0.0;
		RECENT.clear();
		Minecraft mc = Minecraft.getInstance();
		if (wasActive && mc != null && mc.player != null) {
			try {
				mc.setCameraEntity(mc.player);
			} catch (Throwable t) {
				LOGGER.warn("Impossible de rendre la camera au joueur", t);
			}
		}
	}

	// ---------- choix des endroits ----------

	private static boolean placeAtNewView(Minecraft mc) {
		ClientLevel level = mc.level;
		LocalPlayer player = mc.player;
		if (level == null || player == null || marker == null) {
			return false;
		}
		// centre et rayon du domaine : on prend le domaine en transition le plus proche (le plus fiable), sinon le dernier connu
		Vec3 center = null;
		double radius = DomainClientState.getVoidDomainRadius();
		double bestDist = Double.MAX_VALUE;
		for (DomainExpansionEntity domain : level.getEntitiesOfClass(DomainExpansionEntity.class, player.getBoundingBox().inflate(48.0))) {
			int phase = domain.getPhase();
			if (phase != DomainExpansionEntity.PHASE_WARP_TRANSITION && phase != DomainExpansionEntity.PHASE_ACTIVE) {
				continue;
			}
			double d = domain.position().distanceTo(player.position());
			if (d < bestDist) {
				bestDist = d;
				center = domain.position();
				radius = domain.getDomainRadius();
			}
		}
		if (center == null) {
			center = DomainClientState.getVoidDomainCenter();
		}
		double minDist = radius + MARGIN_OUT;
		if (center == null) {
			// centre inconnu : on part du joueur (qui est dans le domaine) avec un rayon de marge en plus
			center = player.position();
			minDist += radius;
		}
		// on va chercher LOIN : jusqu'au bord du monde charge (le terrain d'ailleurs, pas les alentours)
		int renderDist = mc.options.getEffectiveRenderDistance();
		double maxDist = Mth.clamp(renderDist * 16.0 * 0.85, minDist + 10.0, MAX_DIST_CAP);
		boolean overworldLike = level.dimension() == Level.OVERWORLD;

		double[] best = null;
		Holder<Biome> bestBiome = null;
		double[] fallback = null;
		Holder<Biome> fallbackBiome = null;

		for (int attempt = 0; attempt < 30 && best == null; attempt++) {
			// la 2e moitie des essais raccourcit la portee si les chunks lointains ne sont pas charges
			double reach = attempt < 18 ? maxDist : (minDist + maxDist) * 0.5;
			double angle = RNG.nextDouble() * Math.PI * 2.0;
			double dist = minDist + Math.sqrt(RNG.nextDouble()) * (reach - minDist);
			double x = center.x + Math.cos(angle) * dist;
			double z = center.z + Math.sin(angle) * dist;
			BlockPos column = BlockPos.containing(x, center.y, z);
			if (!level.hasChunkAt(column)) {
				continue;
			}
			// type de vue : panorama en hauteur (le plus courant), ciel, ou vue a hauteur d'homme
			float kind = RNG.nextFloat();
			boolean panorama = kind < 0.55f;
			boolean sky = kind >= 0.55f && kind < 0.80f;
			double y;
			if (overworldLike) {
				int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z));
				if (panorama) {
					y = surface + 25.0 + RNG.nextDouble() * 65.0;
				} else if (sky) {
					y = surface + 6.0 + RNG.nextDouble() * 40.0;
				} else {
					y = surface + 1.7;
				}
				y = Math.min(y, 300.0);
			} else {
				// Nether / End : pas de "surface" fiable, on varie autour de la hauteur du domaine
				y = center.y + (RNG.nextDouble() - 0.5) * 40.0;
			}
			if (!level.getBlockState(BlockPos.containing(x, y, z)).isAir()) {
				continue;
			}
			// Direction : de cote ou vers l'exterieur, jamais vers le trou que le domaine a creuse (+-30 deg)
			double towardCenter = Math.toDegrees(Math.atan2(-(center.x - x), center.z - z));
			float yaw = (float) (towardCenter + 180.0 + (RNG.nextDouble() * 2.0 - 1.0) * 150.0);
			float pitch;
			if (panorama) {
				pitch = 4.0f + RNG.nextFloat() * 16.0f;       // l'horizon et les paysages dessous
			} else if (sky) {
				pitch = -(28.0f + RNG.nextFloat() * 32.0f);   // le ciel, le soleil, les nuages
			} else {
				pitch = -8.0f + RNG.nextFloat() * 16.0f;
			}
			double[] spot = {x, y, z, yaw, pitch, panorama ? 0.10 + RNG.nextDouble() * 0.08 : (sky ? 0.05 : 0.0)};
			Holder<Biome> biome = level.getBiome(BlockPos.containing(x, Math.min(y, level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z))), z));
			if (RECENT.contains(biome)) {
				// meme decor qu'un des derniers : on le garde en secours et on cherche autre chose
				if (fallback == null) {
					fallback = spot;
					fallbackBiome = biome;
				}
				continue;
			}
			best = spot;
			bestBiome = biome;
		}
		if (best == null) {
			best = fallback;
			bestBiome = fallbackBiome;
		}
		if (best == null) {
			return false;
		}
		if (bestBiome != null) {
			RECENT.addLast(bestBiome);
			while (RECENT.size() > RECENT_BIOMES) {
				RECENT.removeFirst();
			}
		}
		climbPerTick = best[5];
		moveMarker(best[0], best[1], best[2], (float) best[3], (float) best[4]);
		return true;
	}

	private static void moveMarker(double x, double y, double z, float yaw, float pitch) {
		// la camera se place a la hauteur des yeux de l'entite : on compense pour qu'elle soit exactement en (x, y, z)
		double feetY = y - marker.getEyeHeight();
		marker.setPos(x, feetY, z);
		marker.setYRot(yaw);
		marker.setXRot(pitch);
		syncOldPosAndRot(marker, x, feetY, z, yaw, pitch);
	}

	/**
	 * La camera interpole entre "ancienne" et "nouvelle" position : on aligne l'ancienne sur la nouvelle,
	 * sinon l'image glisserait depuis l'endroit precedent. Methode appelee par reflexion (nom stable, jeu
	 * non obfusque) avec repli sur les champs xo/yo/zo/yRotO/xRotO.
	 */
	private static void syncOldPosAndRot(Entity e, double x, double y, double z, float yaw, float pitch) {
		if (!setOldLookupDone) {
			setOldLookupDone = true;
			try {
				Method m = Entity.class.getDeclaredMethod("setOldPosAndRot");
				m.setAccessible(true);
				setOldPosAndRotMethod = m;
			} catch (Throwable ignored) {
				setOldPosAndRotMethod = null;
			}
		}
		if (setOldPosAndRotMethod != null) {
			try {
				setOldPosAndRotMethod.invoke(e);
				return;
			} catch (Throwable ignored) {
				setOldPosAndRotMethod = null;
			}
		}
		setField(e, "xo", x);
		setField(e, "yo", y);
		setField(e, "zo", z);
		setField(e, "yRotO", yaw);
		setField(e, "xRotO", pitch);
	}

	private static void setField(Entity e, String name, Object value) {
		try {
			Field f = Entity.class.getDeclaredField(name);
			f.setAccessible(true);
			if (f.getType() == double.class) {
				f.setDouble(e, ((Number) value).doubleValue());
			} else if (f.getType() == float.class) {
				f.setFloat(e, ((Number) value).floatValue());
			}
		} catch (Throwable ignored) {
			// champ absent dans cette version : on ignore
		}
	}
}
