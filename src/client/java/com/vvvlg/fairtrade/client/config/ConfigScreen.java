package com.vvvlg.fairtrade.client.config;

import com.google.gson.FieldNamingPolicy;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.util.ArrayList;
import java.util.Arrays;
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
import net.minecraft.locale.Language;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import org.jspecify.annotations.Nullable;

/**
 * The settings of config/fairtrade.json as a screen, for Mod Menu. Built from the config class itself, so every
 * setting shows up without extra code: on/off switches, choices, numbers and lists. Labels and tooltips come from
 * the lang files ("fairtrade.config.laws.death_enabled"), falling back to the field name. Changes apply on Done,
 * exactly like editing the file and running /fairtrade reload.
 */
public class ConfigScreen extends Screen {
	private static final int WIDGET_WIDTH = 110;
	private static final int ROW_HEIGHT = 24;
	private static final int ERROR = 0xFFFF5555;
	private static final int TEXT = 0xFFE0E0E0;

	private final @Nullable Screen parent;
	private final FairTradeConfig edited = ConfigManager.copy();
	/** Every option by its path, e.g. "laws.death_enabled", in screen order. */
	private final Map<String, Option> options = new LinkedHashMap<>();
	private @Nullable OptionList list;

	public ConfigScreen(@Nullable Screen parent) {
		super(Component.translatable("fairtrade.config.title"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		this.options.clear();
		this.list = this.addRenderableWidget(new OptionList(this.minecraft, this.width, this.height - 64, 32));
		if (this.minecraft.getConnection() != null && !this.minecraft.isLocalServer()) {
			this.list.add(new NoteEntry(Component.translatable("fairtrade.config.remote_server")));
		}

		this.list.add(new HeaderEntry(label("section.general", "General")));
		this.addFields(this.edited, "");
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
				Objects.requireNonNull(this.list).add(new OptionEntry(option));
			} else {
				sections.add(field);
			}
		}

		for (Field field : sections) {
			String key = path.isEmpty() ? snake(field) : path + "." + snake(field);
			Object section = get(field, target);
			if (section != null) {
				Objects.requireNonNull(this.list).add(new HeaderEntry(label("section." + key, prettify(snake(field)))));
				this.addFields(section, key);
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

		ConfigManager.apply(this.edited);
		this.onClose();
	}

	/** The widget of one setting, by path ("laws.death_enabled"), for tests. */
	public @Nullable AbstractWidget widget(String key) {
		Option option = this.options.get(key);
		return option != null ? option.widget : null;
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
				box.setValue(text(value));
				widget = box;
				tooltip(widget, key);
				Option option = new Option(field, target, label, widget) {
					@Override
					boolean valid() {
						return parse(this.field, box.getValue()) != null;
					}

					@Override
					void write() {
						set(this.field, this.target, Objects.requireNonNull(parse(this.field, box.getValue())));
					}
				};
				box.setResponder(text -> box.setTextColor(option.valid() ? TEXT : ERROR));
				return option;
			}

			return null;
		}

		private static void tooltip(AbstractWidget widget, String key) {
			String tooltipKey = "fairtrade.config." + key + ".tooltip";
			if (Language.getInstance().has(tooltipKey)) {
				widget.setTooltip(Tooltip.create(Component.translatable(tooltipKey)));
			}
		}

		private static String text(@Nullable Object value) {
			if (value instanceof List<?> items) {
				return String.join(", ", items.stream().map(String::valueOf).toList());
			}

			return String.valueOf(value);
		}

		/** The value typed into a box, or null if it isn't one; ranges are clamped later by the config itself. */
		private static @Nullable Object parse(Field field, String text) {
			String trimmed = text.trim();
			try {
				if (field.getType() == int.class) {
					return Integer.parseInt(trimmed);
				} else if (field.getType() == double.class) {
					double number = Double.parseDouble(trimmed.replace(',', '.'));
					return Double.isFinite(number) ? number : null;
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

		@Override
		public int getRowWidth() {
			return Math.min(ConfigScreen.this.width - 40, 420);
		}
	}

	private abstract static class Row extends ContainerObjectSelectionList.Entry<Row> {
	}

	private class OptionEntry extends Row {
		private final Option option;

		OptionEntry(Option option) {
			this.option = option;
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
		private final Component text;

		NoteEntry(Component text) {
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
