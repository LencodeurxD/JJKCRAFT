package com.jjkcraft;

import com.jjkcraft.entity.BlueOrbEntity;
import com.jjkcraft.entity.ModEntityTypes;
import com.jjkcraft.entity.RedOrbEntity;
import com.mojang.brigadier.Command;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class JjkcraftMod implements ModInitializer {
	public static final String MOD_ID = "jjkcraft";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		ModEntityTypes.initialize();

		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
			dispatcher.register(
				Commands.literal("summon")
					.then(
						Commands.literal("blueorb")
							.requires(source -> source.permissions().hasPermission(Permissions.COMMANDS_MODERATOR))
							.executes(context -> {
								CommandSourceStack source = context.getSource();
								Vec3 base = source.getPosition();
								return summonBlueOrb(source, new Vec3(base.x, base.y + 1.15, base.z));
							})
							.then(
								Commands.argument("pos", Vec3Argument.vec3())
									.executes(context -> summonBlueOrb(
										context.getSource(),
										Vec3Argument.getVec3(context, "pos")
									))
							)
					)
					.then(
						Commands.literal("redorb")
							.requires(source -> source.permissions().hasPermission(Permissions.COMMANDS_MODERATOR))
							.executes(context -> {
								CommandSourceStack source = context.getSource();
								Vec3 base = source.getPosition();
								return summonRedOrb(source, new Vec3(base.x, base.y + 1.15, base.z));
							})
							.then(
								Commands.argument("pos", Vec3Argument.vec3())
									.executes(context -> summonRedOrb(
										context.getSource(),
										Vec3Argument.getVec3(context, "pos")
									))
							)
					)
			);
		});

		LOGGER.info("JJKCRAFT mod initialized.");
	}

	private static int summonBlueOrb(CommandSourceStack source, Vec3 pos) {
		ServerLevel level = source.getLevel();
		BlueOrbEntity orb = new BlueOrbEntity(ModEntityTypes.BLUE_ORB, level);
		orb.setPos(pos.x, pos.y, pos.z);
		if (!level.addFreshEntity(orb)) {
			source.sendFailure(Component.translatable("commands.summon.failed"));
			return 0;
		}
		source.sendSuccess(() -> Component.translatable("commands.summon.success", orb.getDisplayName()), true);
		return Command.SINGLE_SUCCESS;
	}

	private static int summonRedOrb(CommandSourceStack source, Vec3 pos) {
		ServerLevel level = source.getLevel();
		RedOrbEntity orb = new RedOrbEntity(ModEntityTypes.RED_ORB, level);
		orb.setPos(pos.x, pos.y, pos.z);
		if (!level.addFreshEntity(orb)) {
			source.sendFailure(Component.translatable("commands.summon.failed"));
			return 0;
		}
		source.sendSuccess(() -> Component.translatable("commands.summon.success", orb.getDisplayName()), true);
		return Command.SINGLE_SUCCESS;
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
