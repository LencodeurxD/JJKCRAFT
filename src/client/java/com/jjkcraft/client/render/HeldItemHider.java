package com.jjkcraft.client.render;

import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;

/**
 * Vide les objets tenus en main dans l'état de rendu d'un joueur (mode infini : on ne voit rien dans ses mains).
 *
 * Les champs sont retrouvés par leur type plutôt que par leur nom, car le nom change selon les versions de
 * Minecraft. Ils ne sont cherchés qu'une seule fois.
 */
public final class HeldItemHider {
	private static boolean searched = false;
	private static Field[] itemFields = new Field[0];
	private static Method clearMethod = null;

	private HeldItemHider() {
	}

	public static void clearHeldItems(ArmedEntityRenderState state) {
		try {
			if (!searched) {
				searched = true;
				List<Field> found = new ArrayList<>();
				for (Field field : ArmedEntityRenderState.class.getDeclaredFields()) {
					String typeName = field.getType().getSimpleName();
					if (!Modifier.isStatic(field.getModifiers())
						&& typeName.contains("Item") && typeName.endsWith("RenderState")) {
						field.setAccessible(true);
						found.add(field);
					}
				}
				itemFields = found.toArray(new Field[0]);
				if (itemFields.length > 0) {
					clearMethod = itemFields[0].getType().getMethod("clear");
				}
			}
			if (clearMethod == null) {
				return;
			}
			for (Field field : itemFields) {
				Object itemState = field.get(state);
				if (itemState != null) {
					clearMethod.invoke(itemState);
				}
			}
		} catch (ReflectiveOperationException | RuntimeException e) {
			// Si quelque chose ne va pas, on laisse simplement l'objet visible plutôt que de planter le jeu
		}
	}
}
