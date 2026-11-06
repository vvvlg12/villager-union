package com.vvvlg.fairtrade.client.config;

import com.google.gson.FieldNamingPolicy;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.ConfigValues;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.LetterSearch;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;

import org.jspecify.annotations.Nullable;

/**
 * The settings of config/fairtrade.json as a screen, for Mod Menu and /fairtrade config. Built from the config class itself, so every
 * setting shows up without extra code: on/off switches, choices, numbers and lists. Labels and tooltips come from
 * the lang files ("fairtrade.config.laws.death_enabled"), falling back to the field name. Changes apply on Done,
 * exactly like editing the file and running /fairtrade reload.
 */
public class ConfigScreen extends Screen {
	private static final int WIDGET_WIDTH = 110;
	private static final int ROW_HEIGHT = 24;
	private static final int ERROR = 0xFFFF5555;
	private static final int TEXT = 0xFFE0E0E0;
	/** Sections people change most come first, the technical ones last; anything not listed goes after these. */
	private static final List<String> SECTION_ORDER = List.of("features", "messages", "client", "pricing", "experience", "shops", "laws", "calendar", "leisure", "market", "crafting", "orders", "rallies", "blueprints", "effects",
		"market_board", "contract", "stay_at_shop", "commands", "detection");

	private final @Nullable Screen parent;
	private FairTradeConfig edited = ConfigManager.copy();
	private boolean confirmingReset;
	/** Every option by its path, e.g. "laws.death_enabled", in screen order. */
	private final Map<String, Option> options = new LinkedHashMap<>();
	private @Nullable OptionList list;
	/** Every row in screen order, for the search to pick from. */
	private final List<Row> rows = new ArrayList<>();
	private @Nullable EditBox search;
	/** What the search box holds, kept when the screen is rebuilt (a preset, a reset, a resize). */
	private String query = "";

