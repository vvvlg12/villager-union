package com.vvvlg.fairtrade.version;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.npc.VillagerProfession;

/**
 * The villager professions as registry keys, the way 26.x has them as VillagerProfession.LIBRARIAN and so on. 1.21.1's
 * constants of that name are the professions themselves; the shared sources are sent here (port.java.replace).
 */
public final class ProfessionKeys {
	public static final ResourceKey<VillagerProfession> NONE = key("none");
	public static final ResourceKey<VillagerProfession> ARMORER = key("armorer");
	public static final ResourceKey<VillagerProfession> BUTCHER = key("butcher");
	public static final ResourceKey<VillagerProfession> CARTOGRAPHER = key("cartographer");
	public static final ResourceKey<VillagerProfession> CLERIC = key("cleric");
	public static final ResourceKey<VillagerProfession> FARMER = key("farmer");
	public static final ResourceKey<VillagerProfession> FISHERMAN = key("fisherman");
	public static final ResourceKey<VillagerProfession> FLETCHER = key("fletcher");
	public static final ResourceKey<VillagerProfession> LEATHERWORKER = key("leatherworker");
	public static final ResourceKey<VillagerProfession> LIBRARIAN = key("librarian");
	public static final ResourceKey<VillagerProfession> MASON = key("mason");
	public static final ResourceKey<VillagerProfession> NITWIT = key("nitwit");
	public static final ResourceKey<VillagerProfession> SHEPHERD = key("shepherd");
	public static final ResourceKey<VillagerProfession> TOOLSMITH = key("toolsmith");
	public static final ResourceKey<VillagerProfession> WEAPONSMITH = key("weaponsmith");

	private ProfessionKeys() {
	}

	private static ResourceKey<VillagerProfession> key(String name) {
		return ResourceKey.create(Registries.VILLAGER_PROFESSION, ResourceLocation.withDefaultNamespace(name));
	}
}
