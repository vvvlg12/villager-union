package com.vvvlg.fairtrade.client.version;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.client.HandAnimations;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.content.TabletModules;
import com.vvvlg.fairtrade.version.VersionBridge;

import java.io.Reader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.component.CustomModelData;

import org.jspecify.annotations.Nullable;

/**
 * 26.x's item model definitions (assets/fairtrade/items) of a few items read on 1.21.1, which has none: the frames of the
 * ledger and the tablet in the hand (HandAnimations), their papers and the modules on the tablet's frame, the showcase
 * of each trade, and the mod's papers (the petition and the tickets, VersionBridge.PAPERS). The models they name are loaded beside the items' own (the loaders' extra models; BlockModelAngleMixin
 * lets them turn by any angle, as 26.x does), and ItemRendererMixin draws them in place of the item's own model.
 *
 * <p>The part of the format these files use: composite, select on the display context or on the stack's block state, range_dispatch on the custom
 * model data's number or on fairtrade:hand_animation, condition on a custom model data flag, model and empty. 1.21.1's
 * custom model data is one number: the tablet's paper picture (VersionBridge.tabletPicture); the flags are its modules
 * (TabletModules.flags), as 26.x's tablet carries them. Another type leaves the item to its own model.
 */
public final class ItemFrames {
	private static final List<ResourceKey<Item>> ITEMS = List.of(FairTradeContent.LEDGER_ITEM, FairTradeContent.UNION_TABLET_ITEM,
		FairTradeContent.SHOWCASE_ITEM, FairTradeContent.SINGING_FISH_ITEM);
	/** The loader's extra models by their ids; set by the loader's client entry point. */
	public static Function<ResourceLocation, @Nullable BakedModel> models = id -> null;
	private static final Map<Item, Node> DEFINITIONS = new HashMap<>();
	/** The mod's papers by their custom model data. */
	private static final Map<Integer, Node> PAPERS = new HashMap<>();
	/** Who holds the item being drawn: the item renderer is asked for its model, with the holder, right before it draws it. */
	private static @Nullable LivingEntity owner;

	private ItemFrames() {
	}

	/** Reads the definitions anew, as the models are loaded: the models they name, for the loader to load too. */
	public static List<ResourceLocation> load(ResourceManager resources) {
		DEFINITIONS.clear();
		PAPERS.clear();
		Set<ResourceLocation> named = new LinkedHashSet<>();
		for (ResourceKey<Item> key : ITEMS) {
			Optional<Item> item = BuiltInRegistries.ITEM.getOptional(key.location());
			Node node = item.isPresent() ? read(resources, key.location(), named) : null;
			if (node != null) {
				DEFINITIONS.put(item.get(), node);
			}
		}

		VersionBridge.PAPERS.forEach((id, number) -> {
			Node node = read(resources, id, named);
			if (node != null) {
				PAPERS.put(number, node);
			}
		});
		return List.copyOf(named);
	}

	/** The definition of this id, the models it names added; null when there is none or it can't be read here. */
	private static @Nullable Node read(ResourceManager resources, ResourceLocation id, Set<ResourceLocation> named) {
		Optional<Resource> resource = resources.getResource(ResourceLocation.fromNamespaceAndPath(id.getNamespace(), "items/" + id.getPath() + ".json"));
		if (resource.isEmpty()) {
			return null;
		}

		try (Reader reader = resource.get().openAsReader()) {
			Set<ResourceLocation> models = new LinkedHashSet<>();
			Node node = parse(JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("model"), models);
			named.addAll(models);
			return node;
		} catch (Exception e) {
			FairTrade.LOGGER.warn("The item model definition of {} can't be read on 1.21.1, it keeps its own model", id, e);
			return null;
		}
	}

	public static void owner(@Nullable LivingEntity holder) {
		owner = holder;
	}

	/** The models to draw for this item in this place, in their order; null to leave it to its own model. */
	public static @Nullable List<BakedModel> models(ItemStack stack, ItemDisplayContext context) {
		Node node = stack.is(Items.PAPER) ? paper(stack) : DEFINITIONS.get(stack.getItem());
		if (node == null) {
			return null;
		}

		List<ResourceLocation> ids = new ArrayList<>();
		node.collect(new Asked(stack, context, owner), ids);
		BakedModel missing = Minecraft.getInstance().getModelManager().getMissingModel();
		List<BakedModel> result = new ArrayList<>(ids.size());
		for (ResourceLocation id : ids) {
			BakedModel model = models.apply(id);
			if (model == null || model == missing) {
				return null;
			}

			result.add(model);
		}

		return result;
	}

	private static @Nullable Node paper(ItemStack stack) {
		CustomModelData data = stack.get(DataComponents.CUSTOM_MODEL_DATA);
		return data != null ? PAPERS.get(data.value()) : null;
	}

