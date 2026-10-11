package com.vvvlg.fairtrade.union;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.network.PetitionAnswerPayload;
import com.vvvlg.fairtrade.network.PetitionScreenPayload;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.text.ServerText;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;

import org.jspecify.annotations.Nullable;

/**
 * The petition: before a rally, a villager of the village hands the culprit a sheet with the demands. Right-click
 * opens it; the player signs it with the mouse (a promise to put things right in petition_days, which puts the rally
 * off till then) or refuses it (the rally goes ahead). Signed and kept, all is forgiven; signed and broken, the rally
 * is angrier (see {@link UnionMath#payoff}, {@link UnionMath#end}).
 *
 * <p>The sheet is paper marked in its custom data, so it works with the mod's content off; the village's union keeps
 * what counts, the item only says which petition it is and keeps the signature.
 */
public final class Petitions {
	private static final String MARK = "fairtrade_petition";
	/** A villager hands the petition to the culprit this close to it. */
	private static final double HAND_RADIUS = 16.0;
	/** A villager this close to the player answers a refusal. */
	private static final double ANSWER_RADIUS = 24.0;
	private static final int REFUSAL_LINES = 3;
	/** The demand lines name this many prisoners at most. */
	private static final int NAMED = 3;
	private static final Identifier MODEL = FairTrade.id("petition");

	private Petitions() {
	}

	/**
	 * What a petition item says about itself.
	 *
	 * @param signature  see {@link PetitionAnswerPayload}
	 */
	private record Sheet(UUID id, ResourceKey<Level> dimension, BlockPos bell, UUID culprit, String culpritName, Set<UnionState.Reason> demands,
		UnionState.Petition.Status status, int[] signature) {
	}

	public static boolean enabled() {
		return Union.enabled() && ConfigManager.get().rallies.petitions;
	}

	// ---- Handing it over ----------------------------------------------------------------------------------------------

	/**
	 * A rally is planned against the player and they have no petition yet: the villager of the village nearest to them
	 * hands it over, if one is close.
	 */
	static UnionState hand(ServerLevel level, BlockPos bell, UnionState state, UnionState.Rally rally, ServerPlayer culprit) {
		// Nobody of the village can be near a culprit this far off: no need to look.
		if (culprit.level() != level || culprit.isSpectator() || !culprit.isAlive()
			|| !culprit.blockPosition().closerThan(bell, Union.VILLAGE_RADIUS + HAND_RADIUS)) {
			return state;
		}

		// A grown-up out and about: not one kept locked up, handing it through the bars.
		FairTradeConfig config = ConfigManager.get();
		Villager nearest = null;
		for (Villager villager : Union.villagersOf(level, bell)) {
			if (!villager.isBaby() && !villager.isSleeping() && villager.distanceTo(culprit) <= HAND_RADIUS
				&& (nearest == null || villager.distanceToSqr(culprit) < nearest.distanceToSqr(culprit)) && !Union.isPrisoner(villager, config)) {
				nearest = villager;
			}
		}

		if (nearest == null) {
			return state;
		}

		nearest.getLookControl().setLookAt(culprit);
		nearest.makeSound(SoundEvents.VILLAGER_TRADE);
		return give(level, bell, state, rally, culprit, nearest.getDisplayName());
	}

	/** Puts the petition into the player's inventory (at their feet if it is full) and tells them who gave it. */
	static UnionState give(ServerLevel level, BlockPos bell, UnionState state, UnionState.Rally rally, ServerPlayer culprit, Component from) {
		UUID id = UUID.randomUUID();
		ItemStack sheet = item(new Sheet(id, level.dimension(), bell, rally.culprit(), rally.culpritName(), rally.demands(),
			UnionState.Petition.Status.HANDED, new int[0]));
		if (!culprit.getInventory().add(sheet)) {
			level.addFreshEntity(new ItemEntity(level, culprit.getX(), culprit.getY(), culprit.getZ(), sheet));
		}

		level.playSound(null, culprit.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0F, 1.0F);
		culprit.sendSystemMessage(ServerText.tr("fairtrade.petition.handed", from, bell.getX(), bell.getZ(), ConfigManager.get().rallies.petitionDays)
			.withStyle(ChatFormatting.GOLD));
		FairTrade.debug("The village at {} hands {} a petition", bell, rally.culpritName());
		return UnionMath.handPetition(state, id, state.day(), Union.tick(level));
	}

