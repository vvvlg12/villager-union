# Заметки облачной сессии

Что облачная сессия (Claude Code в контейнере) не смогла проверить или доделать, и почему. Локальной сессии: пройти
по списку, собрать, прогнать и вычеркнуть.

## Сборка и тесты

- **Gradle-сборка в облаке невозможна.** Прокси контейнера не пускает на maven.fabricmc.net, maven.neoforged.net,
  libraries.minecraft.net и piston-meta.mojang.com (CONNECT отклонён политикой), а кэш Gradle пуст. Поэтому ни
  `:fabric-26.2`, `:fabric-26.3`, `:neoforge-*`, ни 1.21.1 здесь не компилируются, исходников Minecraft тоже нет.
- Что сделано вместо этого:
  - чистые классы (`core`, расчёты профсоюза, `OrderForm`, `Signature`, конфиг) компилируются javac 21 против
    заглушек DFU и Netty, и на них гоняются все JUnit-тесты, которым не нужен Minecraft (в том числе `LangFilesTest`
    и `ConfigLabelsTest`). Тесты кодеков (encode/parse) на заглушке DFU падают по построению: их 9, их надо прогнать
    локально;
  - экраны (`OrderFormScreen`, `PetitionScreen`, общий `client/paper`) компилируются против заглушек GUI и
    рисуются в PNG для проверки вёрстки;
  - остальной код (серверная логика с Minecraft, миксины, GameTest'ы, smoketest) вычитан глазами, но не
    скомпилирован.
- Пуш идёт в `0.3.0-sxykuf`; в `0.3.0` и `port-1.21.1` переносит локальная сессия после `./gradlew build`.

## Задача 1: бланк особого заказа

- Проверить компиляцию `Orders`, `OrderFormPayload` (7 полей в `StreamCodec.composite`), `OrderFormScreen`,
  `client/paper`, `OrdersTest`.
- Прогнать `OrdersTest` (клиентский GameTest) и посмотреть скриншоты `fairtrade_order_form`, `fairtrade_order_ticket`,
  `fairtrade_order_receipt`: бланк рассчитан на окно 427×240 GUI-пикселей (лист 320×~230).
- 1.21.1: экран бланка не собирается (как и остальные экраны), пришедший бланк пишется в чат; забрать заказ на
  клиенте 1.21.1 с модом пока нельзя (нечем расписаться). Вернуть экран в задаче порта.

## Задача 2: проверка 0.3.0

- Итог в AUDIT.md, раздел «0.3.0: проверка перед релизом».
- Новые игровые тесты, написанные, но не запускавшиеся: `RallyTest.reviewFindings` (свои пленники, убийство во время
  митинга, пакеты законов с дальним колоколом и `level.hasChunk`), `EscalationTest.freedPrisonerDies` и
  `swappedBlockIsNotBroken`, `OrdersTest.mapsOnlyAtTheHandOver` (мастерская картографа в 24 блоках от оружейника).
- Проверить компиляцию: `Union`, `UnionMath`, `UnionState` (`Grievance` теперь с полем `prisoners`, есть
  конструктор на 8 аргументов), `RallyBehavior`, `GolemWarning`, `Breakout` (`targets`, публичный `freeing`),
  `Orders`, `ConfigValues`, `ModProfiler` (разделы `crafting`, `union`), `VillagerMixin`.

## Задача 4: порт 1.21.1, этап 2

- Ветка `port-1.21.1` = вся работа 0.3.0 (задачи 1–3) + этап 2 порта. Собрать `:fabric-1.21.1` и
  `:neoforge-1.21.1` здесь нельзя (Maven закрыт), поэтому проверено так: общие экраны прогнаны через
  `port.java.replace` (тем же порядком правил, скрипт повторяет `gradle/port.gradle`) и скомпилированы вместе с
  `client/version` против заглушек с формой API 1.21.1; чистые классы и их JUnit-тесты тоже прогнаны через правила.
- Сверить с исходниками 1.21.1 (`genSources`) то, что взято по памяти:
  - `GuiGraphics`: `fill`, `renderOutline(x, y, w, h, color)`, `drawString(Font, Component|FormattedCharSequence|String,
    x, y, color, shadow)`, `renderComponentTooltip(Font, List<Component>, x, y)`, `pose()` (`PoseStack`:
    `pushPose/popPose/translate(x, y, z)/mulPose/scale(x, y, z)`), `com.mojang.math.Axis.ZP.rotation`;
  - `Screen`: `render` вызывает `renderBackground`, потом виджеты; `renderBackground(GuiGraphics, int, int, float)`;
    `mouseClicked(double, double, int)`, `mouseDragged(double, double, int, double, double)`,
    `mouseReleased(double, double, int)`, `keyPressed(int, int, int)`;
  - Fabric API 0.116: `ScreenEvents.AFTER_INIT`, `ScreenEvents.beforeRender(screen)` (5 аргументов), `Screens.getButtons`;
  - NeoForge 21.1: `ScreenEvent.Init.Post#addListener`, `ScreenEvent.Render.Pre`;
  - размер окна торговли 276×166 (`MerchantScreen`), `SimpleSoundInstance.forUI(SoundEvent, float, float)`.
- Прогнать в игре 1.21.1: планшет (обе страницы, «Подробнее»), петиция (подпись мышью), кнопка «Особый заказ» и
  бланк, квитанция (ПКМ), получение со второй подписью; таблички в руках митингующих.
- Не возвращено (почему, см. ARCHITECTURE.md, «1.21.1»): остальные экраны, призрак чертежа, миксины рендера жителя и
  окна торговли, игровые тесты (нет клиентских GameTest'ов в Fabric API 0.116, серверным нужна EULA).

## Задача 5: разрушенный дом жителя

- Новый игровой тест `RallyTest.homesWrecked` (не запускался). Проверить: `Union.onBlockBroken` на обоих загрузчиках
  (на NeoForge событие до разрушения, на Fabric после), `PoiManager.getType` в `Union.housed`, порт 1.21.1
  (`BedBlock.PART`, `MemoryModuleType.HOME` те же).

## Задача 6: речь, выкрики, достижения

- Не сверено с исходниками 26.x (Maven Mojang закрыт), проверить при сборке:
  - `SubmitNodeCollector.submitText(PoseStack, float x, float y, FormattedCharSequence, boolean shadow,
    Font.DisplayMode, int light, int color, int background, int outline)` (так в 1.21.9) в `SpeechBubbles`;
  - `CameraRenderState.orientation` (кватернион камеры); `submitLevel` теперь получает весь `CameraRenderState`
    (Fabric `context.levelState().cameraRenderState`, NeoForge `event.getLevelRenderState().cameraRenderState`);
  - `Minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false)`, `mc.gui.hud.getChat().addMessage(Component)`;
  - `MutableComponent.withColor(int)`, `MinecraftServer.getTickCount()`;
  - достижения: `AdvancementProgress.getCriterion`, `AdvancementHolder.value().requirements().requirements()`,
    в тесте `AdvancementsScreen(ClientAdvancements)`, `ClientAdvancements.get(Identifier)` и `setSelectedTab`;
  - JSON: иконка шедевра с `"components": {"minecraft:item_model": ...}`, условие NeoForge `neoforge:item_exists`.
- Игровые тесты написаны, не запускались: `AdvancementsTest` (новый, в `fabric.mod.json`) со скриншотами
  `fairtrade_speech_bubble`, `fairtrade_rally_chant`, `fairtrade_advancements`; проверки выдачи достижений добавлены в
  `RallyTest`, `EscalationTest`, `OrdersTest`, `ContractTest`, `TradingScenariosTest`, `LawsTest`, `TabletTest`,
  `BlueprintsTest`. Если какое-то не выдаётся в своём сценарии, сначала посмотреть, тем ли путём сценарий доходит до
  события (например, митинг командой не даёт «Митинг против тебя», только сам).
- Совет колокола и шедевр в игровых тестах проверены только выдачей по критерию: для совета нужен второй игрок онлайн,
  шедевр выпадает случайно.
- Посмотреть на скриншотах: читаемость пузыря на фоне неба и стен, хвостик «▼» под пузырём (шрифт по умолчанию),
  дрожание выкрика, пузырь над жителем с табличкой имени.
- Настройка `client.speech` в разделе «Только для этой игры» экрана настроек; `rallies.chant_seconds` в «Митингах».

## Задача 7: меловые значки

- Проверить компиляцию `UnionTabletPayload.Resident` (четвёртое поле `profession`, `ByteBufCodecs.STRING_UTF8`),
  `ChalkSketch.icon`, `UnionTabletScreen`, `TabletDetail`. Вёрстка проверена рендером экрана против заглушек GUI:
  значок 12 пикселей между головой и текстом, у причин и в журнале 9.
- `TabletTest` (не запускался) теперь требует пять профессий на доске; посмотреть `fairtrade_tablet_villagers` и
  `fairtrade_tablet_affairs`, `fairtrade_tablet_detail`: значки рисуются штрихами при анимации мела.

## Порт 1.21.1 после задач 5-7

- `port-1.21.1` = `0.3.0-sxykuf` (задачи 5-7) слиянием + отличия 1.21.1: `client/speech/**` в `port.exclude`,
  обработчик `SpeechPayload` в своём `FairTradeClient` (строка в чат или над хотбаром), свой `masterpiece.json` без
  `item_model`. Проверено: правила порта по чистым классам и JUnit (те же 216 тестов, 10 падают только на заглушке
  кодека), экраны планшета с новыми значками компилируются против заглушек 1.21.1.
- Сверить при сборке 1.21.1: `MutableComponent.withColor(int)`, `Gui.setOverlayMessage(Component, boolean)`,
  условие `neoforge:item_exists` в NeoForge 21.1, иконка `"icon": {"id": ...}` в 1.21.1 (формат 1.20.5+).
