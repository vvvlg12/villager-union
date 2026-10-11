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