	// ---- The item ----------------------------------------------------------------------------------------------------

	private static ItemStack item(Sheet sheet) {
		ItemStack stack = new ItemStack(Items.PAPER);
		CompoundTag data = new CompoundTag();
		data.putString("id", sheet.id().toString());
		data.putString("dimension", sheet.dimension().identifier().toString());
		data.putIntArray("bell", new int[] {sheet.bell().getX(), sheet.bell().getY(), sheet.bell().getZ()});
		data.putString("culprit", sheet.culprit().toString());
		data.putString("culprit_name", sheet.culpritName());
		data.putString("demands", String.join(",", sheet.demands().stream().map(UnionState.Reason::key).toList()));
		data.putString("status", sheet.status().key());
		data.putIntArray("signature", sheet.signature());
		CompoundTag tag = new CompoundTag();
		tag.put(MARK, data);
		stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
		stack.set(DataComponents.MAX_STACK_SIZE, 1);
		stack.set(DataComponents.ITEM_NAME, ServerText.tr("fairtrade.petition.name").withStyle(ChatFormatting.GOLD));
		if (FairTradeContent.isRegistered()) {
			// Every client has the mod's models then.
			stack.set(DataComponents.ITEM_MODEL, MODEL);
		}

		stack.set(DataComponents.LORE, new ItemLore(List.of(
			ServerText.tr("fairtrade.petition.from", sheet.bell().getX(), sheet.bell().getZ()).withStyle(ChatFormatting.GRAY),
			ServerText.tr("fairtrade.petition.to", sheet.culpritName()).withStyle(ChatFormatting.GRAY),
			ServerText.tr("fairtrade.petition.status." + sheet.status().key()).withStyle(statusColor(sheet.status())),
			ServerText.tr("fairtrade.petition.how").withStyle(ChatFormatting.DARK_GRAY)
		)));
		return stack;
	}

	private static ChatFormatting statusColor(UnionState.Petition.Status status) {
		return switch (status) {
			case HANDED -> ChatFormatting.YELLOW;
			case SIGNED -> ChatFormatting.GREEN;
			case REFUSED, BROKEN -> ChatFormatting.RED;
		};
	}

	private static @Nullable Sheet sheet(ItemStack stack) {
		CustomData custom = stack.get(DataComponents.CUSTOM_DATA);
		if (custom == null || !stack.is(Items.PAPER)) {
			return null;
		}

		Optional<CompoundTag> found = custom.copyTag().getCompound(MARK);
		if (found.isEmpty()) {
			return null;
		}

		CompoundTag data = found.get();
		try {
			int[] bell = data.getIntArray("bell").orElse(new int[0]);
			Identifier dimension = Identifier.tryParse(data.getStringOr("dimension", ""));
			if (bell.length != 3 || dimension == null) {
				return null;
			}

			Set<UnionState.Reason> demands = EnumSet.noneOf(UnionState.Reason.class);
			for (UnionState.Reason reason : UnionState.Reason.values()) {
				if (Arrays.asList(data.getStringOr("demands", "").split(",")).contains(reason.key())) {
					demands.add(reason);
				}
			}

			UnionState.Petition.Status status = UnionState.Petition.Status.HANDED;
			for (UnionState.Petition.Status candidate : UnionState.Petition.Status.values()) {
				if (candidate.key().equals(data.getStringOr("status", ""))) {
					status = candidate;
				}
			}

			return new Sheet(UUID.fromString(data.getStringOr("id", "")), ResourceKey.create(Registries.DIMENSION, dimension),
				new BlockPos(bell[0], bell[1], bell[2]), UUID.fromString(data.getStringOr("culprit", "")), data.getStringOr("culprit_name", ""), demands,
				status, data.getIntArray("signature").orElse(new int[0]));
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	public static boolean isPetition(ItemStack stack) {
		return sheet(stack) != null;
	}

	/** How the petition item says it was answered; null if it isn't one. */
	public static UnionState.Petition.@Nullable Status status(ItemStack stack) {
		Sheet sheet = sheet(stack);
		return sheet != null ? sheet.status() : null;
	}

	/** The petition item has a signature on it. */
	public static boolean isSigned(ItemStack stack) {
		Sheet sheet = sheet(stack);
		return sheet != null && sheet.signature().length > 0;
	}

	/** The petition with this id in the player's inventory, or EMPTY. */
	private static ItemStack find(ServerPlayer player, UUID id) {
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			ItemStack stack = player.getInventory().getItem(slot);
			Sheet sheet = sheet(stack);
			if (sheet != null && sheet.id().equals(id)) {
				return stack;
			}
		}

		return ItemStack.EMPTY;
	}

	// ---- Reading it ----------------------------------------------------------------------------------------------------

	/** Right-click in the air with a petition: the sheet opens (with the mod on the client), or is read out in chat. */
	public static InteractionResult onUseItem(Player player, Level level, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		Sheet sheet = player.isSpectator() ? null : sheet(stack);
		if (sheet == null) {
			return InteractionResult.PASS;
		}

		if (player instanceof ServerPlayer serverPlayer) {
			PetitionScreenPayload payload = screen(serverPlayer, sheet);
			if (Platform.INSTANCE.canSend(serverPlayer, PetitionScreenPayload.TYPE)) {
				Platform.INSTANCE.send(serverPlayer, payload);
			} else {
				readOut(serverPlayer, payload);
			}

			level.playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0F, 1.0F);
		}

		return InteractionResult.SUCCESS;
	}