	public ConfigScreen(@Nullable Screen parent) {
		super(Component.translatable("fairtrade.config.title"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		this.options.clear();
		this.confirmingReset = false;
		this.rows.clear();
		this.list = this.addRenderableWidget(new OptionList(this.minecraft, this.width, this.height - 112, 56));
		int searchWidth = Math.min(240, this.width - 40);
		this.search = this.addRenderableWidget(new EditBox(this.font, (this.width - searchWidth) / 2, 30, searchWidth, 20, Component.translatable("fairtrade.config.search")));
		this.search.setHint(Component.translatable("fairtrade.config.search.hint"));
		this.search.setMaxLength(64);
		this.search.setValue(this.query);
		this.search.setResponder(this::filter);
		if (this.onRemoteServer()) {
			// One row per line: the note is longer than a row on a small window.
			for (FormattedCharSequence line : this.font.split(Component.translatable("fairtrade.config.remote_server"), this.list.getRowWidth() - 8)) {
				this.add(new NoteEntry(line));
			}
		}

		this.add(new HeaderEntry(label("section.general", "General")));
		this.addFields(this.edited, "");
		if (!this.query.isBlank()) {
			this.filter(this.query);
		}

		// Price presets and a reset, on a row of their own above Done and Cancel.
		int presetsY = this.height - 50;
		int x = this.width / 2 - 154;
		for (ConfigValues.Preset preset : ConfigValues.Preset.values()) {
			this.addRenderableWidget(Button.builder(Component.translatable("fairtrade.config.preset." + preset.name().toLowerCase(Locale.ROOT)), button -> this.preset(preset))
				.tooltip(Tooltip.create(Component.translatable("fairtrade.config.preset." + preset.name().toLowerCase(Locale.ROOT) + ".tooltip")))
				.bounds(x, presetsY, 74, 20).build());
			x += 78;
		}

		this.addRenderableWidget(Button.builder(Component.translatable("fairtrade.config.reset"), this::reset)
			.bounds(x, presetsY, 74, 20).build());
		this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> this.done())
			.bounds(this.width / 2 - 154, this.height - 26, 150, 20).build());
		this.addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, button -> this.onClose())
			.bounds(this.width / 2 + 4, this.height - 26, 150, 20).build());
	}

	/** Adds an object's own settings, then each nested section under its own header. */
	private void addFields(Object target, String path) {
		List<Field> sections = new ArrayList<>();
		for (Field field : fields(target.getClass())) {
			String key = path.isEmpty() ? snake(field) : path + "." + snake(field);
			Option option = Option.of(this, target, field, key);
			if (option != null) {
				this.options.put(key, option);
				this.add(new OptionEntry(option, key));
			} else {
				sections.add(field);
			}
		}

		if (path.isEmpty()) {
			sections.sort(Comparator.comparingInt(field -> {
				int index = SECTION_ORDER.indexOf(snake(field));
				return index < 0 ? SECTION_ORDER.size() : index;
			}));
		}

		for (Field field : sections) {
			String key = path.isEmpty() ? snake(field) : path + "." + snake(field);
			Object section = get(field, target);
			if (section != null) {
				this.add(new HeaderEntry(label("section." + key, prettify(snake(field)))));
				this.addFields(section, key);
			}
		}
	}

	private void add(Row row) {
		this.rows.add(row);
		Objects.requireNonNull(this.list).add(row);
	}

	/**
	 * Shows only the settings the search finds, by letters (see {@link LetterSearch}): in the name, in the key
	 * ("laws.work_rate"), or a whole section whose title it finds. Empty: everything.
	 */
	private void filter(String text) {
		this.query = text;
		if (this.list == null) {
			return;
		}

		boolean all = text.isBlank();
		List<Row> shown = new ArrayList<>();
		HeaderEntry header = null;
		boolean headerShown = false;
		boolean wholeSection = false;
		for (Row row : this.rows) {
			if (row instanceof HeaderEntry entry) {
				header = entry;
				wholeSection = !all && LetterSearch.matches(text, entry.title.getString());
				headerShown = all || wholeSection;
				if (headerShown) {
					shown.add(entry);
				}
			} else if (row instanceof OptionEntry entry) {
				if (all || wholeSection || entry.matches(text)) {
					if (!headerShown && header != null) {
						shown.add(header);
						headerShown = true;
					}

					shown.add(entry);
				}
			} else {
				shown.add(row);
			}
		}

		this.list.show(shown);
		this.list.setScrollAmount(0);
	}

	/** Types into the search box, for tests. */
	public void search(String text) {
		if (this.search != null) {
			this.search.setValue(text);
		}

		this.filter(text);
	}

	/** How many settings the screen shows now, for tests. */
	public int shownSettings() {
		return this.list == null ? 0 : (int) this.list.children().stream().filter(row -> row instanceof OptionEntry).count();
	}

	/** Keeps what was typed so far, sets the preset's prices and shows the result; nothing is saved before Done. */
	private void preset(ConfigValues.Preset preset) {
		this.keepTyped();
		ConfigValues.apply(this.edited, preset);
		this.rebuildWidgets();
	}

	/** Every setting back to its default, after a second click; saved on Done. */
	private void reset(@Nullable Button button) {
		if (!this.confirmingReset) {
			this.confirmingReset = true;
			if (button != null) {
				button.setMessage(Component.translatable("fairtrade.config.reset_confirm"));
			}

			return;
		}

		this.edited = new FairTradeConfig();
		this.rebuildWidgets();
	}

	private void keepTyped() {
		for (Option option : this.options.values()) {
			if (option.valid()) {
				option.write();
			}
		}
	}

	private void done() {
		for (Option option : this.options.values()) {
			if (!option.valid()) {
				// Stay on the screen; the bad value is shown in red.
				return;
			}
		}

		for (Option option : this.options.values()) {
			option.write();
		}

		FairTradeConfig result = this.edited;
		// In a single player world the server thread reads the settings and the shop cache: change them there.
		IntegratedServer server = this.minecraft.getSingleplayerServer();
		if (server != null) {
			server.execute(() -> ConfigManager.apply(result));
		} else {
			ConfigManager.apply(result);
		}

		this.onClose();
	}

	/** Connected to someone else's server, whose own settings apply: the screen then shows a note saying so. */
	public boolean onRemoteServer() {
		return this.minecraft.getConnection() != null && !this.minecraft.isLocalServer();
	}

	/** The widget of one setting, by path ("laws.death_enabled"), for tests. */
	public @Nullable AbstractWidget widget(String key) {
		Option option = this.options.get(key);
		return option != null ? option.widget : null;
	}

	/** Presses a preset button, for tests. */
	public void pressPreset(ConfigValues.Preset preset) {
		this.preset(preset);
	}

	/** Presses Reset all, for tests (twice to confirm). */
	public void pressReset() {
		this.reset(null);
	}

	/** Presses Done, for tests. */
	public void pressDone() {
		this.done();
	}

	@Override
	public void onClose() {
		this.minecraft.gui.setScreen(this.parent);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractRenderState(graphics, mouseX, mouseY, a);
		graphics.centeredText(this.font, this.title, this.width / 2, 12, 0xFFFFFFFF);
	}

	private static List<Field> fields(Class<?> type) {
		return Arrays.stream(type.getDeclaredFields())
			.filter(f -> Modifier.isPublic(f.getModifiers()) && !Modifier.isStatic(f.getModifiers()) && !f.getName().equals("configVersion"))
			.toList();
	}

	private static String snake(Field field) {
		return FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES.translateName(field);
	}

	private static String prettify(String snake) {
		String words = snake.replace('_', ' ');
		return words.isEmpty() ? words : Character.toUpperCase(words.charAt(0)) + words.substring(1);
	}

	private static MutableComponent label(String key, String fallback) {
		return Component.translatableWithFallback("fairtrade.config." + key, fallback);
	}

	private static @Nullable Object get(Field field, Object target) {
		try {
			return field.get(target);
		} catch (IllegalAccessException e) {
			throw new IllegalStateException("config field " + field + " is not public", e);
		}
	}

	private static void set(Field field, Object target, Object value) {
		try {
			field.set(target, value);
		} catch (IllegalAccessException e) {
			throw new IllegalStateException("config field " + field + " is not public", e);
		}
	}

	/** One setting: its widget, and how to check and store what the widget holds. */
	private abstract static class Option {
		final Field field;
		final Object target;
		final Component label;
		final AbstractWidget widget;

		Option(Field field, Object target, Component label, AbstractWidget widget) {
			this.field = field;
			this.target = target;
			this.label = label;
			this.widget = widget;
		}

		abstract boolean valid();

		abstract void write();

		/** The option for a setting, or null for a nested section. */
		@SuppressWarnings({"unchecked", "rawtypes"})
		static @Nullable Option of(ConfigScreen screen, Object target, Field field, String key) {
			Class<?> type = field.getType();
			Object value = get(field, target);
			Component label = label(key, prettify(snake(field)));
			AbstractWidget widget;
			if (type == boolean.class) {
				CycleButton<Boolean> button = CycleButton.onOffBuilder((Boolean) value).displayOnlyValue()
					.create(0, 0, WIDGET_WIDTH, 20, label);
				widget = button;
				tooltip(widget, key);
				return new Option(field, target, label, widget) {
					@Override
					boolean valid() {
						return true;
					}

					@Override
					void write() {
						set(this.field, this.target, button.getValue());
					}
				};
			}

			if (type.isEnum()) {
				List<Object> values = List.of(type.getEnumConstants());
				CycleButton<Object> button = CycleButton.builder(v -> label("enum." + ((Enum) v).name().toLowerCase(Locale.ROOT), ((Enum) v).name()), value)
					.withValues(values).displayOnlyValue().create(0, 0, WIDGET_WIDTH, 20, label);
				widget = button;
				tooltip(widget, key);
				return new Option(field, target, label, widget) {
					@Override
					boolean valid() {
						return true;
					}

					@Override
					void write() {
						set(this.field, this.target, button.getValue());
					}
				};
			}

			if (type == int.class || type == double.class || type == String.class || type == List.class) {
				EditBox box = new EditBox(screen.font, 0, 0, WIDGET_WIDTH, 20, label);
				box.setMaxLength(256);
				ConfigValues.Kind kind = type == double.class ? ConfigValues.kind(key) : ConfigValues.Kind.NUMBER;
				box.setValue(type == double.class ? ConfigValues.format(kind, (Double) value) : text(value));
				widget = box;
				tooltip(widget, key);
				Option option = new Option(field, target, label, widget) {
					@Override
					boolean valid() {
						return parse(this.field, kind, box.getValue()) != null;
					}

					@Override
					void write() {
						set(this.field, this.target, Objects.requireNonNull(parse(this.field, kind, box.getValue())));
					}
				};
				box.setResponder(text -> box.setTextColor(option.valid() ? TEXT : ERROR));
				return option;
			}

			return null;
		}

		/** The setting's own tooltip, or for percent fields a general one on how to type them. */
		private static void tooltip(AbstractWidget widget, String key) {
			String tooltipKey = "fairtrade.config." + key + ".tooltip";
			ConfigValues.Kind kind = ConfigValues.kind(key);
			if (Language.getInstance().has(tooltipKey)) {
				widget.setTooltip(Tooltip.create(Component.translatable(tooltipKey)));
			} else if (kind != ConfigValues.Kind.NUMBER) {
				widget.setTooltip(Tooltip.create(Component.translatable("fairtrade.config.hint." + kind.name().toLowerCase(Locale.ROOT))));
			}
		}

		private static String text(@Nullable Object value) {
			if (value instanceof List<?> items) {
				return String.join(", ", items.stream().map(String::valueOf).toList());
			}

			return String.valueOf(value);
		}

		/** The value typed into a box, or null if it isn't one; ranges are clamped later by the config itself. */
		private static @Nullable Object parse(Field field, ConfigValues.Kind kind, String text) {
			String trimmed = text.trim();
			try {
				if (field.getType() == int.class) {
					return Integer.parseInt(trimmed);
				} else if (field.getType() == double.class) {
					return ConfigValues.parse(kind, trimmed);
				} else if (field.getType() == String.class) {
					return trimmed.isEmpty() ? null : trimmed;
				}

				List<String> parts = trimmed.isEmpty() ? List.of() : Arrays.stream(trimmed.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
				boolean integers = field.getGenericType() instanceof ParameterizedType generic && generic.getActualTypeArguments()[0] == Integer.class;
				return integers ? new ArrayList<>(parts.stream().map(Integer::parseInt).toList()) : new ArrayList<>(parts);
			} catch (NumberFormatException e) {
				return null;
			}
		}
	}

	private class OptionList extends ContainerObjectSelectionList<Row> {
		OptionList(Minecraft minecraft, int width, int height, int y) {
			super(minecraft, width, height, y, ROW_HEIGHT);
		}

		void add(Row entry) {
			this.addEntry(entry);
		}

		void show(List<Row> entries) {
			this.replaceEntries(entries);
		}

		@Override
		public int getRowWidth() {
			return Math.min(ConfigScreen.this.width - 40, 420);
		}
	}

	private abstract static class Row extends ContainerObjectSelectionList.Entry<Row> {
	}

	private class OptionEntry extends Row {
		private final Option option;
		private final String key;

		OptionEntry(Option option, String key) {
			this.option = option;
			this.key = key;
		}

		boolean matches(String query) {
			return LetterSearch.matches(query, this.option.label.getString()) || LetterSearch.matches(query, this.key);
		}

		@Override
		public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float a) {
			AbstractWidget widget = this.option.widget;
			widget.setPosition(this.getContentRight() - widget.getWidth(), this.getContentY());
			widget.extractRenderState(graphics, mouseX, mouseY, a);
			int labelWidth = this.getContentWidth() - widget.getWidth() - 8;
			Component label = this.option.label;
			if (ConfigScreen.this.font.width(label) > labelWidth) {
				label = Component.literal(ConfigScreen.this.font.plainSubstrByWidth(label.getString(), labelWidth - 6) + "...");
			}

			graphics.text(ConfigScreen.this.font, label, this.getContentX(), this.getContentY() + 6, TEXT);
		}

		@Override
		public List<? extends GuiEventListener> children() {
			return List.of(this.option.widget);
		}

		@Override
		public List<? extends NarratableEntry> narratables() {
			return List.of(this.option.widget);
		}
	}

	private class HeaderEntry extends Row {
		private final Component title;

		HeaderEntry(Component title) {
			this.title = title.copy().withStyle(style -> style.withBold(true).withUnderlined(true));
		}

		@Override
		public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float a) {
			graphics.centeredText(ConfigScreen.this.font, this.title, this.getContentXMiddle(), this.getContentY() + 8, 0xFFFFFFFF);
		}

		@Override
		public List<? extends GuiEventListener> children() {
			return List.of();
		}

		@Override
		public List<? extends NarratableEntry> narratables() {
			return List.of();
		}
	}

	private class NoteEntry extends Row {
		private final FormattedCharSequence text;

		NoteEntry(FormattedCharSequence text) {
			this.text = text;
		}

		@Override
		public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float a) {
			graphics.centeredText(ConfigScreen.this.font, this.text, this.getContentXMiddle(), this.getContentY() + 8, 0xFFFFAA00);
		}

		@Override
		public List<? extends GuiEventListener> children() {
			return List.of();
		}

		@Override
		public List<? extends NarratableEntry> narratables() {
			return List.of();
		}
	}
}
