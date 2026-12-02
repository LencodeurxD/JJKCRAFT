package com.jjkcraft.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class SlicedBlockEntity extends Entity {
	public static final int LIFETIME_TICKS = 100;
	public static final int DOMAIN_LIFETIME_TICKS = 28;
	public static final int MAX_CUTS = 6;
	private static final double GRAVITY_ACCEL = 0.048;
	private static final double MAX_FALL_SPEED = -1.15;

	public record CutPlane(float nx, float ny, float nz, float d, int cutTick) {}

	private static final EntityDataAccessor<Integer> DATA_BLOCK_STATE_ID =
		SynchedEntityData.defineId(SlicedBlockEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<String> DATA_CUTS =
		SynchedEntityData.defineId(SlicedBlockEntity.class, EntityDataSerializers.STRING);
	private static final EntityDataAccessor<Integer> DATA_AGE_TICKS =
		SynchedEntityData.defineId(SlicedBlockEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> DATA_DOMAIN_STYLE =
		SynchedEntityData.defineId(SlicedBlockEntity.class, EntityDataSerializers.BOOLEAN);

	@Nullable
	private UUID ownerUuid;
	private BlockPos blockPos = BlockPos.ZERO;
	private double fallVelocityY = 0.0;
	private double driftVx = 0.0;
	private double driftVz = 0.0;
	private boolean noDrops = false;
	private int maxLifetimeTicks = LIFETIME_TICKS;
	private final List<CutPlane> serverCuts = new ArrayList<>();

	public SlicedBlockEntity(EntityType<? extends SlicedBlockEntity> type, Level level) {
		super(type, level);
		this.noPhysics = false;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_BLOCK_STATE_ID, 0);
		builder.define(DATA_CUTS, "");
		builder.define(DATA_AGE_TICKS, 0);
		builder.define(DATA_DOMAIN_STYLE, false);
	}

	public void setNoDrops(boolean noDrops) {
		this.noDrops = noDrops;
	}

	public boolean isNoDrops() {
		return this.noDrops;
	}

	public boolean isDomainStyle() {
		return this.entityData.get(DATA_DOMAIN_STYLE);
	}

	@Nullable
	public UUID getOwnerUuid() {
		return this.ownerUuid;
	}

	public void configure(
		BlockPos pos,
		BlockState state,
		@Nullable UUID ownerUuid,
		Vec3 cutNormal,
		float planeD
	) {
		this.blockPos = pos.immutable();
		this.ownerUuid = ownerUuid;
		this.serverCuts.clear();
		this.noDrops = false;
		this.maxLifetimeTicks = LIFETIME_TICKS;
		this.driftVx = 0.0;
		this.driftVz = 0.0;
		this.entityData.set(DATA_DOMAIN_STYLE, false);
		this.entityData.set(DATA_BLOCK_STATE_ID, Block.getId(state));
		this.entityData.set(DATA_AGE_TICKS, 0);
		addCutPlane(cutNormal, planeD);
	}

	public void configureDomainSlice(
		BlockPos pos,
		BlockState state,
		@Nullable UUID ownerUuid,
		Vec3 cutNormal,
		float planeD,
		Vec3 driftVel
	) {
		this.blockPos = pos.immutable();
		this.ownerUuid = ownerUuid;
		this.serverCuts.clear();
		this.noDrops = true;
		this.maxLifetimeTicks = DOMAIN_LIFETIME_TICKS;
		this.driftVx = driftVel.x;
		this.fallVelocityY = driftVel.y;
		this.driftVz = driftVel.z;
		this.noPhysics = true;
		this.entityData.set(DATA_DOMAIN_STYLE, true);
		this.entityData.set(DATA_BLOCK_STATE_ID, Block.getId(state));
		this.entityData.set(DATA_AGE_TICKS, 0);
		addCutPlane(cutNormal, planeD);
	}

	public int getCutCount() {
		return this.serverCuts.size();
	}

	public boolean addCutPlane(Vec3 rawNormal, float rawD) {
		int cap = isDomainStyle() ? 4 : MAX_CUTS;
		if (this.serverCuts.size() >= cap) {
			return false;
		}
		double len = rawNormal.length();
		Vec3 n = len > 1.0e-4 ? rawNormal.scale(1.0 / len) : new Vec3(1.0, 0.0, 0.0);
		double maxExt = (Math.abs(n.x) + Math.abs(n.y) + Math.abs(n.z)) * 0.5;
		float clampedD = (float) Mth.clamp(rawD, -0.36 * maxExt, 0.36 * maxExt);
		int age = this.entityData.get(DATA_AGE_TICKS);
		this.serverCuts.add(new CutPlane((float) n.x, (float) n.y, (float) n.z, clampedD, age));
		syncCuts();
		return true;
	}

	private void syncCuts() {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < this.serverCuts.size(); i++) {
			if (i > 0) {
				sb.append(';');
			}
			CutPlane c = this.serverCuts.get(i);
			sb.append(String.format(Locale.ROOT, "%.4f,%.4f,%.4f,%.4f,%d", c.nx(), c.ny(), c.nz(), c.d(), c.cutTick()));
		}
		this.entityData.set(DATA_CUTS, sb.toString());
	}

	public static List<CutPlane> parseCuts(String raw) {
		List<CutPlane> list = new ArrayList<>();
		if (raw == null || raw.isEmpty()) {
			return list;
		}
		String[] parts = raw.split(";");
		for (String part : parts) {
			String[] vals = part.split(",");
			if (vals.length >= 4) {
				try {
					float nx = Float.parseFloat(vals[0]);
					float ny = Float.parseFloat(vals[1]);
					float nz = Float.parseFloat(vals[2]);
					float d = Float.parseFloat(vals[3]);
					int cutTick = vals.length >= 5 ? Integer.parseInt(vals[4]) : 0;
					list.add(new CutPlane(nx, ny, nz, d, cutTick));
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
			int age = this.entityData.get(DATA_AGE_TICKS);
			if (age >= this.maxLifetimeTicks) {
				breakAndDrop(serverLevel);
				this.discard();
				return;
			}
			this.fallVelocityY = Math.max(this.fallVelocityY - GRAVITY_ACCEL, MAX_FALL_SPEED);
			if (isDomainStyle()) {
				this.setPos(this.getX() + this.driftVx, this.getY() + this.fallVelocityY, this.getZ() + this.driftVz);
				this.driftVx *= 0.88;
				this.driftVz *= 0.88;
			} else {
				Vec3 prevPos = this.position();
				this.move(MoverType.SELF, new Vec3(0.0, this.fallVelocityY, 0.0));
				AABB supportBox = new AABB(
					this.getX() - 0.35, this.getY() - 0.08, this.getZ() - 0.35,
					this.getX() + 0.35, prevPos.y + 0.05, this.getZ() + 0.35
				);
				for (SlicedBlockEntity other : serverLevel.getEntitiesOfClass(SlicedBlockEntity.class, supportBox)) {
					if (other != this && other.getY() < prevPos.y - 0.25) {
						double stackY = other.getY() + 0.96;
						if (this.getY() <= stackY) {
							this.setPos(this.getX(), stackY, this.getZ());
							this.setOnGround(true);
							this.fallVelocityY = 0.0;
							break;
						}
					}
				}
				if (this.onGround()) {
					this.fallVelocityY = 0.0;
				}
			}
			this.entityData.set(DATA_AGE_TICKS, age + 1);
		} else if (this.level().isClientSide() && !isDomainStyle()) {
			if (!this.onGround()) {
				this.fallVelocityY = Math.max(this.fallVelocityY - GRAVITY_ACCEL, MAX_FALL_SPEED);
				this.move(MoverType.SELF, new Vec3(0.0, this.fallVelocityY, 0.0));
				if (this.onGround()) {
					this.fallVelocityY = 0.0;
				}
			} else {
				this.fallVelocityY = 0.0;
			}
		}
	}

	private void breakAndDrop(ServerLevel serverLevel) {
		BlockState state = getOriginalState();
		if (state.isAir() || this.noDrops) {
			return;
		}
		BlockPos dropPos = BlockPos.containing(this.getX(), this.getY() + 0.5, this.getZ());
		ServerPlayer owner = this.ownerUuid != null
			? serverLevel.getServer().getPlayerList().getPlayer(this.ownerUuid)
			: null;
		ItemStack tool = owner != null ? owner.getMainHandItem() : ItemStack.EMPTY;
		Block.dropResources(state, serverLevel, dropPos, null, owner, tool);
		serverLevel.levelEvent(2001, dropPos, Block.getId(state));
	}

	public BlockState getOriginalState() {
		int id = this.entityData.get(DATA_BLOCK_STATE_ID);
		BlockState state = Block.stateById(id);
		return state != null ? state : Blocks.AIR.defaultBlockState();
	}

	public String getCutsEncoded() { return this.entityData.get(DATA_CUTS); }
	public int getAgeTicks() { return this.entityData.get(DATA_AGE_TICKS); }

	public BlockPos getTargetBlockPos() {
		return this.blockPos.equals(BlockPos.ZERO)
			? BlockPos.containing(this.getX(), this.getY() + 0.5, this.getZ())
			: this.blockPos;
	}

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