	private static PetitionScreenPayload screen(ServerPlayer player, Sheet sheet) {
		ServerLevel level = player.level().getServer().getLevel(sheet.dimension());
		UnionState state = level != null && Union.enabled() ? Union.at(level, sheet.bell()) : null;
		Optional<UnionState.Rally> rally = state != null ? state.rally().filter(r -> r.petition().filter(p -> p.id().equals(sheet.id())).isPresent())
			: Optional.empty();
		boolean mine = sheet.culprit().equals(player.getUUID());

		PetitionScreenPayload.State shown;
		Component term;
		int days = ConfigManager.get().rallies.petitionDays;
		if (sheet.status() == UnionState.Petition.Status.SIGNED) {
			shown = PetitionScreenPayload.State.SIGNED;
			term = signedTerm(rally, state);
		} else if (sheet.status() == UnionState.Petition.Status.REFUSED) {
			shown = PetitionScreenPayload.State.REFUSED;
			term = ServerText.tr("fairtrade.petition.term.refused").withStyle(ChatFormatting.DARK_RED);
		} else if (!mine) {
			shown = PetitionScreenPayload.State.FOREIGN;
			term = ServerText.tr("fairtrade.petition.term.foreign", sheet.culpritName());
		} else if (state != null && UnionMath.answerable(state, sheet.id(), player.getUUID()).isPresent()) {
			shown = PetitionScreenPayload.State.OPEN;
			term = ServerText.tr("fairtrade.petition.term.open", days);
		} else {
			shown = PetitionScreenPayload.State.CLOSED;
			term = ServerText.tr("fairtrade.petition.term.closed").withStyle(ChatFormatting.DARK_GRAY);
		}

		UnionState.Grievance grievance = state != null ? state.grievance(sheet.culprit()) : UnionState.Grievance.NONE;
		List<Component> demands = level != null ? demandLines(level, sheet.bell(), sheet.demands(), grievance) : List.of();
		List<Integer> signature = Arrays.stream(sheet.signature()).boxed().toList();
		return new PetitionScreenPayload(sheet.id(), ServerText.tr("fairtrade.petition.village", sheet.bell().getX(), sheet.bell().getZ()),
			ServerText.tr("fairtrade.petition.addressee", sheet.culpritName()), demands, term, shown.ordinal(),
			PetitionAnswerPayload.valid(signature) ? signature : List.of());
	}

	private static Component signedTerm(Optional<UnionState.Rally> rally, @Nullable UnionState state) {
		if (rally.isEmpty() || state == null) {
			return ServerText.tr("fairtrade.petition.term.done").withStyle(ChatFormatting.DARK_GREEN);
		}

		if (rally.get().active() || !rally.get().signed()) {
			return ServerText.tr("fairtrade.petition.term.broken").withStyle(ChatFormatting.DARK_RED);
		}

		long left = rally.get().petition().orElseThrow().deadline() - state.day();
		return ServerText.tr("fairtrade.petition.term.signed", Math.max(0L, left));
	}

