package com.jjkcraft.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class GashedBlockEntity extends Entity {
	public static final int LIFETIME_TICKS = 400; // 20.0 secondes (20 TPS)
	public static final int MAX_GASHES = 8;
	/** Entaille qui se referme (Slash Projectile) : s'ouvre, puis se referme en ~0,8 s. Le bloc n'est jamais touche. */
	public static final int CLOSING_LIFETIME_TICKS = 16;

	public record GashMark(float nx, float ny, float nz, float d, int faceAxis, int faceSign) {}

	private static final EntityDataAccessor<String> DATA_GASHES =
		SynchedEntityData.defineId(GashedBlockEntity.class, EntityDataSerializers.STRING);
	private static final EntityDataAccessor<Integer> DATA_AGE_TICKS =
		SynchedEntityData.defineId(GashedBlockEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> DATA_CLOSING =
		SynchedEntityData.defineId(GashedBlockEntity.class, EntityDataSerializers.BOOLEAN);

	private BlockPos blockPos = BlockPos.ZERO;
	private final List<GashMark> serverGashes = new ArrayList<>();

	public GashedBlockEntity(EntityType<? extends GashedBlockEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_GASHES, "");
		builder.define(DATA_AGE_TICKS, 0);
		builder.define(DATA_CLOSING, false);
	}

	public void setClosing(boolean closing) {
		this.entityData.set(DATA_CLOSING, closing);
	}

	public boolean isClosing() {
		return this.entityData.get(DATA_CLOSING);
	}

	public void configure(BlockPos pos, Vec3 normal, float rawD, int faceAxis, int faceSign) {
		this.blockPos = pos.immutable();
		this.serverGashes.clear();
		addGashPlane(normal, rawD, faceAxis, faceSign);
	}

	public void addGashPlane(Vec3 rawNormal, float rawD, int faceAxis, int faceSign) {
		double len = rawNormal.length();
		Vec3 n = len > 1.0e-4 ? rawNormal.scale(1.0 / len) : new Vec3(1.0, 0.0, 0.0);
		double maxExt = (Math.abs(n.x) + Math.abs(n.y) + Math.abs(n.z)) * 0.5;
		float clampedD = (float) Mth.clamp(rawD, -0.44 * maxExt, 0.44 * maxExt);
		int safeAxis = Mth.clamp(faceAxis, 0, 2);
		int safeSign = faceSign >= 0 ? 1 : -1;
		if (this.serverGashes.size() >= MAX_GASHES) {
			this.serverGashes.remove(0);
		}
		this.serverGashes.add(new GashMark((float) n.x, (float) n.y, (float) n.z, clampedD, safeAxis, safeSign));
		this.entityData.set(DATA_AGE_TICKS, 0);
		syncGashes();
	}

	private void syncGashes() {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < this.serverGashes.size(); i++) {
			if (i > 0) {
				sb.append(';');
			}
			GashMark g = this.serverGashes.get(i);
			sb.append(String.format(Locale.ROOT, "%.4f,%.4f,%.4f,%.4f,%d,%d", g.nx(), g.ny(), g.nz(), g.d(), g.faceAxis(), g.faceSign()));
		}
		this.entityData.set(DATA_GASHES, sb.toString());
	}

	public static List<GashMark> parseGashes(String raw) {
		List<GashMark> list = new ArrayList<>();
		if (raw == null || raw.isEmpty()) {
			return list;
		}
		String[] parts = raw.split(";");
		for (String part : parts) {
			String[] vals = part.split(",");
			if (vals.length >= 6) {
				try {
					float nx = Float.parseFloat(vals[0]);
					float ny = Float.parseFloat(vals[1]);
					float nz = Float.parseFloat(vals[2]);
					float d = Float.parseFloat(vals[3]);
					int axis = Integer.parseInt(vals[4]);
					int sign = Integer.parseInt(vals[5]);
					list.add(new GashMark(nx, ny, nz, d, Mth.clamp(axis, 0, 2), sign >= 0 ? 1 : -1));
				} catch (NumberFormatException ignored) {
				}
			}
		}
		return list;
	}

	@Override
	public void tick() {
		super.tick();
		if (!this.level().isClientSide() && this.level() instanceof ServerLevel serverLevel) {
			BlockPos pos = this.blockPos.equals(BlockPos.ZERO)
				? BlockPos.containing(this.getX(), this.getY() + 0.5, this.getZ())
				: this.blockPos;
			if (serverLevel.getBlockState(pos).isAir()) {
				this.discard();
				return;
			}
			int age = this.entityData.get(DATA_AGE_TICKS);
			if (age >= (isClosing() ? CLOSING_LIFETIME_TICKS : LIFETIME_TICKS)) {
				this.discard();
				return;
			}
			this.entityData.set(DATA_AGE_TICKS, age + 1);
		}
	}

	public String getGashesEncoded() { return this.entityData.get(DATA_GASHES); }
	public int getAgeTicks() { return this.entityData.get(DATA_AGE_TICKS); }

	@Override
	public boolean shouldBeSaved() { return false; }
	@Override
	public boolean hurtServer(ServerLevel serverLevel, DamageSource damageSource, float amount) { return false; }
	@Override
	public boolean shouldRenderAtSqrDistance(double distance) { return distance < 90000.0; }
	@Override
	protected void readAdditionalSaveData(ValueInput input) {}
	@Override
	protected void addAdditionalSaveData(ValueOutput output) {}
}