	private record Asked(ItemStack stack, ItemDisplayContext context, @Nullable LivingEntity owner) {
		float number(int index) {
			CustomModelData data = this.stack.get(DataComponents.CUSTOM_MODEL_DATA);
			return index == 0 && data != null ? data.value() : 0.0F;
		}

		boolean flag(int index) {
			List<Boolean> flags = FairTradeContent.isUnionTablet(this.stack) ? TabletModules.flags(this.stack) : List.of();
			return index < flags.size() && flags.get(index);
		}
	}

	private interface Node {
		void collect(Asked asked, List<ResourceLocation> models);
	}

	private static Node parse(JsonObject json, Set<ResourceLocation> named) {
		String type = json.get("type").getAsString().replace("minecraft:", "");
		switch (type) {
			case "empty": {
				return (asked, models) -> {
				};
			}
			case "model": {
				ResourceLocation model = ResourceLocation.parse(json.get("model").getAsString());
				named.add(model);
				return (asked, models) -> models.add(model);
			}
			case "composite": {
				List<Node> parts = new ArrayList<>();
				json.getAsJsonArray("models").forEach(part -> parts.add(parse(part.getAsJsonObject(), named)));
				return (asked, models) -> parts.forEach(part -> part.collect(asked, models));
			}
			case "select": {
				Function<Asked, String> value = text(json);
				Map<String, Node> cases = new HashMap<>();
				for (JsonElement element : json.getAsJsonArray("cases")) {
					JsonObject entry = element.getAsJsonObject();
					Node model = parse(entry.getAsJsonObject("model"), named);
					JsonElement when = entry.get("when");
					JsonArray names = when.isJsonArray() ? when.getAsJsonArray() : new JsonArray();
					if (!when.isJsonArray()) {
						names.add(when);
					}

					names.forEach(name -> cases.put(name.getAsString(), model));
				}

				Node fallback = fallback(json, named);
				return (asked, models) -> cases.getOrDefault(value.apply(asked), fallback).collect(asked, models);
			}
			case "range_dispatch": {
				Function<Asked, Float> value = number(json);
				float scale = json.has("scale") ? json.get("scale").getAsFloat() : 1.0F;
				List<Map.Entry<Float, Node>> entries = new ArrayList<>();
				for (JsonElement element : json.getAsJsonArray("entries")) {
					JsonObject entry = element.getAsJsonObject();
					entries.add(Map.entry(entry.get("threshold").getAsFloat(), parse(entry.getAsJsonObject("model"), named)));
				}

				entries.sort(Comparator.comparing(Map.Entry::getKey));
				Node fallback = fallback(json, named);
				return (asked, models) -> {
					float at = value.apply(asked) * scale;
					Node chosen = fallback;
					for (Map.Entry<Float, Node> entry : entries) {
						if (entry.getKey() <= at) {
							chosen = entry.getValue();
						}
					}

					chosen.collect(asked, models);
				};
			}
			case "condition": {
				property(json, "minecraft:custom_model_data");
				int index = json.has("index") ? json.get("index").getAsInt() : 0;
				Node yes = parse(json.getAsJsonObject("on_true"), named);
				Node no = parse(json.getAsJsonObject("on_false"), named);
				return (asked, models) -> (asked.flag(index) ? yes : no).collect(asked, models);
			}
			default:
				throw new IllegalArgumentException("no item model type " + type + " on 1.21.1");
		}
	}

	/** What a select goes by; "" for nothing (a showcase of no trade). */
	private static Function<Asked, String> text(JsonObject json) {
		if (json.get("property").getAsString().equals("minecraft:block_state")) {
			String name = json.get("block_state_property").getAsString();
			return asked -> asked.stack().getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY).properties().getOrDefault(name, "");
		}

		property(json, "minecraft:display_context");
		return asked -> asked.context().getSerializedName();
	}

	private static Function<Asked, Float> number(JsonObject json) {
		String property = json.get("property").getAsString();
		if (property.equals("minecraft:custom_model_data")) {
			int index = json.has("index") ? json.get("index").getAsInt() : 0;
			return asked -> asked.number(index);
		}

		if (property.equals(HandAnimations.PROPERTY.toString())) {
			HandAnimations.Property animation = new HandAnimations.Property(HandAnimations.Track.valueOf(json.get("track").getAsString().toUpperCase(Locale.ROOT)));
			return asked -> animation.get(asked.stack(), Minecraft.getInstance().level, asked.owner(), 0);
		}

		throw new IllegalArgumentException("no item model property " + property + " on 1.21.1");
	}

	private static void property(JsonObject json, String wanted) {
		if (!json.get("property").getAsString().equals(wanted)) {
			throw new IllegalArgumentException("no item model property " + json.get("property") + " here on 1.21.1");
		}
	}

	private static Node fallback(JsonObject json, Set<ResourceLocation> named) {
		return json.has("fallback") ? parse(json.getAsJsonObject("fallback"), named) : (asked, models) -> {
		};
	}
}