	/**
	 * The demands, each on its own line and as things stand now: the prisoners by name and place (the culprit's own, if
	 * the village knows them), struck through once put right. A killing can't be put right: the line promises not to again.
	 */
	private static List<Component> demandLines(ServerLevel level, BlockPos bell, Set<UnionState.Reason> demands, UnionState.Grievance grievance) {
		List<UUID> blamed = grievance.prisoners();
		FairTradeConfig config = ConfigManager.get();
		List<Villager> villagers = Union.villagersOf(level, bell);
		List<Component> lines = new ArrayList<>();
		for (UnionState.Reason reason : UnionState.Reason.values()) {
			if (!demands.contains(reason)) {
				continue;
			}

			List<Villager> unmet = switch (reason) {
				case PRISONERS -> villagers.stream().filter(v -> (blamed.isEmpty() || blamed.contains(v.getUUID())) && Union.isPrisoner(v, config)).toList();
				case CHILDREN -> villagers.stream().filter(v -> Union.isLockedUpChild(v, config)).toList();
				case OVERWORK -> villagers.stream().filter(v -> Union.overworked(v, level, config)).toList();
				case HOMES -> grievance.wrecked().stream().filter(home -> level.getEntity(home.villager()) instanceof Villager v && v.isAlive()
					&& !Union.housed(level, v, home.bed())).map(home -> (Villager) level.getEntity(home.villager())).toList();
				case KILLING -> List.of();
			};
			boolean done = reason != UnionState.Reason.KILLING && unmet.isEmpty();
			MutableComponent line = ServerText.tr("fairtrade.petition.demand." + reason.key(), config.rallies.fairWorkHours);
			if (!unmet.isEmpty()) {
				List<Component> named = new ArrayList<>();
				for (Villager villager : unmet.subList(0, Math.min(NAMED, unmet.size()))) {
					named.add(ServerText.tr("fairtrade.petition.who", villager.getDisplayName(), villager.getBlockX(), villager.getBlockY(),
						villager.getBlockZ()));
				}

				line = ServerText.tr("fairtrade.petition.demand.named", line, ComponentUtils.formatList(named, Component.literal(", ")));
				if (unmet.size() > NAMED) {
					line = ServerText.tr("fairtrade.petition.demand.more", line, unmet.size() - NAMED);
				}
			}

			lines.add(done ? ServerText.tr("fairtrade.petition.demand.done", line).withStyle(ChatFormatting.DARK_GREEN, ChatFormatting.STRIKETHROUGH)
				: ServerText.tr("fairtrade.petition.demand.bullet", line));
		}

		return lines;
	}

	/** A player without the mod on their client: the sheet in chat, and a word on why they can't sign it. */
	private static void readOut(ServerPlayer player, PetitionScreenPayload payload) {
		player.sendSystemMessage(ServerText.tr("fairtrade.petition.title").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
		player.sendSystemMessage(payload.village().copy().withStyle(ChatFormatting.GRAY));
		payload.demands().forEach(player::sendSystemMessage);
		player.sendSystemMessage(payload.term());
		if (payload.sheetState() == PetitionScreenPayload.State.OPEN) {
			player.sendSystemMessage(ServerText.tr("fairtrade.petition.needs_mod").withStyle(ChatFormatting.DARK_GRAY));
		}
	}

	// ---- Answering it ----------------------------------------------------------------------------------------------

	/** The player signed the petition or refused it, on its sheet. */
	public static void answer(ServerPlayer player, PetitionAnswerPayload payload) {
		ItemStack stack = find(player, payload.id());
		Sheet sheet = sheet(stack);
		ServerLevel level = sheet != null ? player.level().getServer().getLevel(sheet.dimension()) : null;
		if (sheet == null || level == null || !Union.enabled() || payload.sign() && !PetitionAnswerPayload.valid(payload.signature())) {
			return;
		}

		// Only a village already loaded: an answer from the client doesn't load the world (it comes from the player's own
		// petition, but they can send it as often as they like).
		BlockPos bell = sheet.bell();
		UnionState state = Union.atLoaded(level, bell);
		if (state == null || UnionMath.answerable(state, sheet.id(), player.getUUID()).isEmpty()) {
			player.sendSystemMessage(ServerText.tr("fairtrade.petition.too_late").withStyle(ChatFormatting.GRAY));
			return;
		}

		Villager near = nearestVillager(level, bell, player);
		if (payload.sign()) {
			int days = ConfigManager.get().rallies.petitionDays;
			Union.save(level, bell, UnionMath.sign(state, state.day(), Union.tick(level), days));
			int[] signature = payload.signature().stream().mapToInt(Integer::intValue).toArray();
			replace(player, stack, item(new Sheet(sheet.id(), sheet.dimension(), bell, sheet.culprit(), sheet.culpritName(), sheet.demands(),
				UnionState.Petition.Status.SIGNED, signature)));
			player.sendSystemMessage(ServerText.tr("fairtrade.petition.signed", bell.getX(), bell.getZ(), days).withStyle(ChatFormatting.GREEN));
			if (near != null) {
				near.makeSound(SoundEvents.VILLAGER_YES);
				level.sendParticles(ParticleTypes.HAPPY_VILLAGER, near.getX(), near.getEyeY() + 0.3, near.getZ(), 5, 0.3, 0.2, 0.3, 0.0);
			}

			FairTrade.debug("{} signed the petition of the village at {}", player.getScoreboardName(), bell);
			return;
		}

		Union.save(level, bell, UnionMath.refuse(state, state.day(), Union.tick(level)));
		replace(player, stack, item(new Sheet(sheet.id(), sheet.dimension(), bell, sheet.culprit(), sheet.culpritName(), sheet.demands(),
			UnionState.Petition.Status.REFUSED, new int[0])));
		Component reply = ServerText.tr("fairtrade.petition.refusal." + (1 + level.getRandom().nextInt(REFUSAL_LINES)));
		if (near != null) {
			near.makeSound(SoundEvents.VILLAGER_NO);
			near.setUnhappyCounter(40);
			level.sendParticles(ParticleTypes.ANGRY_VILLAGER, near.getX(), near.getEyeY() + 0.3, near.getZ(), 3, 0.3, 0.2, 0.3, 0.0);
			player.sendSystemMessage(ServerText.tr("fairtrade.union.chant", near.getDisplayName(), reply).withStyle(ChatFormatting.RED));
		} else {
			player.sendSystemMessage(ServerText.tr("fairtrade.petition.refused_far", bell.getX(), bell.getZ(), reply).withStyle(ChatFormatting.RED));
		}

		FairTrade.debug("{} refused the petition of the village at {}", player.getScoreboardName(), bell);
	}

	private static @Nullable Villager nearestVillager(ServerLevel level, BlockPos bell, ServerPlayer player) {
		if (player.level() != level) {
			return null;
		}

		Villager nearest = null;
		for (Villager villager : Union.villagersOf(level, bell)) {
			if (villager.distanceTo(player) <= ANSWER_RADIUS && (nearest == null || villager.distanceToSqr(player) < nearest.distanceToSqr(player))) {
				nearest = villager;
			}
		}

		return nearest;
	}

	/** Puts the answered petition where the old one was. */
	private static void replace(ServerPlayer player, ItemStack old, ItemStack answered) {
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			if (player.getInventory().getItem(slot) == old) {
				player.getInventory().setItem(slot, answered);
				return;
			}
		}
	}

	// ---- Reports -----------------------------------------------------------------------------------------------------

	/** How the petition of a planned rally stands, for the bell's report; null without one. */
	static @Nullable Component reportLine(UnionState.Rally rally, long today) {
		return rally.petition().map(p -> switch (p.status()) {
			case HANDED -> ServerText.tr("fairtrade.union.report.petition.handed", rally.culpritName());
			case SIGNED -> ServerText.tr("fairtrade.union.report.petition.signed", rally.culpritName(), Math.max(0L, p.deadline() - today));
			case REFUSED -> ServerText.tr("fairtrade.union.report.petition.refused", rally.culpritName());
			case BROKEN -> ServerText.tr("fairtrade.union.report.petition.broken", rally.culpritName());
		}).map(line -> (Component) line.withStyle(ChatFormatting.GRAY)).orElse(null);
	}
}
