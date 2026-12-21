# Fair Trade — архитектура (Фаза 0)

Документ описывает, **как** мод встраивается в Minecraft 26.3. Все имена классов, методов и
сигнатуры ниже взяты из декомпилированных исходников 26.3 (`./gradlew genSources`, Vineflower)
и там, где это важно для mixin'ов, дополнительно сверены по байткоду (`javap -c`).
Источник истины по требованиям — `FAIRTRADE_SPEC.md`; здесь — как их реализовать.

---

## 1. Окружение

| Что | Версия | Откуда |
|---|---|---|
| Minecraft | 26.3 (release) | meta.fabricmc.net `/v2/versions/game` |
| Fabric Loader | 0.19.5 | meta.fabricmc.net `/v2/versions/loader` |
| Fabric API | 0.161.0+26.3 | maven.fabricmc.net, совпадает с веткой `26.3` fabric-example-mod |
| Fabric Loom | 1.18.2 (плагин `net.fabricmc.fabric-loom`) | maven.fabricmc.net; шаблон использует `1.18-SNAPSHOT`, я закрепил релиз |
| Gradle | 9.7.1 | wrapper из официального шаблона |
| Java | 25 (Temurin 25.0.4 установлена) | |
| MixinExtras | 0.5.5 (идёт с Loader) | |

- Маппинги не подключаются: 26.x не обфусцирован, Yarn для 26.3 нет (`/v2/versions/yarn/26.3` пуст).
- `splitEnvironmentSourceSets()`: серверное ядро (`src/main`) физически не может сослаться на клиентский код (`src/client`).
- Пакет мода: `com.vvvlg.fairtrade` (легко переименовать, пока кода почти нет).
- Важные переезды пакетов в 26.x, чтобы не искать по памяти: `Villager`, `AbstractVillager`, `VillagerProfession`, `VillagerData` лежат в
  `net.minecraft.world.entity.npc.villager`; `WanderingTrader` — в `net.minecraft.world.entity.npc.wanderingtrader`;
  типы сущностей — `EntityTypes.VILLAGER`; `Identifier` вместо `ResourceLocation`.

---

## 2. Найденные точки перехвата (реальные сигнатуры 26.3)

### 2.1 Взаимодействие игрока и начало торговли — `Villager`

```java
// net.minecraft.world.entity.npc.villager.Villager
public InteractionResult mobInteract(Player player, InteractionHand hand)
private void startTrading(Player player)          // (Lnet/minecraft/world/entity/player/Player;)V
private void updateSpecialPrices(Player player)   // (Lnet/minecraft/world/entity/player/Player;)V
private void resetSpecialPrices()                 // ()V
public void setTradingPlayer(@Nullable Player player)  // override AbstractVillager
```

Порядок в `mobInteract` (сервер): если в руке яйцо призыва, житель мёртв, **уже торгует или спит** —
ванильное поведение, торговли нет. Ребёнок — `setUnhappy()`. Если офферов нет (безработный, нитвит) —
`CONSUME`. Иначе `startTrading(player)`:

```java
private void startTrading(final Player player) {
    this.updateSpecialPrices(player);     // 1. спец-цены
    this.setTradingPlayer(player);        // 2. привязка игрока
    this.openTradingScreen(player, this.getDisplayName(), this.getVillagerData().level()); // 3. экран + офферы
}
```

`startTrading` вызывается **только** из `mobInteract`.

### 2.2 Спец-цены — `Villager#updateSpecialPrices`

```java
private void updateSpecialPrices(final Player player) {
    this.resetSpecialPrices();                                   // обнуляет specialPriceDiff у всех офферов
    int reputation = this.getPlayerReputation(player);
    ... HERO_OF_THE_VILLAGE ...
    for (MerchantOffer offer : merchantOffers) {
        if (reputation != 0) offer.addToSpecialPriceDiff(-Mth.floor(reputation * offer.getPriceMultiplier()));
        if (heroModifier > 0.0) offer.addToSpecialPriceDiff(-Math.max(costReduction, 1));
    }
    Player tradingPlayer = this.getTradingPlayer();              // <-- наша точка вставки (единственный вызов в методе)
    if (tradingPlayer != null && !merchantOffers.isEmpty()) {
        ... menu.updateSellItem(); tradingPlayer.sendMerchantOffers(...);
    }
}
```

Кроме `startTrading` этот метод вызывают: `restock()`, `catchUpDemand()`, `postDataManipulated()`,
`updateTrades()` (повышение уровня), `gossip()`, `onReputationEventFrom()` — т.е. **во время открытой торговли
цены пересчитываются заново**, и наш модификатор должен переприменяться при каждом вызове.

Байткод: в `updateSpecialPrices` ровно один `invokevirtual Villager.getTradingPlayer()Lnet/minecraft/world/entity/player/Player;` —
после цикла скидок и до отправки офферов клиенту. Это стабильный якорь для `@At(INVOKE)`.

### 2.3 Конец торговли

```java
// net.minecraft.world.inventory.MerchantMenu
public void removed(Player player)  // → this.trader.setTradingPlayer(null)

// net.minecraft.world.entity.npc.villager.AbstractVillager
protected void stopTrading()         // → this.setTradingPlayer(null); вызывается из teleport(), die()
public @Nullable Player getTradingPlayer()
public boolean isTrading()
public MerchantOffers getOffers()    // лениво генерирует офферы; на клиенте бросает IllegalStateException
public void setUnhappyCounter(int value)

// Villager.setTradingPlayer(null) → super.setTradingPlayer(null) → stopTrading() (если раньше игрок был)
```

Все пути закрытия (закрыл экран, отошёл дальше 4 блоков — `stillValid`, телепорт, смерть, пустые офферы
в `customServerAiStep`) сходятся в `Villager#setTradingPlayer(null)`.

### 2.4 Оффер — `MerchantOffer`

```java
// net.minecraft.world.item.trading.MerchantOffer
public ItemStack getBaseCostA()
public ItemStack getCostA()                 // baseCostA с количеством getModifiedCostCount(...)
private int getModifiedCostCount(ItemCost cost) {
    int basePrice = cost.count();
    int demandDiff = Math.max(0, Mth.floor(basePrice * this.demand * this.priceMultiplier));
    return Mth.clamp(basePrice + demandDiff + this.specialPriceDiff, 1, cost.itemStack().getMaxStackSize());
}
public void addToSpecialPriceDiff(int add)
public void resetSpecialPriceDiff()
public int getSpecialPriceDiff()
public void setSpecialPriceDiff(int value)
public float getPriceMultiplier()
public int getDemand()
// CODEC сериализует specialPriceDiff в NBT как "specialPrice"; STREAM_CODEC отправляет его клиенту
```

- Скидки/наценки меняют **только costA** (costB не трогается ни ванилью, ни нами).
- Итоговая цена ванилью зажата в `[1, maxStackSize]` — требование «цена ≥ 1» выполняется автоматически.

### 2.5 Отображение у ванильного клиента

```java
// net.minecraft.client.gui.screens.inventory.MerchantScreen
private void extractAndDecorateCostA(GuiGraphicsExtractor g, ItemStack costA, ItemStack baseCostA, int x, int y)
// если costA.count != baseCostA.count — рисует базовую цену зачёркнутой и новую рядом
```

Клиент считает `getCostA()` сам из присланных `specialPriceDiff`. Наценка отображается так же, как ванильная
скидка (база зачёркнута, рядом новая цена) — **мод на клиенте для цен не нужен**.

### 2.6 Рабочее место — память `JOB_SITE`

```java
// net.minecraft.world.entity.ai.memory.MemoryModuleType
public static final MemoryModuleType<GlobalPos> JOB_SITE;
public static final MemoryModuleType<GlobalPos> MEETING_POINT;

// net.minecraft.world.entity.ai.Brain
public <U> Optional<U> getMemory(MemoryModuleType<U> type)

// net.minecraft.world.entity.npc.villager.VillagerProfession (record)
Predicate<Holder<PoiType>> heldJobSite()
Predicate<Holder<PoiType>> acquirableJobSite()
static ResourceKey<VillagerProfession> NONE, NITWIT, LIBRARIAN, ...

// Villager
public VillagerData getVillagerData()   // .profession(): Holder<VillagerProfession>, .level(): int
```

Ванильный `ValidateNearbyPoi` стирает `JOB_SITE`, только когда житель ближе 16 блоков к точке. Поэтому
существование якоря проверяем сами через `PoiManager#exists(pos, profession.heldJobSite())`.

### 2.7 Расписание и активности

В 26.x расписание — это **environment-атрибут**, а не `Schedule`:

```java
// net.minecraft.world.attribute.EnvironmentAttributes
EnvironmentAttribute<Activity> VILLAGER_ACTIVITY        // id "minecraft:gameplay/villager_activity"
EnvironmentAttribute<Activity> BABY_VILLAGER_ACTIVITY

// net.minecraft.world.level.LevelReader
EnvironmentAttributeReader environmentAttributes();
// EnvironmentAttributeReader
<V> V getValue(EnvironmentAttribute<V> attribute, Vec3 pos)

// Brain
public void setSchedule(EnvironmentAttribute<Activity> schedule)
public void updateActivityFromSchedule(EnvironmentAttributeSystem attrs, long gameTime, Vec3 pos)
public boolean isActive(Activity activity)
public Optional<Activity> getActiveNonCoreActivity()
```

Таймлайн `data/minecraft/timeline/villager_schedule.json` (datapack-переопределяемый):
`10 IDLE → 2000 WORK → 9000 MEET → 11000 IDLE → 12000 REST`. Он входит в тег `#minecraft:universal`,
который подключён и к Верхнему миру, и к Незеру, и к Энду — расписание работает везде.

Активность `WORK` у взрослого жителя требует `JOB_SITE = VALUE_PRESENT` (`Villager.BRAIN_PROVIDER`).

```java
// net.minecraft.world.entity.ai.behavior.VillagerGoalPackages
public static ImmutableList<Pair<Integer, ? extends BehaviorControl<? super Villager>>>
    getWorkPackage(Holder<VillagerProfession> profession, float speedModifier)
```

Рабочий пакет уже держит жителя у места: `WorkAtPoi` (у фермера `WorkAtComposter`),
`StrollAroundPoi(JOB_SITE, 0.4F, 4)`, `StrollToPoi(JOB_SITE, 0.4F, 1, 10)`,
`SetWalkTargetFromBlockMemory(JOB_SITE, speed, 9, 100, 1200)`, плюс `HarvestFarmland`/`UseBonemeal`.

### 2.8 POI

```java
// net.minecraft.server.level.ServerLevel
public PoiManager getPoiManager()
public void updatePOIOnBlockStateChange(BlockPos pos, BlockState oldState, BlockState newState) // все добавления/удаления POI

// net.minecraft.world.entity.ai.village.poi.PoiManager
public Optional<BlockPos> findClosest(Predicate<Holder<PoiType>> p, BlockPos center, int radius, PoiManager.Occupancy occ)
public long getCountInRange(Predicate<Holder<PoiType>> p, BlockPos center, int radius, PoiManager.Occupancy occ)
public Stream<PoiRecord> getInRange(Predicate<Holder<PoiType>> p, BlockPos center, int radius, PoiManager.Occupancy occ)
public boolean exists(BlockPos pos, Predicate<Holder<PoiType>> p)
public Optional<Holder<PoiType>> getType(BlockPos pos)
public boolean existsAtPosition(ResourceKey<PoiType> type, BlockPos pos)
public enum Occupancy { HAS_SPACE, IS_OCCUPIED, ANY }

// net.minecraft.world.entity.ai.village.poi.PoiTypes
ResourceKey<PoiType> MEETING, LIBRARIAN, ARMORER, ...   // колокол = MEETING
```

### 2.9 Транспорт, сон, проходимость

```java
// net.minecraft.world.entity.Entity
public boolean isPassenger()            // getVehicle() != null — лодка, вагонетка, что угодно
public @Nullable Entity getVehicle()
// net.minecraft.world.entity.LivingEntity
public boolean isSleeping()
// net.minecraft.world.level.pathfinder.WalkNodeEvaluator
public static PathType getPathTypeStatic(Mob mob, BlockPos pos)
// net.minecraft.world.entity.Mob
public float getPathfindingMalus(PathType type)
```

### 2.10 Прочее

```java
// net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader
public InteractionResult mobInteract(Player, InteractionHand)
//   → setTradingPlayer(player); openTradingScreen(player, name, 1);  — updateSpecialPrices НЕТ

// actionbar
public void ServerPlayer#sendOverlayMessage(Component message)
// текст с запасным вариантом для клиента без мода
static MutableComponent Component.translatableWithFallback(String key, @Nullable String fallback, Object... args)

// права команд (26.x: PermissionCheck вместо int)
Commands.hasPermission(PermissionCheck) ; Commands.LEVEL_ALL ; Commands.LEVEL_GAMEMASTERS

// освещение / небо
default int BlockAndLightGetter#getBrightness(LightLayer layer, BlockPos pos)
default boolean BlockAndLightGetter#canSeeSky(BlockPos pos)

// сброс профессии (важно для доски объявлений)
ResetProfession: если JOB_SITE отсутствует && xp == 0 && level <= 1 → профессия NONE
Villager#setVillagerData: если профессия сменилась — offers = null
```

### 2.11 Fabric API 0.161.0+26.3 (проверено по jar'ам)

| Задача | API |
|---|---|
| datapack-правила + `/reload` | `ResourceLoader.get(PackType.SERVER_DATA).registerReloadListener(Identifier, PreparableReloadListener)`, `SimpleReloadListener<T>` (resource-loader **v1**; v0 в этой версии уже нет) |
| команды | `CommandRegistrationCallback.EVENT` → `(CommandDispatcher<CommandSourceStack>, CommandBuildContext, Commands.CommandSelection)` |
| S2C-пакет (Фаза 2) | `PayloadTypeRegistry.clientboundPlay().register(type, codec)`, `ServerPlayNetworking.canSend(player, type)` / `send(...)` |
| плашка в экране торговли (Фаза 2) | `ScreenEvents.AFTER_INIT` + `ScreenEvents.afterExtract(screen)` — без mixin'а |
| GameTest | `@net.fabricmc.fabric.api.gametest.v1.GameTest`; в Loom: `fabricApi.configureTests { ... }` |
| convention-теги | `#c:chests`, `#c:barrels`, `#c:bookshelves` (fabric-convention-tags-v2) |

---

## 3. Где ТЗ расходится с игрой, и что я предлагаю

1. **В 26.3 спец-цены НЕ сбрасываются при закрытии торговли.** `Villager` не переопределяет `stopTrading`,
   `resetSpecialPrices` вызывается только в начале `updateSpecialPrices`. Более того, `specialPriceDiff`
   сохраняется в NBT (`"specialPrice"`). Ванилле это не мешает (при следующем открытии всё пересчитывается),
   но наша наценка осталась бы в сохранении. **Решение:** на `setTradingPlayer(null)` мы сами обнуляем
   `specialPriceDiff` у всех офферов. Это снимает и ванильную репутационную дельту, но ваниль её
   всё равно пересчитывает при следующем открытии — поведение не меняется. Даже при краше посреди торговли
   наценка «сгорит» при следующем открытии: навсегда ничего не запекается.

2. **Потолок цены = размер стака (64).** Ваниль зажимает `costA` в `[1, 64]`. Штраф ×2 для книги за 38
   изумрудов даст 64, а не 76. Обойти это нельзя, не ломая слот оплаты. Предлагаю принять как ограничение
   (для узников в лодке по умолчанию и так отказ).

3. **Радиус колокола 64 мал.** У всех 5 типов деревень в `worldgen/structure/village_*.json`
   `max_distance_from_center = 80`: дома на окраине могут стоять до ~80 блоков от центра, где колокол.
   **Дефолт 80.** Цена поиска: `PoiManager` при r=80 обходит 13×13 чанков — приемлемо
   при ленивой оценке и кэше на 30 с (ваниль сама ищет громоотводы в r=128).
   **Замер (Фаза 1):** клиентский GameTest `VillageSurveyTest` сгенерировал 25 деревень (plains, savanna,
   desert, taiga, snowy; сид `fairtrade`) и измерил 165 рабочих мест внутри кусков деревенских структур:
   до ближайшего колокола — медиана 31,9, p90 54,5, **максимум 72,7**; дальше 64 — 6 мест (3,6%),
   дальше 80 — ни одного. Вручную то же самое показывает `/fairtrade debug village [радиус]`.

4. **`OFF_HOURS`.** Подтверждено: ваниль не даёт торговать со спящим (`mobInteract` → `isSleeping()`).
   Рабочее время определяем по **расписанию**, а не по активной активности Brain:
   `level.environmentAttributes().getValue(VILLAGER_ACTIVITY, villager.position()) == Activity.WORK`.
   Так учитывается переопределённый датапаком таймлайн, а паника/рейд не превращаются в «нерабочее время».

5. **`AWAY` без поведения «держаться лавки» (до Фазы 2).** Ванильный рабочий AI держит жителя в ~4–9 блоках
   от места, а фермер уходит собирать урожай. С `at_shop_radius = 4` в Фазе 1 «не на месте» будет
   срабатывать заметно чаще, чем после Фазы 2. Дефолт оставляю 4 по ТЗ, в Фазе 1 проверим на практике.

6. **Контент Фазы 2+ несовместим с ванильным клиентом.** Если на сервере зарегистрированы модовые блоки
   или предметы, Fabric registry sync отключает клиента без мода («This server requires … installed on
   your client!», строка в `RegistrySyncManager`). Значит, как только появятся Вывеска и Гроссбух,
   ядро перестанет быть «server-side совместимым» — на сервер просто не пустит.
   **Решение:** стартовый флаг конфига `register_content` (по умолчанию `true`). С `false` мод не регистрирует
   ни одного блока/предмета и остаётся чисто серверным (цены, сообщения, `/fairtrade inspect`).
   Флаг читается при запуске, смена — с перезапуском.

7. **Локализация у клиента без мода.** Ванильный клиент не знает наших ключей перевода и показал бы
   `fairtrade.state.away.2`. **Решение:** все серверные тексты — `Component.translatableWithFallback(key, fallback)`,
   где fallback сервер берёт из своего `ru_ru`/`en_us` по опции конфига `server_language` (по умолчанию `en_us`).
   Клиент с модом покажет свой язык, клиент без мода — язык сервера.

8. **`light` и `covered` меряем у места торговли, а не в блоке якоря.** Непрозрачный якорь (бочка у рыбака)
   имеет свет 0. Берём самую светлую из соседних с якорем клеток без полной коллизии (воздух, ковёр и т.п.). Для `light`
   по умолчанию считаем **блочный** свет (`LightLayer.BLOCK`) — иначе любая лавка под открытым небом днём
   получает очко «освещено». В JSON будет `"source": "block" | "any"`.

9. **Тег `#minecraft:enchantment_power_provider` в 26.3 = только `minecraft:bookshelf`.** Резные полки и
   новые `#minecraft:wooden_shelves` в него не входят — добавлю их отдельными очками библиотекарю.
   Остальные теги из примера (`#minecraft:candles`, `#minecraft:all_signs`) существуют.

10. **Блок самого якоря не засчитывается в `block_count`.** Иначе котёл кожевника или бочка рыбака
    давали бы очки «за склад/котёл» сами по себе.

11. **Форсирование генерации офферов (доска, Фаза 3) не ломает реролл библиотекаря.** Профессия
    сбрасывается (`ResetProfession`), только пока `xp == 0 && level <= 1`, а `setVillagerData` при смене
    профессии обнуляет офферы — ранняя генерация их не «замораживает».

12. **Странствующий торговец** не проходит через `updateSpecialPrices`. Для опции `affect_wandering_trader`
    нужен отдельный маленький mixin (§5, опционально); по умолчанию опция выключена.

13. **GameTest-сервер требует `eula = true` в `build.gradle`** (`fabricApi.configureTests { eula = true }`) —
    это принятие EULA Minecraft от твоего имени для автотестов. Без твоего явного «да» не включаю.
    Вместо серверного GameTest используются **клиентские** GameTest'ы Fabric (`runClientGameTest`): настоящий
    клиент со встроенным сервером, EULA там не нужна.

14. **Округление наценки.** `delta = sign(m−1) · round_half_up(|base · (m − 1)|)`. Следствие: для оффера за
    1 изумруд штраф ×1.25 даёт +0, ×1.5 даёт +1; скидка ×0.95 заметна только от базы 10+. Все формулы —
    в `PriceMath`, покрыты тестами, легко поменять.

15. ~~Git не установлен~~ — установлен после Фазы 1, коммиты идут по фазам.

16. **Изменение ТЗ 5.2 (решение после Фазы 1, вариант «А»).** Уровень лавки больше не только скидка:
    он ускоряет опыт жителя — ур. 2 ×1.25, ур. 3 ×1.5 (`experience` в конфиге), скидка остаётся маленькой
    (5/10%). Так красивая лавка быстрее растит мастера, но торговать всё равно надо. Бонус действует, только
    когда житель в состоянии `AT_SHOP`. Дробная часть опыта выпадает с соответствующей вероятностью
    (1 xp × 1.25 даёт 2 xp в четверти сделок), иначе на дешёвых сделках бонус округлялся бы в ноль.
    Точка вставки: единственный вызов `MerchantOffer#getXp()` в `Villager#rewardTradeXp` (проверено по байткоду).

17. **Доска объявлений видит только загруженных жителей.** Список собирается в момент ПКМ через
    `level.getEntitiesOfClass(Villager.class, ...)` в радиусе 96 — без фонового сканирования. Житель в
    незагруженном чанке в список не попадёт; при игроке у доски радиус 96 (6 чанков) почти всегда загружен.
    Подсветка — ванильный эффект «Свечение» на 15 с: видят все игроки, зато работает без клиентских mixin'ов
    и сквозь стены.

18. **Генерация офферов доской не ломает реролл.** Ваниль сама генерирует офферы при первом ПКМ по жителю
    (`mobInteract` → `getOffers()`), доска делает то же самое. Реролл держится на `ResetProfession`
    (нет рабочего места + 0 опыта + уровень 1 → профессия NONE) и `Villager#setVillagerData`, который при смене
    профессии обнуляет офферы. Проверено тестом: новичок, чьи офферы создала доска, после замены кафедры
    теряет профессию и офферы, а потом снова становится библиотекарем с новыми.

19. **Трудовой договор — как устроен, чтобы не терять и не дублировать жителей.**
    - Договор хранится только на самом жителе (Fabric Data Attachment `fairtrade:employment`, сохраняется
      в NBT): наниматель и бывшее рабочее место. Предмет просто тратится при подписании — копировать нечего.
    - При найме житель отпускает рабочее место (`Villager#releasePoi`, как при смерти) — кафедра свободна для
      других. Новичок без опыта в ванили тут же забыл бы профессию (`ResetProfession`), поэтому для нанятых
      этот сброс отключён (mixin в лямбду `ResetProfession.lambda$create$2`, имя сверено по байткоду 26.3).
    - Следование — поведение в core-пакете Brain (работает в любой активности): дальше 4 блоков — идёт за
      нанимателем, дальше 12 — телепорт на 2–3 блока от него тем же поиском места, что у прирученного волка
      (`TamableAnimal#teleportToAroundBlockPos`: проходимая клетка, не листва, без коллизий). Только в одном
      измерении; если наниматель офлайн или в другом мире — житель ждёт на месте.
    - В лодку/вагонетку нанятый не садится (`Entity#canRide` → false; команды с `force` всё равно работают).
    - Новое место ищет ванильный поиск работы: `AcquirePoi` выбирает свободное место (приоритет 6),
      `AssignProfessionFromJobSite` его занимает (10) — **в одном тике**, если житель стоит рядом (первый прогон
      теста поймал именно это: житель тут же занял свою старую кафедру). Поэтому проверка договора стоит между
      ними, на приоритете 9: место засчитывается, только если оно в 8 блоках от нанимателя и это не бывшее
      рабочее место; иначе заявка возвращается до того, как её займут (как в `GoToPotentialJobSite#stop`).
      Так житель не устроится в чужой деревне по дороге и не вернётся к старой кафедре. Если место всё же
      занято в обход (другой путь), оно отпускается, а выданная по дороге профессия откатывается к той, что
      была при найме (безработный не станет «случайным фермером»).
    - Конец договора: житель занял новое рабочее место (наниматель получает сообщение) или наниматель ещё раз
      нажал по нему договором. Смерть жителя — договор исчезает вместе с ним.

---

## 4. Пакеты и классы

`[P1]` — Фаза 1, `[P2]`, `[P3]` — позже. Чистая логика (`core`) не импортирует ничего из `net.minecraft`.

```
src/main/java/com/vvvlg/fairtrade/
├── FairTrade.java                      [P0] entrypoint: конфиг, reload listener, команды, payload types
├── core/                               [P1] ЧИСТАЯ ЛОГИКА, JUnit
│   ├── TraderState.java                enum IN_VEHICLE, CONFINED, NO_SHOP, OFF_HOURS, AWAY, AT_SHOP (порядок = от худшего)
│   ├── TraderFacts.java                record: inVehicle, confined, hasShop, tier, workHours, atShop
│   ├── TraderAssessment.java           record: primary, active EnumSet, multiplier, refuse
│   ├── StateResolver.java              facts + settings → assessment (MAX / MULTIPLY с капом)
│   ├── PriceMath.java                  (baseCount, multiplier) → delta для specialPriceDiff
│   ├── PricingSettings.java            record: множители, режим, кап, поведение IN_VEHICLE
│   ├── ShopScoring.java                результаты условий + пороги → tier, очки, «чего не хватает»
│   ├── ExperienceMath.java             [P2] опыт сделки × множитель, дробная часть — с вероятностью
│   ├── Compass.java                    [P3] 8 направлений (север = −Z) для доски
│   └── SearchQuery.java                [P3] поиск доски: все слова запроса, без регистра, «ё» = «е»
├── config/
│   ├── FairTradeConfig.java            [P1] POJO с дефолтами (Gson), config/fairtrade.json
│   └── ConfigManager.java              [P1] загрузка/сохранение/валидация, /fairtrade reload
├── shop/
│   ├── rule/
│   │   ├── ShopRule.java               [P1] record: required, scored, tierThresholds (+ Codec)
│   │   ├── ShopCondition.java          [P1] интерфейс: evaluate(ShopContext) → ConditionResult
│   │   ├── ConditionTypes.java         [P1] реестр типов "type" → MapCodec (расширяемо)
│   │   ├── WorkstationCondition.java   [P1]
│   │   ├── PoiNearbyCondition.java     [P1] только PoiManager.findClosest
│   │   ├── BlockCountCondition.java    [P1] блок/тег/список, min, min_distinct, radius ≤ 6
│   │   ├── FluidNearbyCondition.java   [P1]
│   │   ├── CoveredCondition.java       [P1]
│   │   ├── LightCondition.java         [P1]
│   │   └── ShopRuleManager.java        [P1] SimpleReloadListener: data/<ns>/fairtrade/shop_rules/*.json
│   ├── ShopContext.java                [P1] ServerLevel + якорь + профессия; ленивый общий скан блоков
│   ├── ShopEvaluation.java             [P1] record: tier, points, результаты условий, время
│   ├── ShopEvaluator.java              [P1] правило × контекст → оценка
│   └── ShopRegistry.java               [P1] кэш GlobalPos → ShopEvaluation, TTL, проверка якоря при чтении
├── trader/
│   ├── TraderInspector.java            [P1] Villager → TraderFacts (+ якорь, оценка, расстояние, активность)
│   ├── ConfinementCheck.java           [P1] flood fill ≤ 64 узлов, ранний выход при min_free_area
│   ├── TradeController.java            [P1] точки входа из mixin'ов: начало, пересчёт цен, конец торговли
│   ├── TradeSession.java               [P1] то, что применено к текущей торговле (assessment)
│   ├── FairTradeMerchant.java          [P1] duck-интерфейс на AbstractVillager: get/set сессии
│   ├── PriceApplier.java               [P1] добавить дельты к офферам / обнулить
│   ├── TradeFeedback.java              [P1] actionbar со случайными вариантами, звук отказа
│   └── Workstations.java               [P1] профессия по типу POI, хозяин рабочего места
├── text/ServerText.java                [P1] translatableWithFallback + серверный fallback-язык
├── command/
│   ├── FairTradeCommand.java           [P1] /fairtrade inspect [цель], reload, demo, debug village [радиус]
│   ├── DemoBuilder.java                [P3+] /fairtrade demo: улица мастерских вокруг игрока (13 магазинов, площадь с доской, карцер, лодка)
│   ├── Workshops.java                  мастерские демо: по одной на профессию, со всеми станциями её работы
│   ├── DebugCommands.java              /fairtrade debug: пульт отладки (time, union, scene, order, run, panel)
│   ├── DebugScenes.java                сценарии пульта: тестовая деревня, клетка, лодка, удар, убийство, переработка, кровать
│   └── VillageSurvey.java              [P1] замер: колокол и уровни по всем рабочим местам вокруг
├── inspect/
│   ├── InspectService.java             [P2] осмотр жителя/рабочего места — общий для команды и Гроссбуха
│   └── InspectReport.java              [P1] строки отчёта
├── mixin/
│   ├── AbstractVillagerMixin.java      [P1] поле сессии + конец торговли, см. §5
│   ├── VillagerMixin.java              [P1] начало торговли и пересчёт цен, см. §5
│   ├── WanderingTraderMixin.java       [P1] только ради affect_wandering_trader
│   └── VillagerGoalPackagesMixin.java  [P2] добавить поведение в рабочий пакет
├── network/
│   ├── TraderStatusPayload.java        [P2] S2C: id контейнера, состояние, уровень, % цены, % опыта
│   ├── MarketBoardPayload.java         [P3] S2C: позиция доски, радиус, список MarketListing
│   └── LocateTraderPayload.java        [P3] C2S: «подсвети этого жителя» (доска + id сущности)
├── ai/StayAtShop.java                  [P2] «держаться лавки» в WORK, см. §5
├── market/                             [P3]
│   ├── MarketBoard.java                сбор жителей вокруг доски, офферы по базовой цене, подсветка, кулдауны
│   └── MarketListing.java              запись доски: профессия, имя, уровень, лавка, состояние, позиция, иконка, офферы
├── contract/                           [P3]
│   ├── Employment.java                 record: наниматель + бывшее рабочее место (Codec для attachment)
│   ├── Contracts.java                  attachment-тип, найм/расторжение/исполнение, оплата
│   ├── ContractActions.java            UseEntityCallback: договор по жителю
│   └── FollowEmployer.java             поведение core-пакета: идти за нанимателем, телепорт, выбор нового места
├── advancement/FairTradeAdvancements.java  [P3] выдача достижений из кода (критерий minecraft:impossible)
└── content/                            [P2/P3] только при register_content = true
    ├── FairTradeContent.java           [P2] регистрация блоков/предметов, креативные вкладки
    ├── ShopSignBlock.java              [P2] OPEN/CLOSED, редстоун, компаратор = уровень; свой отложенный тик раз в 1,5 с
    ├── ShopSigns.java                  [P2] привязка к ближайшему занятому рабочему месту (r 3) и расчёт состояния
    ├── LedgerActions.java              [P2] Гроссбух: UseEntityCallback / UseBlockCallback → отчёт + подсветка
    ├── ShopHighlights.java             [P2] частицы для одного игрока 5 с; тикает, только пока подсветка активна
    └── MarketBoardBlock.java           [P3] доска: без block entity и без тика, ПКМ → MarketBoard.open

src/client/java/com/vvvlg/fairtrade/client/
├── FairTradeClient.java                [P0]
├── TradeStatusBadge.java               [P2] приём пакета + ScreenEvents на MerchantScreen
├── mixin/AbstractContainerScreenAccessor.java  [P2] leftPos/topPos/imageWidth
└── market/MarketBoardScreen.java       [P3] экран доски: список, поиск, подсказки с ценой, клик → подсветка

src/main/resources/
├── fabric.mod.json, fairtrade.mixins.json
├── data/minecraft/fairtrade/shop_rules/<профессия>.json   [P1] дефолты ванильных профессий
├── data/fairtrade/fairtrade/shop_rules/_default.json      [P1]
├── data/fairtrade/{recipe,loot_table,tags/block}/...        [P2] с fabric:load_conditions (registry_contains)
└── assets/fairtrade/{lang,blockstates,models,items,textures}/...  [P1/P2]

tools/GenerateTextures.java             [P2] плейсхолдер-текстуры 16×16: java tools/GenerateTextures.java
tools/ConvertBlueprints.java            (0.4.0) папка .nbt из новой игры для старой: java tools/ConvertBlueprints.java
                                        <откуда> <куда> <26.3|26.2|1.21.1> [--markers minecraft:lime_concrete].
                                        26.2: DataVersion 4903 и Name/Properties; 1.21.1 (из 26.2): 3955 и замены
                                        (iron_chain→chain, *_shelf→lectern как подставка для карт, bush→short_grass),
                                        данные заменённого блока выкидываются. Метки на восьми углах коробки
                                        выкидываются (клетка пустая). Каждый блок, свойство и значение сверяется с
                                        отчётом самой игры (versions/<mc>/fabric/build/data-reports/out/reports/blocks.json,
                                        `:fabric-<mc>:dataReports`); чего нет, печатается «файл: что», выход 1.
                                        Пользуется Nbt.java, DowngradeBlueprint.Swap и CheckData.Json. Дома друга
                                        (5 биомов × 13 профессий × 2 уровня) переведены в папку «Дома друга»
                                        (не в git, до его разрешения); каждый файл прочитан BlueprintReader'ом
                                        26.3, 26.2 и 1.21.1 без неизвестных блоков, кроме fairtrade:shop_sign (в
                                        юнит-тесте блоков мода нет).

src/test/java/...                       [P1] JUnit: StateResolver, PriceMath, ShopScoring, переводы,
                                             разбор всех JSON-правил настоящим кодеком (Minecraft bootstrap)
src/gametest/java/...                   [P1] клиентские GameTest'ы (не входят в jar мода, `build` их не запускает):
    TradingScenariosTest                     реальная торговля: лавка ур. 1/3, не на месте, клетка 1×1,
                                             без колокола, ночь, лодка; сброс цен после закрытия; inspect
    ShopFeaturesTest                         [P2] Гроссбух (настоящий ПКМ), Вывеска + лампа + компаратор,
                                             «держаться лавки» с ИИ (с поведением и без)
    VillageSurveyTest                        замер колоколов и уровней на 25 сгенерированных деревнях
```

---

## 5. Mixin'ы

Цель — минимум mixin'ов, всё остальное через Fabric API.

### `VillagerMixin` → `net.minecraft.world.entity.npc.villager.Villager` (Фаза 1)

| # | Метод | Точка | Что делаем |
|---|---|---|---|
| 1 | `startTrading(Player)V` | `@Inject(at = @At("HEAD"), cancellable = true)` | Собираем факты, считаем `TraderAssessment`. Отказ → звук `VILLAGER_NO`, `setUnhappyCounter(40)`, actionbar, `ci.cancel()` (экран не откроется). Иначе кладём `TradeSession` в поле жителя и шлём actionbar (если не `AT_SHOP`). |
| 2 | `updateSpecialPrices(Player)V` | `@Inject(at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/npc/villager/Villager;getTradingPlayer()Lnet/minecraft/world/entity/player/Player;"))` | Если есть `TradeSession` — каждому офферу `addToSpecialPriceDiff(PriceMath.delta(baseCostA.count, multiplier))`. Срабатывает при открытии и при каждом ванильном пересчёте во время торговли, до отправки офферов клиенту. |
`startTrading` и `updateSpecialPrices` приватные — mixin внутри класса это позволяет, accessor не нужен.

### `AbstractVillagerMixin` → `net.minecraft.world.entity.npc.villager.AbstractVillager` (Фаза 1)

| Метод | Точка | Что делаем |
|---|---|---|
| `setTradingPlayer(Player)V` | `@Inject(at = @At("TAIL"))` | Если `player == null` и сессия была — обнуляем `specialPriceDiff` у офферов и убираем сессию. |

Плюс `@Unique` поле `TradeSession` и реализация duck-интерфейса `FairTradeMerchant`. Поле не сохраняется
в NBT — после перезагрузки мира торговли нет, сессии тоже. `Villager#setTradingPlayer` вызывает `super`
первым, поэтому одна инъекция покрывает и жителей, и странствующих торговцев.

Добавлено в Фазе 2:

| Метод | Точка | Что делаем |
|---|---|---|
| `startTrading(Player)V` | `@Inject(at = @At("TAIL"))` | Экран открыт → клиенту с модом уходит `TraderStatusPayload` с id контейнера (плашка). |
| `rewardTradeXp(MerchantOffer)V` | `@ModifyExpressionValue(at = @At(value = "INVOKE", target = "...MerchantOffer;getXp()I"))` | Опыт сделки × множитель уровня лавки из сессии (вариант «А»). |

### `VillagerGoalPackagesMixin` → `VillagerGoalPackages` (Фаза 2)

`getWorkPackage(Holder<VillagerProfession>, float)` на возврате (`@ModifyReturnValue`, MixinExtras) —
дописываем `Pair.of(2, StayAtShop.create(0.5F))` (тот же приоритет, что у ванильного «вернуться к рабочему
месту»). Ванильные `WorkAtPoi`/пополнение товаров не трогаем. Поведение:
- работает только в `WORK` и только когда у жителя **нет** цели ходьбы (`WALK_TARGET` absent) — значит, не
  перебивает ни работу у верстака, ни сбор урожая;
- раз в секунду на жителя (разнесено по id): дальше `at_shop_radius` от рабочего места → цель — рабочее место;
- лавка должна быть валидной (уровень ≥ 1, из кэша `ShopRegistry`);
- после неудачного пути 10 с не трогает жителя; **никогда не стирает `JOB_SITE`** — в отличие от ванильного
  `SetWalkTargetFromBlockMemory`, который при долгой недостижимости отпускает рабочее место;
- фермеры по умолчанию исключены (`stay_at_shop.ignored_professions`): их работа — поля, иначе сломались бы
  фермы на жителях.

### Фаза 3

| Mixin | Метод | Точка | Что делаем |
|---|---|---|---|
| `VillagerGoalPackagesMixin` | `getCorePackage(Holder, float)` | `@ModifyReturnValue` на `RETURN` | Дописываем `Pair.of(9, FollowEmployer.create(0.6F))`. Core-пакет работает в любой активности; приоритет 9 — между выбором рабочего места (6–8) и его занятием (10), см. §3.19. Для не нанятых жителей поведение сразу выходит (у них вообще нет attachment'ов — проверка на null); следование — раз в 5 тиков. |
| `ResetProfessionMixin` | `lambda$create$2(ServerLevel, Villager, long)Z` | `@Inject(HEAD, cancellable)` | Нанятый новичок без опыта не теряет профессию, пока идёт без рабочего места. Имя лямбды сверено `javap -p` по 26.3. |
| `EntityMixin` | `canRide(Entity)Z` | `@Inject(HEAD, cancellable)` | Нанятый житель не садится в лодки и вагонетки (они подбирают мобов через `startRiding` без `force`). Ни один подкласс `canRide` не переопределяет. |
| `AbstractVillagerMixin` | `notifyTrade(MerchantOffer)V` | `@Inject(TAIL)` | Завершённая сделка в лавке 3-го уровня (`AT_SHOP`) → достижение «Честный бизнес». Там же ваниль вызывает `CriteriaTriggers.TRADE`. |

«Эксплуататор» выдаётся из уже существующей точки (`startTrading` HEAD) при состоянии `IN_VEHICLE`;
достижения доски — из `MarketBoard`. Сами достижения — JSON с критерием `minecraft:impossible`
(корень вкладки открывается и ванильным `minecraft:villager_trade`).

### Клиент: `AbstractContainerScreenAccessor` (Фаза 2)

`@Accessor` для `leftPos`, `topPos`, `imageWidth` экрана — чтобы нарисовать плашку ровно над окном торговли.
Сама отрисовка — через `ScreenEvents.afterExtract`, без mixin'а в экран.

### `WanderingTraderMixin` (Фаза 1, опционально)

`mobInteract` перед `INVOKE WanderingTrader.setTradingPlayer(Player)` (cancellable) — оценка только
`IN_VEHICLE`/`CONFINED` и применение дельт; отказ → `SUCCESS_SERVER` без экрана. Сброс — общий, в
`AbstractVillagerMixin`. При выключенной опции сразу выходит. С Фазы 2 ещё одна вставка после
`INVOKE openTradingScreen` — отправка плашки.

### Что НЕ делаем mixin'ами

- удаление якоря: проверка существования POI при каждом чтении кэша (O(1), ловит взрывы, поршни, `/setblock`);
  при желании позже — `@Inject` в `ServerLevel#updatePOIOnBlockStateChange`;
- плашка в экране торговли: `ScreenEvents`;
- команды, reload, пакеты: Fabric API.

---

## 6. Поток данных

### 6.1 Открытие торговли

```
ПКМ по жителю
 └─ Villager.mobInteract (сервер) — ванильные проверки: жив, не торгует, не спит, не ребёнок, есть офферы
     └─ startTrading(player)
         ├─ [mixin HEAD] TraderInspector.collect(villager, player)
         │     1. inVehicle   = villager.isPassenger()
         │     2. confined    = ConfinementCheck.run(villager)           (пропускается, если в транспорте)
         │     3. anchor      = brain JOB_SITE → тот же мир → PoiManager.exists(pos, profession.heldJobSite())
         │        evaluation  = ShopRegistry.get(anchor)                  (кэш ~30 с, иначе ShopEvaluator)
         │     4. workHours   = environmentAttributes().getValue(VILLAGER_ACTIVITY, pos) == WORK
         │     5. atShop      = distance(villager, anchor) ≤ at_shop_radius
         │   StateResolver.resolve(facts, settings) → TraderAssessment
         │   ├─ refuse → звук «нет» + actionbar + ci.cancel()   ── конец
         │   └─ иначе  → villager.setFairTradeSession(assessment); actionbar (кроме AT_SHOP)
         ├─ updateSpecialPrices(player)
         │     ваниль: reset → репутация → Герой деревни
         │     [mixin INVOKE getTradingPlayer] + наша дельта от базовой цены
         ├─ setTradingPlayer(player)
         └─ openTradingScreen → ClientboundMerchantOffersPacket (цены уже с дельтой)
             └─ [P2] если ServerPlayNetworking.canSend → TraderStatusPayload
```

### 6.2 Во время торговли

Пополнение, повышение уровня, сплетни, событие репутации → ваниль вызывает `updateSpecialPrices` →
наш инжект снова добавляет **ту же** дельту из сессии. Состояние не переоценивается — ТЗ: «определяются
в момент начала торговли».

### 6.3 Закрытие

`MerchantMenu.removed` / `stopTrading` → `Villager.setTradingPlayer(null)` → `[mixin TAIL]` обнулить
`specialPriceDiff`, убрать сессию.

### 6.4 Состояния и множители

Факты собираются все сразу. Штрафные состояния (`IN_VEHICLE`, `CONFINED`, `NO_SHOP`, `OFF_HOURS`, `AWAY`)
могут выполняться одновременно; `AWAY` по определению только при валидной лавке в рабочее время.
`primary` — худшее из активных (для текста в actionbar). Множитель: `MAX` — самый большой из активных,
`MULTIPLY` — произведение, но не больше `multiply_cap`. Нет штрафов → `AT_SHOP` с бонусом уровня лавки.

### 6.5 Оценка лавки (`ShopEvaluator`)

- Правило выбирается по профессии: `data/<ns>/fairtrade/shop_rules/<path>.json` ↔ профессия `<ns>:<path>`;
  нет файла — `fairtrade:_default`.
- Оценка привязана к **якорю**, а не к жителю: профессию для голого блока (осмотр верстака без жителя)
  выводим из типа POI (`profession.heldJobSite()`). Поэтому кэш работает и для Гроссбуха, и для вывески, и для доски.
- Условие `workstation` в кэше = «POI существует и занят»; «занят именно этим жителем» проверяется
  в `TraderInspector` (JOB_SITE жителя == якорь) — дёшево и без кэша.
- `block_count`: один общий скан куба вокруг якоря радиусом = максимум из радиусов условий (≤ 6 по
  горизонтали, ≤ 3 по вертикали), результаты раздаются всем условиям. Блок якоря не считается.
- `poi_nearby`: только `PoiManager.findClosest(..., Occupancy.ANY)`.
- Ленивые триггеры: открытие торговли, `/fairtrade inspect`, [P2] Гроссбух, вывеска (раз в 1–2 с, только
  существующие), старт `StayAtShopBehavior`. Фоновых сканов нет.

### 6.6 `CONFINED`

BFS от клетки жителя по 4 горизонтальным соседям с шагом по высоте −1/0/+1. Клетка проходима, если
`WalkNodeEvaluator.getPathTypeStatic(villager, pos)` даёт тип с `villager.getPathfindingMalus(type) ≥ 0`
(ванильная классификация: дверь, забор, ковёр, лава и т.п. считаются так же, как их видит сам житель) и над
ней свободно для второй клетки роста. Лимит 64 узла; как только набрали `min_free_area` (6) — не заперт.

### 6.7 `/reload` и конфиг

- Правила профессий: `ShopRuleManager` (Fabric `SimpleReloadListener`) → на `apply` полностью очищается
  `ShopRegistry`. Блоки/теги храним как `TagKey<Block>`/`ResourceKey<Block>` и сопоставляем при оценке;
  неизвестные id — предупреждение в лог при загрузке.
- Конфиг: `/fairtrade reload` перечитывает `config/fairtrade.json` и очищает кэш.

---

## 7. Формат правил

```json
{
  "required": [
    { "type": "workstation" },
    { "type": "poi_nearby", "poi": "minecraft:meeting", "radius": 80 }
  ],
  "scored": [
    { "type": "block_count", "blocks": "#minecraft:enchantment_power_provider", "radius": 5, "min": 6, "points": 2 },
    { "type": "block_count", "blocks": ["minecraft:chiseled_bookshelf", "#minecraft:wooden_shelves"], "radius": 4, "min": 1, "points": 1 },
    { "type": "block_count", "blocks": ["#minecraft:candles", "#minecraft:lanterns"], "radius": 4, "min": 1, "points": 1 },
    { "type": "block_count", "blocks": ["#minecraft:all_signs", "#minecraft:banners"], "radius": 3, "min": 1, "points": 1 },
    { "type": "block_count", "blocks": ["#c:chests", "#c:barrels"], "radius": 4, "min": 1, "points": 1 },
    { "type": "covered", "points": 1 },
    { "type": "light", "min": 8, "source": "block", "points": 1 }
  ],
  "tier_thresholds": { "2": 4, "3": 6 }
}
```

Изменения относительно примера из ТЗ: `blocks` принимает строку или список (id и `#теги` вперемешку);
у `block_count` есть необязательные `min_distinct` (для каменщика — «разнообразный камень»), `height`
(вертикальный полуразмах, по умолчанию 3) и `label` (ключ перевода для inspect); у `light` — `source`;
у `fluid_nearby` — `"fluid": "#minecraft:water"`. Типы условий регистрируются в `ConditionTypes`,
новые добавляются одной строкой. Неизвестный `type` — ошибка загрузки файла с понятным текстом в логе.

**Пороги `{2: 4, 3: 6}` подобраны по замеру.** На 165 рабочих местах 25 сгенерированных деревень крыша и
блочный свет выполняются почти у всех домов (2 «бесплатных» очка). С порогом 3 уровень 2 получали 42%
деревенских лавок, с порогом 4 — 8% (13 из 165: библиотеки с полками, картографы со знамёнами, рыбаки у
воды). Итог: 0 = 0, 1 = 152, 2 = 13, 3 = 0 — «обычная деревня в основном уровень 1», как в ТЗ.
У `_default` (только общие 4 очка) — `{2: 3, 3: 4}`.

Дефолтные тематические очки (все id/теги проверены тестом `DefaultRulesTest` по реестру 26.3):

| Профессия | Очки |
|---|---|
| Библиотекарь | `#minecraft:enchantment_power_provider` (=книжные полки) ≥6; резные/деревянные полки; `#minecraft:candles` / `#minecraft:lanterns` |
| Бронник, Оружейник, Инструментальщик | `#minecraft:anvil`; `minecraft:furnace` / `minecraft:blast_furnace`; `minecraft:lava_cauldron`; `minecraft:grindstone` (якорь не в счёт) |
| Священник | `#minecraft:candles` ≥2; `minecraft:water_cauldron` |
| Фермер | `minecraft:hay_block` ≥2; `minecraft:farmland` ≥4 |
| Рыбак | `fluid_nearby` вода r4; `#c:barrels` (кроме якоря); `#minecraft:campfires` |
| Мясник | `#minecraft:campfires`; `#minecraft:chains` |
| Кожевник | `#minecraft:cauldrons` (кроме якоря); `#minecraft:wool_carpets` ≥2 |
| Каменщик | `min_distinct` ≥3 из `#minecraft:stone_bricks`, `#minecraft:walls`, полированных камней |
| Пастух | `#minecraft:wool` ≥4; `#minecraft:wool_carpets` ≥2 |
| Лучник | `minecraft:target` |
| Картограф | `#minecraft:banners` ≥2; кафедра или полки для карт (у картографа «вывеска» — только таблички, чтобы знамёна не шли в зачёт дважды) |

Общие очки для всех (крыша, блочный свет ≥ 8, вывеска/знамя, склад) — в каждом файле и в `_default.json`.

---

## 8. Конфиг `config/fairtrade.json`

Создаётся при первом запуске; недостающие поля дописываются, значения вне диапазона зажимаются;
битый файл не перезаписывается — остаются прежние настройки и ошибка в логе):

```json
{
  "config_version": 1,
  "enabled": true,
  "debug_logging": false,
  "server_language": "en_us",
  "register_content": true,
  "pricing": {
    "combine_mode": "MAX",
    "multiply_cap": 3.0,
    "in_vehicle_behavior": "REFUSE",
    "multipliers": { "in_vehicle": 3.0, "confined": 2.0, "no_shop": 1.5, "off_hours": 1.5, "away": 1.25 },
    "tier_bonus": { "tier1": 1.0, "tier2": 0.95, "tier3": 0.9 },
    "affect_wandering_trader": false
  },
  "experience": { "tier1": 1.0, "tier2": 1.25, "tier3": 1.5 },
  "detection": { "at_shop_radius": 4.0, "min_free_area": 6, "flood_fill_limit": 64, "cache_ttl_seconds": 30 },
  "commands": { "inspect_for_everyone": true },
  "features": { "status_badge": true, "shop_sign": true, "ledger": true, "stay_at_shop": true, "market_board": true, "contract": true },
  "stay_at_shop": { "ignored_professions": ["minecraft:farmer"] },
  "market_board": { "radius": 96, "require_bell": true, "bell_radius": 80, "glow_seconds": 15 },
  "contract": { "signing_bonus": [1, 2, 3, 4, 5], "teleport_distance": 12.0 },
  "laws": { "enabled": true, "work_rate": 2.0, "awake_rate": 1.0, "rest_rate": 2.0, "sleep_rate": 3.0,
            "tired_at": 40.0, "exhausted_at": 70.0, "recovered_at": 40.0, "tired_price": 1.2, "exhausted_price": 1.4,
            "confused_offer_chance": 0.35, "content_price": 0.95, "content_work_hours": 6, "lose_job_chance": 0.5,
            "sick_leave_hours": 24.0, "cleric_speedup": 2.0, "cleric_radius": 64,
            "death_enabled": false, "death_chance": 0.25, "protect_owned_bells": true,
            "explosion_proof_owned_bells": true, "schedule_without_owner": "FIRST_SETTER", "auto_release_days": 0 },
  "leisure": { "enabled": true, "bell_radius": 10, "bell_away_distance": 8, "outing_distance": 16, "gloomy_after_days": 3, "bored_price": 1.1,
               "gloomy_price": 1.25, "gloomy_restocks_per_day": 1, "gloomy_recovery": 0.5 },
  "market": { "enabled": true, "deficit_days": 1.0, "surplus_from_days": 3.0, "full_days": 5.0, "deficit_price": 0.8,
              "surplus_price": 2.0, "need_price": 0.9, "needs_per_day": 2, "villagers_per_trade": 3 },
  "effects": { "fatigue_sounds": true, "fatigue_particles": true, "boredom_particles": true, "sign_click": true }
}
```

- `market_board.radius` — кого показывает доска (по горизонтали), `require_bell` / `bell_radius` — доска работает
  только в деревне, `glow_seconds` — сколько светится выбранный житель.
- `contract.signing_bonus` — изумруды за подписание по уровню жителя (новичок … мастер), `teleport_distance` —
  с какого отрыва нанятый житель телепортируется к нанимателю.

- `register_content` читается только при запуске. `false` — ни одного блока/предмета, мод чисто серверный
  (цены, сообщения, `inspect`), на сервер пускает клиентов без мода. Рецепты и лут-таблица с
  `fabric:load_conditions` в этом случае просто не загружаются, правила лавок ссылаются на тег
  `#fairtrade:shop_signs` с необязательным элементом — ошибок нет.
- `features.*` — переключатели «на лету» (`/fairtrade reload`): выключенная вывеска показывает CLOSED/0,
  выключенный Гроссбух ничего не делает, без `status_badge` пакет не шлётся.
- Разделы Фазы 3 (`market_board`, `contract`, новые `features`) дописываются в старые файлы сами, с дефолтами.

Mod Menu / Cloth Config — пока не сделано, опционально (`modCompileOnly`-зависимость + entrypoint `modmenu`);
без них мод работает на одном JSON.

---

## 9. Тестирование

- **JUnit** (`./gradlew test`, входит в `build`; 45 тестов): выбор состояния и порядок «от худшего», `MAX` / `MULTIPLY` + кап,
  отказ vs. штраф для `IN_VEHICLE`, округление `PriceMath` (база=1, скидки, большие базы, погрешность float),
  `ShopScoring` (required → tier 0, пороги, «чего не хватает»); одинаковые ключи и аргументы в `en_us`/`ru_ru`,
  все варианты сообщений, нет символов вне BMP; все JSON-правила разбираются настоящим кодеком после bootstrap
  Minecraft, у каждой ванильной профессии есть правило, все id блоков существуют, уровень 3 достижим;
  `ExperienceMath` (дробная часть опыта, среднее = множителю); [P3] `Compass` (оси Minecraft, границы секторов),
  `SearchQuery` (все слова, регистр, кириллица, «ё»), у каждого достижения есть перевод и fallback = английский текст.
- **Клиентские GameTest'ы** (`./gradlew runClientGameTest`, ~4 мин, открывает окно игры): `TradingScenariosTest` —
  лавка ур. 1 (×1.0), не на месте (×1.25), клетка 1×1 (×2.0), колокол убран (×1.5), ночь (×1.5), лодка (отказ,
  экран не открылся), лавка ур. 3 (×0.9); в каждом — цены, которые получил клиент, плашка (состояние, % цены,
  % опыта), опыт за сделку (×1.5 только в лавке ур. 3), и `specialPriceDiff == 0` после закрытия;
  `/fairtrade inspect` от игрока по жителю и по кафедре. `ShopFeaturesTest` — Гроссбух настоящим ПКМ через клиент
  (по кафедре и по жителю: отчёт, подсветка, экран торговли не открылся); Вывеска: OPEN + лампа горит +
  компаратор = 3, житель ушёл → CLOSED + лампа погасла; «держаться лавки» на кузнеце с ИИ.
  [P3] В `TradingScenariosTest` ещё: корень вкладки после первой сделки, «Эксплуататор» за лодку, «Честный бизнес»
  только за сделку в лавке ур. 3. `MarketBoardTest` — 5 настоящих лавок ур. 3 разных профессий вокруг колокола:
  доска открывается настоящим ПКМ, в списке 6 торговцев, «Профсоюз одобряет»; поиск «mending» через ввод с
  клавиатуры, клик мышью по строке → экран закрылся, светится только выбранный, «Где мой библиотекарь?»; доска
  без колокола не открывается; новичок, чьи офферы создала доска, после замены кафедры теряет профессию и
  офферы и снова становится библиотекарем. `ContractTest` — житель с ИИ: без изумрудов не нанимается (договор
  не тратится); найм настоящим ПКМ, бонус списан, старая кафедра свободна; 15 с рядом со старой кафедрой —
  новичок без опыта не забыл профессию и не занял её снова; отрыв на 30 блоков → телепорт (10 тиков);
  в лодку не садится; идёт следом на 10 блоков (40 тиков); новая кафедра рядом → занял её (30 тиков), договор
  исполнен, офферы на месте; повторный ПКМ договором расторгает.
  `VillageSurveyTest` — замер из §3 и §7.
  Скриншоты: `versions/<версия>/fabric/build/run/clientGameTest/screenshots/`.
- **Ручной чеклист** после каждой фазы.

---

## 10. Состояние

### Фаза 0 — готово

Проект из официального шаблона fabric-example-mod (ветка `26.3`), исходники 26.3 декомпилированы, точки
перехвата сверены (§2).

### Фаза 1 — готово

- Правила через datapack + дефолты всех 13 ванильных профессий и `_default`; `ShopRegistry` с TTL-кэшем;
  состояния (включая лодку и клетку); цены через `updateSpecialPrices` со сбросом на закрытии; actionbar;
  `/fairtrade inspect`, `reload`, `debug village`; конфиг; `en_us` + `ru_ru`; странствующий торговец (опция).
- Коммит `Phase 0-1` (Git поставлен после фазы).

### Фаза 2 — готово

- Вариант «А» (§3.16): опыт жителя × уровень лавки, скидка осталась маленькой.
- Плашка статуса над окном торговли (`TraderStatusPayload`, только клиентам с модом).
- Гроссбух торговца (книга + изумруд): ПКМ по жителю или рабочему месту → отчёт как у `inspect` + подсветка
  зоны частицами на 5 с. Жителю вместо торговли показывает отчёт.
- Вывеска лавки (любая табличка + красный факел): ON/OFF, редстоун 15 при ON, компаратор = уровень,
  засчитывается как вывеска (тег `#fairtrade:shop_signs`), обновление своим отложенным тиком раз в 1,5 с.
- «Держаться лавки» в рабочем пакете Brain (§5).
- `register_content`: проверено отдельным прогоном — с `false` мод стартует без блоков/предметов, рецепты,
  лут и тег пропускаются без ошибок, все сценарии торговли проходят.
- `./gradlew build` — 35 JUnit-тестов; `./gradlew runClientGameTest` — все три клиентских теста прошли.

### Фаза 3 — готово

- Рыночная доска (бумага + изумруд + доски + палки): список всех торговцев в радиусе 96 — профессия, имя,
  уровень, лавка, ОТКРЫТО/ЗАКРЫТО с причиной, расстояние и направление, зачарованные книги отдельной строкой,
  офферы иконками с ценой в подсказке; поиск по предмету, чарам, профессии, имени; клик → свечение 15 с.
  Работает только с колоколом в 80 блоках (опция). Без block entity и без тика.
- Трудовой договор (бумага + чернильный мешок + перо) — §3.19.
- Достижения: своя вкладка «Честная торговля» + «Эксплуататор» (скрытое), «Честный бизнес», «Профсоюз
  одобряет» (5 профессий с лавками ур. 3 на одной доске), «Где мой библиотекарь?». Тексты с fallback — клиент без
  мода видит английский. Достижения доски загружаются, только когда доска зарегистрирована.
- `./gradlew build` — 45 JUnit-тестов; `./gradlew runClientGameTest` — все пять клиентских тестов прошли.

### После Фазы 3: демо

- `/fairtrade demo` (операторы) строит вокруг игрока улицу 81×27 (колокол в 3 блоках к северу от игрока, посреди
  улицы с запада на восток): 13 мастерских (`command/Workshops`), по одной на профессию, ряд из 7 на севере
  (повёрнуты на 180°) и из 6 на юге, в середине южного ряда площадь с доской, сундуком предметов мода, священником в
  карцере 1×1 и лучником в лодке. Стирает всё в прямоугольнике и на 11 блоков вверх: строить на ровном пустом месте.
- Мастерская: станок в прилавке из полублоков лицом на улицу, стены из своего материала с окнами и дверью, крыша
  с фонарём, пол, кровать, сундук, вывеска лавки под лампой в балке над прилавком, табличка на улице с кругом работы
  (`fairtrade.demo.round.<профессия>.1-3`). Станции вдоль западной и задней стены, житель работает между ними. Каждая
  проходит 3-й уровень по строгим правилам. Жители демо (тег `fairtrade_demo`) работают без конца:
  `Crafting.showOff` распродаёт первый товар и ставит его делать, когда делать нечего (без дневного лимита); жителю,
  которому выпали одни покупки, демо добавляет товар мастерской (`Workshop.goods`).
- `DemoTest`: все 13 мастерских 3-го уровня (при провале список невыполненных условий), каждый житель обходит все
  шаги своего круга (`AtWork.planned == steps`), коптильня мясника горит, пока он у неё, и игроку её не открыть,
  священник в карцере CONFINED, лучник в лодке IN_VEHICLE, доска видит 15 торговцев, вывеска библиотеки ON днём,
  ночью жители ложатся спать, повторная постройка не плодит жителей.

### Фаза 4 — законы деревни — готово

- **Расписание.** `WorkSchedule` — четыре часа по игровым часам (подъём, начало и конец работы, отбой); после
  работы до 2 ч сбор у колокола, потом досуг, от отбоя до подъёма сон. Ванильный день = 6/8/15/18. Подмена
  через `BrainMixin`: `Brain#updateActivityFromSchedule` читает активность из временной шкалы
  `EnvironmentAttributes.VILLAGER_ACTIVITY`, мы подменяем результат `getValue`, если у мозга есть поставщик
  (`ScheduleOverride`, ставится в `Villager#registerBrainGoals`, в т.ч. после `refreshBrain`). `null` =
  ваниль. `TraderInspector` берёт «рабочие часы» из законов — вывеска, доска и штраф «не в рабочее время»
  следуют закону.
- **Кто решает.** Личный график жителя (attachment `fairtrade:personal_schedule`) > законы колокола его деревни
  (`MEETING_POINT`, attachment `fairtrade:village_laws` на `BellBlockEntity`) > ваниль. Дети, безработные и
  нитвиты не затрагиваются.
- **Колокол.** Shift + ПКМ пустой рукой → экран законов (только клиентам с модом; иначе колокол просто звонит).
  Первый, кто сохранил законы, — владелец; менять может он и операторы. Чужой не может сломать колокол
  (`protect_owned_bells`).
- **Трудовой график** (2 бумаги + часы): ПКМ по жителю → тот же экран, личный график или «Законы деревни» (сброс).
- **Усталость** (`fairtrade:fatigue`, 0–100, раз в секунду): работа +2/ч, досуг +1/ч, отдых без кровати −2/ч,
  сон −3/ч — **по игровым часам и только под законом** (раунд 2: без закона только спадает; при стоящих
  часах не растёт; пропущенное время — сон игроков, `/time add` — засчитывается по расписанию, не больше суток;
  восстановление идёт и в реальном времени). 18 ч работы и 6 ч сна — +18/день (свалится за 6 дней). Экран
  показывает «усталость за день» для редактируемого графика. Перепутанные офферы сохраняются в жителе
  (`fairtrade:confused_offers`) и возвращаются даже после краша.
  - ≥40 «Устал»: цены ×1.2; ≥70 «Измотан»: цены ×1.4 и каждый оффер с шансом 35% «перепутан» (распродан
    на время этой сделки, потом возвращается); множитель законов умножается на множитель состояния.
  - 100 «Без сил»: отдыхает (REST) до 40, не торгует; с шансом 50% теряет рабочее место и не ищет новое, пока
    не отдохнёт (`NoJobWhileCollapsed`, приоритет 9 в core-пакете). Если `death_enabled` — с шансом 25% умирает.
    Об этом пишется в чат игрокам в 48 блоках и владельцу колокола.
  - Короткий день (≤6 ч работы по закону) и бодрый житель — скидка ×0.95.
  - Плашка торговли показывает усталость.
- `LawsTest`: без законов в 19:00 отдых; колокол настоящим Shift+ПКМ, сохранение → владелец; в 19:00 по закону
  работают; график ПКМ по кузнецу → личный, он отдыхает, библиотекарь работает; усталость 50 → ×1.2 и плашка;
  80 → все офферы перепутаны и потом возвращены; 100 → свалился, потерял кафедру и не занял её снова, не
  торгует, восстановился; со смертью — умер, сообщение в чате. JUnit: `WorkScheduleTest`, `FatigueMathTest`.

### Раунд 2, этап A — аудит

- Отчёт и все находки — `AUDIT.md`. Главное: усталость больше не копится без законов и считается по игровым
  часам (C1); перепутанные офферы и наценка странствующего торговца не залипают после краша (M1, M2);
  `/fairtrade laws release|clear <pos>` (M3); `/fairtrade demo` не сносит постройки без `force` (M4);
  версия формата в сохранённых данных; `/fairtrade debug perf [секунды]` — доля тика мода по частям.
- Новые GameTest'ы: `PersistenceTest` (перезаход), `DedicatedServerTest` (настоящий сервер + сеть),
  `StressTest` (200 жителей; `-Pfairtrade.soakTicks=12000` — ещё 10 минут для проверки лога). Все GameTest'ы идут
  с `-Dmixin.debug.verify=true`.
- Житель без мозга (0.6.0): первый расчёт расписания идёт внутри конструктора, мозга ещё нет. `Laws.override` смотрит в
  поле через `BrainAccessor`, а не зовёт `getBrain()`: чужие моды (Possession к Soulbound) падают на null в его ответе.
  В игровых тестах за этим следит `gametest/mixin/StrictBrainMixin`: любой ранний `getBrain()` роняет тест.

### Раунд 2, этап B — полировка и подготовка к релизу

- **Название для игроков — Bellringer** (с 0.4.1; в 0.2.0 – 0.4.0 Villager Union / «Профсоюз жителей», до 2026-10-04
  Village Guilds / «Гильдии деревни»; «Fair Trade» на Modrinth уже занят другим модом).
  Mod id, пространство имён, команды и данные остались `fairtrade`: миры не теряют данные. Jar — `bellringer-*.jar`,
  версия 0.2.0, иконка `assets/fairtrade/icon.png`.
- **Совет деревни** (`VillageLaws.council`, до 16 человек): владелец и совет меняют законы и графики; владелец (и
  операторы) добавляет/убирает членов, передаёт колокол (прежний владелец остаётся в совете), отказывается от него.
  Всё через `CouncilPayload`, сервер проверяет колокол, дистанцию и права; добавить можно только игрока в сети. В мире
  одного игрока (не LAN, не сервер) страницы совета нет и сообщения о владении не пишутся. `Ownership` — права,
  «последний раз в сети» (attachment `fairtrade:last_seen` на верхнем мире, обновляется при входе/выходе) и
  авто-освобождение (`laws.auto_release_days`, по умолчанию выкл.): колокол уходит члену совета, заходившему последним,
  иначе становится ничьим; проверяется лениво, когда игроки имеют дело с колоколом.
- **Личный график без владельца колокола** — `laws.schedule_without_owner`: ANYONE / FIRST_SETTER (по умолчанию) /
  OPERATORS. `PersonalSchedule` помнит, кто поставил (`set_by`, `set_by_name`), старые графики читаются.
- **Больничный вместо обморока**: при 100 усталости житель на `sick_leave_hours` (24 ч) в постели (REST, в том числе
  днём), не торгует и не ищет работу; время идёт реальное + пропущенное; священник с лавкой ур. 1+ в `cleric_radius`
  ускоряет в `cleric_speedup` раз (2). После — усталость не выше `recovered_at`. Смерть — только опция.
- **Защита колокола с владельцем**: `protect_owned_bells` (чужие не ломают колокол и блок, на котором он держится:
  `BellProtection.bellHeldBy` по `BellAttachType` и `FACING`, с 0.4.2 не все шесть соседей), `explosion_proof_owned_bells`
  (взрывы — `ServerExplosionMixin`, иссушитель — `WitherBossMixin` — щадят колокол и его опору). Пока у колокола идёт
  митинг, его и опору не ломают ни игроки (кроме операторов, `LawActions.canBreak`), ни взрывы, есть хозяин или нет.
  Захват ничьего колокола (`saveBell`) только при `mayInteract` игрока.
- **Колокол помнит деревню** (0.4.2, `laws/BellMemory`, `laws.bell_remembers_village`): `BlockDropsMixin` на
  `BlockBehaviour.getDrops` (все пути выпадения: игрок, взрыв) кладёт в предмет колокола `custom_data`
  `fairtrade_village` = `{format, laws}` (кодек `VillageLaws`) и строку описания; профсоюз не в предмете, он у жителей;
  `BlockItemMixin.placeBlock` возвращает их в новый колокол. Ванильный компонент, так что клиенты без мода видят
  обычный колокол. Метку получает любой колокол деревни: законы, запись профсоюза (`Union.keeps`), жители с этим
  `MEETING_POINT` рядом или уже треснутый. Такой предмет треснутый: модель `fairtrade:cracked_bell` (26.x
  `ITEM_MODEL` через `VersionBridge.bellModel`; 1.21.1 `custom_model_data` 73001 и свой
  `assets/minecraft/models/item/bell.json`), с обычными колоколами не стакается.
- **Треснутый колокол** (0.4.2, `laws/CrackedBell`, `mixin/BellCrackMixin`, своя копия для 1.21.1): флаг на
  `BellBlockEntity`, сохраняется (`fairtrade_cracked`) и уходит клиенту в `getUpdateTag`/`getUpdatePacket` (ванильный
  колокол клиенту ничего не шлёт). Сохранение и загрузка с 0.6.0 в `BlockEntityMixin` (инъекции в `BlockEntity`): из двух
  модов, добавляющих колоколу свои `loadAdditional`/`saveAdditional`, Mixin оставляет только первый (так делает
  Amendments). Ставится в `BellMemory.placed`. Клиент: `BellRendererMixin` рисует тело колокола
  второй раз текстурой трещин `textures/entity/bell_cracks.png` (той же развёртки 32×32, прозрачной кроме трещин) в
  `entityCutoutZOffset`; на 26.x через `BellRenderStateMixin` и `PoseBridge.submitModel`, на 1.21.1 прямо из
  `render`. Трещины нарисованы свои, текстур Mojang в моде нет.
- **Жители и колокол** (0.4.2, `laws/BellLink`, из `VillagerMixin.customServerAiStep` раз в 5 с с разносом по id):
  ваниль забывает `MEETING_POINT` только рядом с местом, где колокол стоял. Здесь пропавший колокол забывается сразу,
  а взрослый без колокола берёт ближайший `PoiTypes.MEETING` в `laws.bell_search_radius` (48). Стоящий колокол житель
  не меняет. Поршни колокол не двигают (block entity), огонь его не жжёт, `/fill` — операторы.
- **Экран настроек** (`client/config/ConfigScreen`) строится по полям `FairTradeConfig` рефлексией: переключатели,
  выборы, числа, списки через запятую; подписи и подсказки — `fairtrade.config.*` в lang (тест `ConfigLabelsTest`
  требует подпись у каждой настройки). Готово применяет как `/fairtrade reload`. Mod Menu — `compileOnly`,
  entrypoint `modmenu`.
- **Jade** (26.3.2, `compileOnly` + в рантайме тестов): сервер считает состояние, уровень, цену и усталость
  (`compat/JadeVillagerData`), клиент рисует строки (`client/compat/JadeVillagerTooltip`), entrypoint `jade`.
  WTHIT под 26.3 не вышел.
- **Звуки и частицы** (`effects.*`): усталый вздыхает, измотанный вздыхает и «потеет», на больничном храпит;
  вывеска щёлкает при OPEN/CLOSED.
- Найдено по ходу: поле `format` не записывалось (у optional-поля со значением по умолчанию Mojang-кодек его
  опускает) — теперь пишется всегда (`VillageLawsTest`).
- README.md, CHANGELOG.md, docs/modrinth.md (текст страницы и что заполнить при загрузке).
- Тесты: JUnit `VillageLawsTest`, `ConfigLabelsTest`; GameTest `ConfigScreenTest`; `LawsTest` — больничный в
  постели днём, священник ×2, возвращение, взрыв TNT рядом с колоколом с владельцем (цел он и пол под ним; с
  выключенной настройкой — разрушен), подсказка Jade; `PersistenceTest` — совет, `set_by`, больничный, авто-
  освобождение; `DedicatedServerTest` (теперь идёт: `-Pfairtrade.acceptEula`, согласие пользователя) — страница
  совета у владельца, чужой личный график не меняется подделанным пакетом.

### После раунда 2: пересмотр и выключатели

- Выключатели того, что может раздражать: `messages.trade_feedback` (строка над панелью при торговле; отказ
  объясняется всегда), `messages.tips` (подсказка о договоре), `messages.collapse_news` (новости о больничном),
  `laws.fatigue_enabled` (законы без усталости), `client.show_status_badge` (плашка — у каждого игрока на своём
  клиенте, действует и на чужом сервере).
- Итоговая цена от всех причин вместе в пределах `pricing.min_multiplier` / `max_multiplier` (×0.5–×4).
- Экран настроек: множители и шансы в процентах (`ConfigValues`, JUnit), пресеты «Мягко / Стандарт / Строго»
  (цены; с 0.3.0 ещё порог цены и строгость профсоюза: очки, порог митинга, прощение, откуп, бойкот, побег, голем;
  выключатели не трогают), «Сбросить всё» (второе нажатие), разделы в порядке важности. Ошибка: настройки применялись из потока рендера,
  пока серверный поток читал их и кэш лавок, — теперь через `IntegratedServer.execute`.
- `/fairtrade inspect` и Гроссбух показывают расписание и усталость; доска — «на больничном» вместо «нерабочее время».

### Несколько версий Minecraft (26.2 и 26.3)

- Один код, по Fabric-проекту на версию: `settings.gradle` заводит `:fabric-<версия>` из списка
  `minecraft_versions` (gradle.properties), папка проекта — `versions/<версия>/fabric`, вся настройка в
  `gradle/fabric.gradle`. Что собирается под версию (Minecraft, Fabric API, Mod Menu, Jade, диапазон версий
  игры для fabric.mod.json) — `versions/<версия>/version.properties`.
- Каждая версия компилирует общий `src/` и свои несколько классов из `versions/<версия>/src` — только то, что
  отличается. Без препроцессора (Stonecutter): отличий мало, и они лежат целыми классами.
  - `version/VersionBridge`: текст таблички (26.2 — массивы и `setText(.., boolean)`, 26.3 — списки и
    `SignTextSlot`); кодек блока (26.2 требует `codec()` у каждого блока, в 26.3 кодеков блоков нет — метод у
    наших блоков тогда ничего не переопределяет).
  - `mixin/VillagerPricesMixin`: наценка поверх особых цен. В 26.3 `updateSpecialPrices` сама начинает с
    настоящих цен и вызывается снова при пополнении и сплетнях — вставка перед `getTradingPlayer()`. В 26.2
    она вызывается только при начале торговли, прибавляет к уже сохранённым особым ценам и сбрасываются они лишь
    в `stopTrading`: после вылета посреди торговли наценка легла бы поверх старой. Поэтому в 26.2 — сброс в
    начале (`HEAD`, как в 26.3) и наценка в конце (`TAIL`). Проверяет `PersistenceTest.villagerLeftovers`.
- Миксины сверены с исходниками обеих версий (`genSources`): остальные цели не отличаются или отличаются вне
  мест вставки.
- Найдено при проверке 26.2 (есть и в 26.3): изнурённый житель у своего верстака пополнял запасы посреди сделки
  (`WorkAtPoi` → `shouldRestock`: распроданные «перепутанные» офферы как раз просят пополнения) и так отменял
  путаницу. Теперь `shouldRestock` отвечает «нет», пока идёт сделка с перепутанными офферами
  (`VillagerMixin`, `TradeController.hasMixedUpOffers`); пополнит после. Проверка — в `LawsTest.exhausted`.
- `./gradlew build` собирает и тестирует обе версии; jar'ы — в корневой `build/libs`
  (`bellringer-fabric-<мод>+<версия>.jar`). `./gradlew runClientGameTest` гоняет игровые тесты сначала
  на 26.2, потом на 26.3 (по окну за раз); одна версия — `./gradlew :fabric-26.3:runClientGameTest`.
- JUnit-тесты читают lang/data/исходники от корня проекта: путь передаётся свойством `fairtrade.projectDir`
  (`ProjectFiles`).
- IntelliJ покажет общую папку `src/` только у одного из проектов версий; Gradle собирает обе.

### 1.21.1: что отличается и что отключено

Порт на Minecraft 1.21.1 выпускается вместе с 26.x. Что в нём проверено, см. «Проверено в игре» и «Не проверено».

**Как собирается.** `version.properties` версии говорит `ported=true`: 1.21.1 обфусцирован (Loom с `officialMojangMappings()`,
плагин `net.fabricmc.fabric-loom-remap`), Java 21 (компилируется JDK 25 с `--release 21`), и общий код написан под 26.x.
Поэтому исходники и ресурсы сначала проходят «оверлей» (`gradle/port.gradle`, задачи `port<Набор>Sources`, результат в
`versions/1.21.1/<загрузчик>/build/port`), а уже его компилируют:
- общие папки `src/main`, `src/client`, `src/fabric`, `src/neoforge` копируются построчно с regex-заменами из
  `versions/1.21.1/port.java.replace` (правило может начинаться с `{glob}`, чтобы действовать на один файл) и
  `port.resources.replace`; `port.exclude` - файлы, которые эта версия не компилирует;
- поверх копируются файлы версии (`versions/1.21.1/src/<main|client|fabric|neoforge>/...`): файл с тем же путём
  заменяет общий. Папки `fabric` и `neoforge` внутри - только для своего загрузчика.
- Почему не Stonecutter: отличия - это около сотни построчных переименований (`Identifier` → `ResourceLocation`,
  `...Or` у NBT и т. п.) и десяток файлов целиком; для этого хватает ста строк Gradle, которые видно и которые не
  трогают сборки 26.x (они компилируются прямо из `src/`, как раньше). Документацию Stonecutter не читали
  (её сайт просит ИИ-сборщики не заходить), а чужой плагин без документации - риск на всю сборку.
- Хелперы версии, на которые ведут правила (`versions/1.21.1/src/main/java/.../version`): `VersionBridge` (как в 26.x),
  `Compat` (профессия как `Holder`, `withProfession`, строка над панелью, оператор, расписание, кодеки `Rotation` и
  `Vec3i`), `ProfessionKeys` (профессии как `ResourceKey`), `Colors` (шерсть, ковры, кровати, свечи, знамёна по цвету),
  `Nbt` (геттеры 26.x с `Optional` и `...Or`), `Composite` (`StreamCodec.composite` больше 6 полей).
- Сборочные отличия: `gradle/fabric.gradle` ставит плагин, зависимости (`mod*`) и релиз Java по `version.properties`;
  у `ported` нет `gametest` (Fabric API 0.116 не знает клиентских игровых тестов); Loom 1.18 не пишет refmap - миксины
  переписывает ремаппер при `remapJar`. Для NeoForge инструменты NeoForm и Java-тулчейн нацелены на единственный JDK
  (`toolsJavaExecutable`, `java.toolchain`). Отремапленные jar'ы Fabric кладутся в тот же `build/libs`; `*-dev.jar`
  в «Готовый мод» не попадает.

**Что отличается (каждое решено правилом, хелпером или файлом версии).**
- Имена: пакеты `npc.villager` → `npc`, `Identifier` → `ResourceLocation`, `EntityTypes` → `EntityType`,
  `EntitySpawnReason` → `MobSpawnType`, `GameRules` другой пакет и `RULE_MOBGRIEFING` через `getBoolean`, `Boat` (одна
  сущность лодки).
- Профессия жителя - сам объект `VillagerProfession`, а не `Holder`/`ResourceKey`: `VillagerData.getProfession()`,
  `setProfession`; ключи профессий - `ProfessionKeys`; `name()` - строка, текст берётся из `entity.minecraft.villager.*`.
- NBT: `getIntOr`, `getListOrEmpty`, `getCompoundOrEmpty`, `getString(..)` с `Optional` и т. д. - `Nbt`; `BlockState` по
  `NbtUtils.readBlockState(HolderGetter, ..)`.
- Игра: `getOverworldClockTime` → `getDayTime`, `snapTo` → `moveTo`, `hurtServer` → `hurt`, `entityTags` → `getTags`,
  `kill(level)` → `kill()`, `spawnAtLocation(level, ..)`, `sendParticles` без `alwaysShow`, `DustParticleOptions`
  с `Vector3f`, `ChunkPos(BlockPos)`, `PathType.DANGER_FIRE` вместо `FIRE_IN_NEIGHBOR`, `noCollission()`.
- Предметы и блоки без `setId` (идентификатор даёт регистрация); нет полок, цепей-блока `IRON_CHAIN`, смолы (заменены
  на книжную полку, цепь, кирпич), `DYED_BUNDLE` → `BUNDLE`, цветные семейства - по блоку на цвет. В станциях
  ремесла (`WorkSteps`) тег деревянных полок просто убран: замена на доски делала любой дощатый пол рабочим блоком, на
  который житель не встаёт (`WalkNodeEvaluatorMixin`), и жители не доходили до станков, залезали на прилавки, лавки
  не засчитывались.
- Расписание: у `Brain` активность по `Schedule.getActivityAt(время суток)` (в 26.x - из атрибутов среды):
  `BrainMixin` и `Laws.scheduledActivity` через `Compat.villagerActivity`.
- Миксины 1.21.1 (свои файлы): `ServerExplosionMixin` на `Explosion.explode`, `WitherBossMixin` (вызов на `Level`),
  `BrainMixin`, `ResetProfessionMixin` (по `getVillagerXp`, без имени лямбды), `AcquirePoiMixin` и метка поиска
  работы на предикате типа POI (`JobSiteSearch`, у `AcquirePoi` нет предиката допустимости), `LivingEntityAccessor`
  (`lastHurtByPlayer*`), `VillagerPricesMixin` (как в 26.2), `FurnaceAccessor` (`litTime`), `customServerAiStep()` без
  уровня (правило в `VillagerMixin`). Все цели сверены с исходниками 1.21.1; `MixinAuditTest` (только в 1.21.1)
  заставляет Mixin применить все миксины.
- Fabric API 0.116: `PayloadTypeRegistry.playS2C/playC2S`, `ItemGroupEvents`, `ResourceManagerHelper` (слушатель
  с идентификатором), `UseItemCallback` отвечает `InteractionResultHolder`, у `MOB_CONVERSION` третий аргумент
  `keepEquipment`. NeoForge 21.1: `AddReloadListenerEvent`, `BlockEvent.BreakEvent`,
  обработчик клиентской нагрузки задаётся при регистрации (`ClientBridge`), `PacketDistributor.sendToServer`.
- Список торговли профессии для Гроссбуха - из `VillagerTrades.TRADES` (в 1.21.1 нет наборов торговли в датапаках),
  по два предложения на уровень: `LedgerCatalog` в версии - свой файл.
- Без отличий в том, что использует мод: gossip (`getGossips().add`, `getReputation`, `GossipType.max`) и скидки за
  репутацию (`getPlayerReputation`); кодеки сохранений (DFU, `RecordCodecBuilder` до 16 полей, `StringRepresentable`):
  `UnionState` с журналом (`UnionJournal`) и историей сохраняется так же; игровые правила, кроме `mobGriefing` (выше).
- Журнал профсоюза и удар по жителю (0.3.0): пакеты журнала (`UnionJournalPayload` и его строка, 6 и 7 полей;
  `UnionTabletPayload` с колоколом, 8 полей) собираются через `Composite`; `ByteBufCodecs.VAR_LONG` и `BlockPos.STREAM_CODEC`
  есть и в 1.21.1. Удар читает `lastHurtByPlayer` через тот же `LivingEntityAccessor`, профессию для записи журнала
  даёт `Compat.profession(..).unwrapKey()`.

**Этап 2: что вернулось.**
- Экраны планшета профсоюза (с подробным режимом), петиции и бланка особого заказа: общий код экранов компилируется и
  для 1.21.1 через адаптер `client/version` (файлы версии): `Gfx` даёт вызовы рисования 26.x
  (`GuiGraphicsExtractor`: `fill`, `text`, `centeredText` без тени, `outline`, `pose()` с `pushMatrix/translate/
  rotate/scale`, подсказка) поверх `GuiGraphics` 1.21.1; `PortScreen` между `Screen` 1.21.1 и экранами 26.x:
  `render` рисует `extractBackground` и `extractRenderState`, мышь и клавиши 1.21.1 превращаются в записи
  `MouseButtonEvent` и `KeyEvent` (свои, в `client/version`) и обратно. Правила порта меняют импорт
  `GuiGraphicsExtractor` и событий на эти классы и `extends Screen` на `extends PortScreen`. Проверено компиляцией
  портированных экранов против заглушек с формой API 1.21.1 (в облаке нет исходников 1.21.1, см. docs/cloud-notes.md).
- Список с разной высотой строк (доска рынка): `client/version/PortList` - `ObjectSelectionList` 26.x на списке
  1.21.1. У списка 26.x каждая запись имеет свою высоту (`addEntry(entry, height)`) и рамку содержимого
  (`getContentX/Y/Right/Bottom/XMiddle/YMiddle`, `extractContent(Gfx, ...)`), поля по 2 пикселя у списка и у записи;
  в 1.21.1 высота строки одна на весь список. Поэтому `PortList` сам считает то, что от неё зависит: положение
  записей (сумма высот минус прокрутка), запись под мышью (`getEntryAtPosition` в 1.21.1 `final`, поэтому свой
  `entryAt`, а клик вне строк отдаётся родителю: его ответ там от высот не зависит), предел прокрутки
  (`getMaxPosition`), рисование (`renderListItems`, рамка выбора по высоте записи) и показ записи с клавиатуры
  (`ensureVisible`). Правила порта подставляют `PortList` вместо `ObjectSelectionList` (импорт и имя), а
  `EditBox.SEARCH_HINT_STYLE` (серый курсив подсказки поиска, в 1.21.1 нет константы) - стиль целиком. Записи рисуют
  через тот `Gfx`, которым рисует экран (`Gfx.of(graphics)`: `PortScreen` запоминает его на время `render`), чтобы
  отложенная подсказка предмета попала в общую очередь. В игре эту сборку проверяет владелец: проверок на 1.21.1 без
  игры нет.
- Кнопка «Особый заказ» в окне торговли: свой файл `SpecialOrderButton` для 1.21.1 без миксина: Fabric
  `ScreenEvents.AFTER_INIT` + `Screens.getButtons` и `beforeRender`, NeoForge `ScreenEvent.Init.Post#addListener` и
  `ScreenEvent.Render.Pre`; место кнопки по размеру окна торговли (276×166 по центру). Без неё клиент 1.21.1 с модом
  вообще не мог заказать (сервер не даёт ему заказ сделкой).
- Значок состояния сделки, остаток товара и подсказка цены в окне торговли (этап 3): общий код `TradeStatusBadge`,
  `TradeStock`, `PriceTooltip` собирается через `Gfx`. Рисует их файл версии `TradeOverlay` из событий загрузчика
  после отрисовки окна (Fabric `ScreenEvents.afterRender`, NeoForge `ScreenEvent.Render.Post`), а не `MerchantScreenMixin`
  (он выключен: в 1.21.1 нет `extractContents` и `extractButtonArrows`). Ряды предложений ставятся по размеру окна
  (276×166 по центру, первый ряд на 19 пикселей от верха, шаг 20) и прокрутке; прокрутку (`scrollOff`) и отступы
  окна отдают два акцессора `MerchantScreenAccessor` и `AbstractContainerScreenAccessor` - единственные миксины
  клиента 1.21.1 (`fairtrade.client.mixins.json` версии), `MixinAuditTest` их применяет. Подсказка цены откладывается
  в `Gfx` и рисуется в конце (`flushTooltip`). Приёмники `TraderStatusPayload` и `PriceBreakdownPayload` теперь
  сохраняют данные. В игре не проверено.
- Таблички в руках митингующих видны: картинка идёт номером `CustomModelData` (`Compat.placardModel`: 1 узники ...
  8 кулак), а `models/item/placard.json` версии выбирает по нему модель доски через `overrides`.
- Жители в руках и в позе (этап 4): в 1.21.1 нет render state, модель и слой получают самого жителя, поэтому
  `VillagerRendererMixin` и `VillagerRenderStateMixin` выключены, а `VillagerModelMixin` и `CrossedArmsItemLayerMixin` -
  свои файлы версии. `VillagerModelMixin` на `setupAnim(Entity, FFFFF)`: у модели нет поля рук, руки берутся
  `root.getChild("arms")` и каждый раз сначала `resetPose()` (одна модель рисует всех жителей, ваниль позу рук не
  задаёт); подъём от удара `WorkBlows.lift(villager, ageInTicks - tickCount)`. `CrossedArmsItemLayerMixin` на
  `render(..., LivingEntity, FFFFFF)` (с явным дескриптором: есть мост с `Entity`) заменяет весь метод для таблички:
  поднимает её над головой и рисует сам предмет. Ребёнок в 1.21.1 - взрослая модель в половину размера, поэтому место
  флажка своё (`FLAG_*`, на глаз, проверить в игре). Лицо виновника (`DataComponents.PROFILE`) тот же миксин рисует
  головой игрока (`SkullBlockRenderer.renderSkull`, `SkullModel` слоя `PLAYER_HEAD`): в пространстве модели предмета
  (её `ground`-преобразование, сдвиг на -0.5) с теми же числами, что у головы в составной модели 26.x. Знак «нет» поверх
  лица - элемент в `models/item/placard/culprit.json` версии (доска `base` плюс квадрат `no_sign`). `VillagerBlowMixin`
  общий, цель `Villager.handleEntityEvent` в 1.21.1 есть. Проверено в игре. Прочее, что житель держит (то, что куёт),
  ванильный слой 1.21.1 рисует в одной точке, и при ударе предмет висел на месте: тот же миксин рисует его от рук
  модели (`arms.translateAndRotate`, наклон рук в покое -0.75 снят, затем сдвиг до ванильной точки), как 26.x
  (`translateToArms`); в покое место прежнее.
- Разбор цены вынесен из `PriceTooltip` в `PriceLines`, чтобы бланк собирался без миксинов окна торговли.
- Разрушенный дом, речь жителей, достижения и меловые значки (0.3.0, задачи 5-7) пришли слиянием без новых правил:
  серверная часть общая; значки профессий и причин рисует тот же `ChalkSketch`, что и планшет.
- Пузыри речи над жителями (этап 4): свой файл `client/speech/SpeechBubbles` версии, тот же вид и та же настройка
  `client.speech`, что в 26.x, но рисует сразу в буферы уровня (`Font.drawInBatch`, плашка и хвостик в
  `RenderType.textBackground()`, поворот к камере `camera.rotation()`), без `SubmitNodeCollector`. Зовёт его
  `FairTradeClient.renderLevel` после сущностей: Fabric `WorldRenderEvents.AFTER_ENTITIES`, NeoForge
  `RenderLevelStageEvent` со стадией `AFTER_ENTITIES` (буферы `renderBuffers().bufferSource()`, игра закрывает их
  позже в кадре). Без миксинов. В игре не проверено.
  Достижение «Шедевр» в 1.21.1 своим файлом (`versions/1.21.1/src/main/resources/.../masterpiece.json`): иконка
  квитанции без компонента `item_model`, его в 1.21.1 нет.
- JUnit: чистые классы, прогнанные через правила порта, проходят те же тесты, что и в 26.x.

- Призрак чертежа (этап 4): логика, клавиши, общий показ (J, `ShareGhostScreen` через `PortScreen`) и панель материалов
  (через `Gfx`, у него теперь `guiWidth`) из общего кода; правила для `client/blueprint`: `gui.hud.setOverlayMessage` ->
  `gui.setOverlayMessage`, `gui.screen()` -> `screen`, `gui.setScreen` -> `setScreen`, `getProfile().id()/name()` ->
  `getId()/getName()`, `isSolidRender(level, pos)`, категория клавиш строкой. Категория - ключ перевода
  `key.category.fairtrade.blueprints` (`FairTradeClient.keyCategory`); клавиши регистрирует Fabric `KeyBindingHelper`,
  NeoForge `RegisterKeyMappingsEvent`; панель - Fabric `HudRenderCallback`, NeoForge `RegisterGuiLayersEvent`.
  Рисование - свой `GhostDrawing` версии из `FairTradeClient.renderLevel` после сущностей, как пузыри: рамки
  `LevelRenderer.renderLineBox` (одной толщины, в 26.x 2.5 и 3), блоки `BakedModel.getQuads` с постоянным зерном и
  `putBulkData` с альфой 0x90 и полным светом в `Sheets.translucentItemSheet()`; блоки без квадов (сундук) - формой в
  текстуре-частице. «Строго по чертежу» снова выдаётся (`GhostDonePayload`). Заглушка `BlueprintGhost` удалена. В игре
  не проверено.

**Что пока отключено и почему.**
- Настройки уже из общего кода (`/fairtrade config`, Mod Menu у Fabric, кнопка «Настроить» в списке модов NeoForge):
  список строк с кнопками идёт через `client/version/PortContainerList` (`ContainerObjectSelectionList` 26.x: рамка
  содержимого записи берётся из вызова `render` 1.21.1, высота строк у настроек одна). Правила только для
  `ConfigScreen`: `minecraft.gui.setScreen` -> `minecraft.setScreen`, виджет рисуется `render(graphics.graphics(), ...)`,
  `CycleButton.builder(f, value)` -> `builder(f).withInitialValue(value)`.
  Доска рынка уже из общего кода: список торговцев с разной высотой строк идёт через `client/version/PortList`
  (см. ниже, «Список с разной высотой строк»).
  Экран законов и совета уже из общего кода: ему хватило `text` без флага тени (в 26.x это текст с тенью).
  Гроссбух уже собирается из общего кода: `Gfx` умеет `blit` (правило убирает `RenderPipelines.GUI_TEXTURED`), `item`
  и `itemDecorations`; фото жителя через `renderEntityInInventoryFollowsMouse`.
- Праздничный колпак игрок надеть не может (нет компонента `equippable`), жители носят.
- Петиция и квитанции заказа и ремонта (0.7.0) это ванильная бумага, а `ITEM_MODEL` у 1.21.1 нет: `VersionBridge.itemModel`
  ставит им `custom_model_data` (`VersionBridge.PAPERS`, 73201-73203), и рисует их `ItemFrames` по тем же
  `items/*.json`. Модель самой бумаги не переопределяем, чтобы не спорить с пакетами ресурсов. Значки достижений берут
  те же числа правилами в `port.resources.replace`: меняешь число, меняй и там. Витрина выбирает модель ремесла так же
  (`select` по `block_state`). Проверка на глаз: снимок `smoke_item_looks` дымового теста NeoForge.
- Анимации в руке, живой планшет, модули на рамке, чертёж в Гроссбухе и подъём книги к глазам (0.6.0) из общего кода.
  Заменители 26.x в `client/version` версии: `Submits` вместо `SubmitNodeCollector` (рисует сразу в
  `MultiBufferSource` и сбрасывает буфер, чтобы слои шли по порядку), `MapRenderState`, `LightCoordsUtil`, `HandView`
  (поле зрения руки: 70, меньше в воде), `RangeSelectItemModelProperty`. Определения `items/ledger.json` и
  `items/union_tablet.json` 1.21.1 не читает: `ItemFrames` разбирает их сам (composite, select display_context,
  range_dispatch по custom_model_data или `fairtrade:hand_animation`, condition по флагам модулей, model, empty),
  загрузчики добавляют названные модели как дополнительные (Fabric `ModelLoadingPlugin`, NeoForge
  `ModelEvent.RegisterAdditional`), а `ItemRendererMixin` рисует выбранные вместо модели предмета. Не нашлась модель:
  рисуется обычная. Модели 26.x поворачивают элементы на любой угол и по трём осям сразу (`"rotation": {"x","y","z"}`):
  `BlockModelAngleMixin` разрешает любой угол, а тройной поворот превращает в матрицу (`ModelRotations`), которую
  `FaceBakeryMixin` применяет к углам элемента. Это действует на все модели, поэтому доска рынка, календари и гирлянда
  в руке берут общие модели 26.x с наклоном (своих плоских копий у 1.21.1 больше нет). Руку и предмет рисует `TabletInHandMixin` версии (вызов `renderItem`
  в `ItemInHandRenderer.renderArmWithItem`), интерфейс прячет `TabletHudMixin` версии (`Gui.render`).
- Игровые тесты (`src/gametest`) и дымовой тест NeoForge: у Fabric API 0.116 нет клиентских GameTest'ов (они с
  1.21.4), а серверные GameTest'ы требуют принять EULA за пользователя (см. §3.13) и переписать тесты под другой API.
  Без такого согласия не подключаем.

**Проверено в игре (NeoForge 1.21.1, 2026-10-21).** Планшет, график и журнал, петиция, митинг с плакатами, особый
заказ с квитанцией и готовой вещью, подарок деревни, достижения, реплики в чате, прилавок с мастерской.

**Проверено в игре (Fabric 1.21.1, 2026-12-20).** Вкладка мода и витрины (в руке и поставленная), особый заказ: кнопка,
бланк с подписью, квитанция, достижение; праздничный колпак на жителе. Дымовой тест NeoForge 1.21.1 снимает Гроссбух,
планшет, призрак чертежа и подсказку Jade.

**Не проверено руками.** Гроссбух и планшет на Fabric 1.21.1; позы жителей и лицо виновника в мире.

**Smoke-тест NeoForge и в 1.21.1 (0.4.0).** `src/neoforge/smoketest` для `ported` проходит те же правила порта
(`gradle/neoforge.gradle`, набор `smoketest`; свои правила `{**/SmokeTest*.java}` в конце `port.java.replace`:
`interactOn` без точки, `minecraft.screen`, `teleportTo` без набора, `getMainRenderTarget`). Значит, и для 1.21.1 есть
`runServer -Pfairtrade.smoke=setup|reload` и `runClient -Pfairtrade.smoke=client`, с аудитом миксинов NeoForge. Он
нашёл падение: в NeoForge 21.1 `connection.hasChannel` у фейкового игрока (`FakePlayer`, им ходят машины других
модов) бросает NPE, поэтому `canSend`/`send` обеих платформ фейковым игрокам ничего не шлют.
- Ловушка правил порта: `single.getTemplateLocation().getPath()` в 1.21.1 заменён на `single.toString()`
  («`Single[Left[ns:путь]]`»), поэтому имя шаблона ищется `find()`, а не целиком (`VillageHouseCondition.builtAs`,
  `VillageHouseConditionTest`): из-за `matches()` потолок домов богатых деревень в 1.21.1 не работал.
- Нашлось запуском сервера Fabric 1.21.1 (лог: «Parsing error loading custom advancement»): в 1.21.1 нет компонента
  `item_model`, иконка достижения с ним роняет достижение и всё под ним; правило в `port.resources.replace` убирает
  компонент (иконка - бумага). Лови такое в логах запуска: `Loaded N advancements` не должно быть меньше, чем у NeoForge.
- `tools/CheckData` проверяет и шаблоны построек (`data/*/structure/**.nbt`, дома богатых деревень) против блоков
  каждой версии, не только чертежи.

### Рабочие места: декор, отправка Гроссбухом, хозяева лавок

- Пакет `jobsite`. `JobSites` — список записей на каждом измерении (вложение уровня `fairtrade:job_sites`):
  позиция, блок, хозяин (кто поставил; `BlockItemMixin` на `BlockItem#placeBlock`), привязанный житель. Запись
  привязана к блоку: другой блок на том же месте делает её недействительной; ломание игроком — удаляет; смерть и
  превращение жителя снимают привязку (события Fabric).
- `DecorProtection.decorOf`: рабочий блок — декор, если рядом (8 блоков) есть занятое рабочее место, правило
  профессии которого засчитывает этот блок (`ShopCondition#counts`, у `block_count` — тот же радиус/высота и набор
  блоков). Считаются только занятые места: две соседние бочки не блокируют друг друга, первую берёт первый житель.
- Фильтр поиска работы: `VillagerGoalPackagesMixin` помечает `AcquirePoi` поиска рабочего места (`JobSites.Filter`),
  `AcquirePoiMixin` (`@WrapOperation` на `findAllClosestFirstWithType` в лямбде триггера, `method = "*"`)
  добавляет `JobSites.mayAcquire` в фильтр позиций — до того, как ваниль оставляет 5 ближайших, иначе житель в
  окружении декора не нашёл бы свободный блок дальше. Лямбда и `AcquirePoi` одинаковы в 26.2 и 26.3.
- `LedgerBinding`: Shift+ПКМ по блоку — выбор на минуту, Shift+ПКМ по жителю — отправка. Житель получает профессию и
  `JOB_SITE` сразу (без `POTENTIAL_JOB_SITE`: иначе ванильный `YieldJobSite` мог бы отдать место соседу, а
  `GoToPotentialJobSite` — бросить через 1200 тиков). Торговавший житель переходит только на блок своей профессии;
  не торговавший занявший место — уступает. Повтор для жителя, который уже здесь работает, — привязать/отвязать.
- `JobSiteRights.controls`: операторы и одиночная игра — всё; хозяин блока — свои; владелец колокола и совет
  (ближайший колокол в 80 блоках) — все лавки деревни, чужие — если `shops.village_owner_overrides_shops`; в
  деревне без владельца — ничьи блоки всем. Переводить жителя из лавки можно, только если управляешь и ею.
- Тесты: `JobSitesTest` (декор не берут, с выключенной защитой — берут; настоящий ввод Shift+ПКМ; поставленная
  кафедра — своя; переезд торговавшего библиотекаря с офферами; отказ на бочку; отвязка; смерть освобождает),
  `DedicatedServerTest.shopOwners` (чужая кафедра при выключенном перебивании — нельзя, своя — можно, по умолчанию
  владелец колокола может и чужую).

### Уровни: ларёк, лавка, магазин

- 0.4.1: обычный деревенский дом больше не выполняет `village_house`: условие требует шаблон с `_tier1` или
  `_tier2`, как у домов богатых деревень. Обычное рабочее место получает уровень только по очкам и обязательным
  условиям: простой дом считается ларьком, опыт ×1.0 вместо ×1.25. Дома богатых деревень сохраняют прежние
  `grants_tier` и потолок. Описания поведения обычных домов в 0.4.0 ниже оставлены как история.
  `TradingScenariosTest.villageHouse` проверяет обычный дом при обеих настройках скидки и богатые дома обоих уровней.

- Названия уровней (`fairtrade.tier.N`) везде вместо цифр: отчёт Гроссбуха, плашка торговли, Jade, доска, демо.
- `ShopRule.ScoredCondition`: `required_for` — условие обязательно для уровня (фирменные вещи магазина:
  12 полок, лёд, кузня с лавой и наковальней, поле, вода...); `from_tier: 3` — очки идут только в магазин
  (прилавок, пол, окна, дверь, стены, разнообразие). `ShopScoring` считает уровень 2 по очкам без постройки
  (`tier2Points`), уровень 3 — по всем; невыполненное обязательное условие «запирает» уровень (`lockedTier`).
- Новые условия: `floor` (доля не-природного пола под лавкой, ковёр сверху тоже пол; тег `fairtrade:natural_ground`),
  `variety` (разные виды блоков, без природы — тег `fairtrade:not_decoration`), `enclosure` (из 8 направлений на
  высоте головы над станком — сколько упираются во что-то твёрдое за `radius`; открытый фасад допустим).
- Соседние лавки: `ShopContext.ownsDecoration` — блок засчитывается лавке, если никакое другое занятое рабочее
  место не ближе к нему (при равенстве — обеим). Так считают `block_count` (кроме `"shared": true` — окна и дверь)
  и `variety`; пол общий; `enclosure` не считает стеной чужой рабочий блок (ряд кафедр — не комната).
  Проверка — `JobSitesTest.sharedDecoration`.
- Пороги: лавка 5 очков (3 у `_default`), магазин — всё, кроме 2–3 очков. Замер на 25 сгенерированных деревнях:
  163 из 165 рабочих мест — ларьки (с постройкой в очках лавки было бы ~97% лавок: дома деревни — постройки).
- Дома деревни сами по себе лавки (просьба игроков: «у них отдельные строения, а всё ларьки»). Условие
  `village_house` с `"points": 0, "grants_tier": 2` в каждом правиле: станок внутри куска деревни
  (`getStructureWithPieceAt(..., StructureTags.VILLAGE)`), этот кусок — `PoolElementStructurePiece` с шаблоном из
  `.../houses/...` (не улица), и над станком крыша, а у фермы (`farm` в пути шаблона) крыша не нужна. Выполнено:
  уровень не ниже `grants_tier` (`ShopScoring.score(..., grantedTier)`, после очков, до замка `required_for`), очки
  для магазина по-прежнему свои. Гроссбух показывает вместо очков название уровня, отчёт «(уже лавка)». Замер на тех
  же 25 деревнях (`VillageSurveyTest`): 162 из 165 мест — лавки, ларьками остались мясники и рыбак со станком под
  открытым небом.
- «Честный тир» (0.4.0): `ShopScoring.Score.earnedTier` — уровень по очкам и замкам без `grants_tier`
  (`grantedOnly()`, когда уровень выше заработанного). `TraderInspector` кладёт его в `TraderFacts.pricedTier`
  (при `pricing.village_house_discount` выкл., по умолчанию), `StateResolver` берёт скидку `tierBonus(pricedTier)`,
  а `shopTier` остаётся полным: от него опыт (`experience.forTier`), значок, заказы, достижения. Скидка по-прежнему
  проходит через нижнюю границу цены. `TraderAssessment.villageHousePrice()` → бит `TraderStatusPayload.VILLAGE_HOUSE`
  («Дом деревни: без скидки» на значке) и строка `fairtrade.inspect.village_house_price`. Данные в мире не менялись.
  Тесты: `ShopScoringTest.earnedTierLeavesTheVillageHouseOut`, `StateResolverTest.villageHouseShopGetsTheBuiltTiersDiscount`,
  `TradingScenariosTest.villageHouse` (маленький дом равнин через `/place template`, а кусок деревни записан в чанк
  вручную: `/place` его не записывает; `VersionBridge.templates` — менеджер шаблонов, в 26.2 и 26.3 он называется
  по-разному).
- Потолок дома богатой деревни (0.4.0): `VillageHouseCondition.ceiling` — уровень, которым построен дом деревни, по
  имени шаблона куска `.../houses/..._tier1|_tier2` (иначе 0; `builtAs` ищет в тексте, см. «1.21.1»). `ShopEvaluator` передаёт его в
  `ShopScoring.score(..., ceilingTier)` (при `shops.village_house_ceiling`, по умолчанию вкл.): уровень и
  `earnedTier` не выше потолка, применяется последним. `Score.atCeiling()` гасит «следующий уровень» (`nextTier` −1,
  нет очков до него), `/fairtrade inspect` пишет `fairtrade.inspect.house_ceiling`. Магазин (3) строит игрок сам.
  Тест: `ShopScoringTest.ceilingHoldsTheTierDown`.
- Богатые деревни (0.4.0), пять биомов (plains, desert, savanna, snowy, taiga), устроены одинаково; на примере равнин:
  структура `fairtrade:village_plains_rich` — копия ванильной `village_plains` со своим `start_pool` (`fairtrade:village/plains/town_centers`: ванильные центры без зомби) и `pool_aliases`
  (`minecraft:village/plains/houses` → `fairtrade:village/plains/houses`: все ванильные дома как есть плюс дома друга,
  `_tier2` вес 6, `_tier1` вес 4, без процессоров). Жители домов друга — `fairtrade:village/plains/villagers` (только
  безработные: профессию даёт станок). Набор `fairtrade:rich_villages`: random_spread 68/24, `exclusion_zone` 6 чанков
  от `minecraft:villages`, все пять структур в нём с весом 1 (как ванильные деревни: место выбирает подходящая по
  биому); структуры в теге `#minecraft:village` (так их видят `village_house`, потолок, карты).
  Шаблоны в общем `data/fairtrade/structure/village/<биом>/houses` в формате 26.2 (26.3 читает через датафиксер), для
  1.21.1 свои копии в `versions/1.21.1/src/main/resources`. Конвейер: стик-сохранения друга (26.3) →
  `tools/ConvertBlueprints` (метки углов) → `tools/AddVillageJigsaws` (срез пустых краёв: улица даёт дому только место
  внутри своего куска 16×16, без среза почти ни один дом не вставал; вход, житель, воздух у земли) →
  `ConvertBlueprints` в 26.2 и 1.21.1 → `tools/HouseLoot apply <папка>` по обеим папкам шаблонов (0.4.2). Тест: `RichVillageTest` (два сида, деревня каждого биома, дома друга есть, без блоков-соединителей,
  уровень не выше потолка, у сундуков и бочек есть таблица лута, печи не пустые, скриншот каждого биома).
- Лут домов (0.4.2): друг сохраняет дома с пустыми сундуками, а таблицу лута игра берёт только из NBT блок-сущности
  (`LootTable`, читает `RandomizableContainer`; процессоров у домов нет). `tools/HouseLoot` (`report` или `apply`,
  рядом с `Nbt.java`) дописывает её каждому пустому сундуку и бочке по имени файла `<биом>_<профессия>_tierN.nbt`:
  ванильные `minecraft:chests/village/village_<...>` по профессии (кожевник `tannery`, священник `temple`, рыбак
  `fisher`), фермеру и библиотекарю `village_<биом>_house`; все 16 таблиц есть в 1.21.1, 26.2 и 26.3. Печь, коптильня
  и плавильня таблицу не читают ни в одной версии (`AbstractFurnaceBlockEntity` не `RandomizableContainer`), поэтому
  им в `Items` кладётся топливо (1-4 угля, слот 1), коптильне и печи фермера ещё 1-3 готовой еды (слот 2); количество
  считается от имени файла, повторный запуск ничего не меняет. Контейнер с предметами или своей таблицей не
  трогается, остальное в файле тоже. После новой партии домов от друга инструмент надо запустить снова.
- Тесты: `Stores.room` — комната магазина для игровых тестов; лавка библиотекаря в `TradingScenariosTest` и пять
  лавок `MarketBoardTest` — магазины. JUnit: `ShopScoringTest` (замок, очки постройки), `DefaultRulesTest` (у каждой
  профессии есть фирменное и постройка, запас очков, лавка достижима без постройки).

### Досуг: скука без прогулок

- Против «кровать прямо в лавке, житель никуда не ходит». Работает с законами и без (`leisure.enabled`).
- `leisure/Leisure` раз в секунду (из `VillagerMixin#customServerAiStep`, рядом с усталостью): прогулка — это
  свободное время по расписанию (`IDLE` или `MEET`, законы учтены через `Laws.scheduledActivity`) и житель либо
  ближе `bell_radius` к колоколу своей деревни (`MEETING_POINT`) и при этом не ближе `bell_away_distance` (8) к своему
  станку и кровати (колокол в торговом зале — не прогулка), либо дальше `outing_distance` и от `JOB_SITE`, и
  от `HOME`. Без колокола — только второе; без станка и кровати — прогулкой не считается ничего.
- Состояние — вложение `fairtrade:leisure` (`LeisureState`: дней без прогулки, текущий игровой день, тики бодрствования
  в нём, гулял ли). День (`LeisureMath.day`, с рассвета) закрывается при смене дня: без прогулки и с ≥3 ч бодрствования
  в загруженном чанке — +1 день; прогулка сразу обнуляет. Выгруженные дни и дни, пропущенные `/time add`, не
  считаются (за любой разрыв закрывается только последний виденный день). Малыши, бездельники, безработные и нанятые
  не скучают, их состояние стирается.
- Настроение `LeisureMath.Mood`: 1–2 дня — `BORED` (`bored_price` ×1.1, нет скидки «короткого дня»), с
  `gloomy_after_days` (3) — `GLOOMY` (`gloomy_price` ×1.25, пополнение `gloomy_restocks_per_day` раз в день,
  по закону отдых и сон `gloomy_recovery` ×0.5 — `FatigueMath.withRecovery`).
- Цена: `TradeController.wellbeingMultiplier` = усталость (`fatigueMultiplier`, со скидкой довольного) × скука;
  `TradeSession.wellbeingMultiplier` и `mood`. Пополнение: `VillagerMixin` — `shouldRestock` учитывает
  `numberOfRestocksToday` (`@Shadow`), а `@WrapOperation` на `MerchantOffer#resetUses` в `catchUpDemand` не даёт
  тоскующему бесплатное пополнение в начале дня (ванилла доливает, если вчера было меньше двух).
- Видно: плашка торговли (` · Скучает`, пакет `TraderStatusPayload.mood`), строка над хотбаром, Гроссбух (дни,
  цена, подсказка куда идти), Jade, сердитые частицы у тоскующих (`effects.boredom_particles`).
- Тесты: `LeisureTest` (счёт дней и выгрузка, цена и отображение, пополнение через рефлексию на
  `numberOfRestocksToday`/`lastRestockGameTime`, прогулка только в свободное время, выключатель, малыш и нанятый).
  JUnit: `LeisureMathTest`, `FatigueMathTest.gloomyVillagersRecoverSlower`.

### За стойкой; двери и таблички

- `ai/Counter`: место за стойкой — соседняя со станком свободная клетка (на его уровне или на один ниже), за
  которой стена ближе 6 клеток; клетка, за которой пусто, — сторона покупателя, её не берём. Из нескольких —
  с ближайшей стеной, при равенстве — где перед станком больше места. Кэш на жителе (`fairtrade:counter_spot`, не
  сохраняется, 5 с). Пока место есть, `VillagerGoalPackagesMixin` глушит ванильные `StrollAroundPoi`/`StrollToPoi`
  рабочего пакета (обёртки `Counter.unlessBehind`), а `StayAtShop` ведёт жителя на место и держит его там. Не дошёл
  (`CANT_REACH_WALK_TARGET_SINCE`) — 10 с гуляет как в ванилле. Фермеры (`ignored_professions`) не участвуют.
  Переключатель `stay_at_shop.behind_counter`. Тест: `CounterTest`.
- Дверь магазина — `#minecraft:mob_interactable_doors` (деревянные и медные) и `#minecraft:fence_gates`; железные
  двери и люки не считаются. Табличка/знамя ищутся в радиусе 5 и по высоте ±4 (навесная над входом).
- Калитки (`ai/Gates`, `GatePolicy`, `shops.villagers_open_gates`: ALWAYS / OWN_SHOP / NEVER, `shops.gate_radius` 12).
  Поиск пути: `WalkNodeEvaluatorMixin` оборачивает первый `getPathType` в `getPathTypeWithinMobBB` — закрытая
  калитка (`FENCE`), которую этому жителю можно открыть, становится `DOOR_WOOD_CLOSED`, дальше ваниль делает из неё
  `WALKABLE_DOOR` (житель умеет открывать двери); моб берётся через `NodeEvaluatorAccessor`. Для всех остальных мобов
  калитка остаётся забором. Поведение `Gates.create()` в базовом пакете жителя (приоритет 0, рядом с ванильным
  `InteractWithDoor`) открывает калитку на соседних узлах пути и закрывает открытые им, когда он прошёл и в проёме
  никого нет (список во вложении `fairtrade:opened_gates`, не сохраняется). OWN_SHOP: калитка не дальше `gate_radius`
  от своего `JOB_SITE`, в любое время — и на работу, и с работы (иначе житель застрял бы за прилавком после смены).
  Тест: `CounterTest` (калитка в прилавке, «никогда», загон в 17 блоках: держит при OWN_SHOP, выпускает при ALWAYS).

### Рынок деревни: склад у колокола

- Только сделки, где житель **покупает**: игрок отдаёт предмет, получает изумруды (`Markets.isPurchase`: результат —
  изумруд, первая цена — не изумруд, второй цены нет). Товар — id предмета первой цены.
- Склад — вложение `fairtrade:village_market` на `BellBlockEntity` (`VillageMarket`: день, число жителей, товары
  `{stock, unit}`, нужды дня, `emeralds_paid` — задел под казну). Колокол жителя — его `MEETING_POINT`
  (`Laws.bellOf`); нет колокола — нет рынка.
- Ничего не тикает: `Markets.at` при первом обращении за игровой день (`LeisureMath.day`) пересчитывает склад
  (`newDay`): расход за прошедшие дни по вчерашнему числу жителей (перевод часов назад ничего не тратит), перепись —
  живые жители с этим колоколом в `MEETING_POINT` в 128 блоках (все, с детьми и нитвитами) и что покупают торговцы
  среди них (`unit` — самая дешёвая базовая цена), новые товары начинают с середины нормы (первые сделки — по
  ванильной цене), товар, который больше никто не покупает, исчезает, когда кончится; не больше 64 товаров.
- Расчёты — `core/MarketMath`: расход в день = `unit` × ⌈жители / `villagers_per_trade`⌉ (не меньше одной сделки);
  дни запаса → уровень DEFICIT (< `deficit_days`) / NORMAL / SURPLUS (≥ `surplus_from_days`, цена растёт линейно до
  `surplus_price`) / FULL (≥ `full_days`, не покупает). Нужды дня — до `needs_per_day` товаров не в избытке, что
  кончатся раньше; равные перемешаны зерном (колокол, день) — нужды меняются день ото дня и одинаковы весь день;
  сверху `need_price`.
- Торговля: `TradeController.wellbeingSession` зовёт `Markets.open` → `MarketTrade` (цена по индексу оффера +
  скрытые). Итог на оффер — `offerMultiplier` = множитель сессии × рыночный, в границах `min/max_multiplier`;
  `PriceApplier.apply` принимает множитель по индексу. Полный склад: оффер «распродан» на время сделки (как
  перепутанные — в `CONFUSED_OFFERS`, восстанавливаются при закрытии и после краха; пока они есть, житель не
  пополняет товар посреди сделки). Каждая продажа (`notifyTrade` → `Markets.sold`) кладёт оплаченное на склад и
  пересчитывает цену офферов того же товара прямо в сделке (разница дельт в `specialPriceDiff`); заполнился —
  оффер скрывается и приходит сообщение. Клиенту уходят новые офферы (`sendMerchantOffers`, как при повышении
  уровня).
- Доска: `MarketBoardPayload.market` — `MarketView` склада ближайшего колокола (в `market_board.bell_radius`):
  нужды, потом остальное по дням запаса; на экране полоска между поиском и списком, рамка по уровню, подсказка с
  днями и изменением цены.
- Тесты: `MarketMathTest`, `VillageMarketTest` (день, расход, нужды, сохранение), `MarketTest` (цены по запасу,
  полный склад, заполнение и рост цены посреди сделки с проверкой на клиенте, расход за ночь, нужды, доска, без
  колокола).

### Fabric и NeoForge: общий код и платформы

- Проекты: `:fabric-<mc>` (`gradle/fabric.gradle`, Loom) и `:neoforge-<mc>` (`gradle/neoforge.gradle`, ModDevGradle
  `moddev_version`), папки `versions/<mc>/{fabric,neoforge}`; версии NeoForge и Jade для него — в
  `versions/<mc>/version.properties`. Jar'ы: `build/libs/villager-union-{fabric,neoforge}-<мод>+<mc>.jar`.
- `src/main`, `src/client` — общий код без API загрузчика (проверка: `grep -r net.fabricmc src/main src/client`
  пусто). `src/fabric/{main,client}` — точки входа Fabric, `fabric.mod.json`, Mod Menu. `src/neoforge/main` —
  `@Mod`-классы, `neoforge.mods.toml`. У NeoForge нет отдельного клиентского набора: клиентский код в том же jar
  и грузится только на клиенте.
- `platform/Platform` (и `client/platform/ClientPlatform`) — то, что нужно от загрузчика: папка конфига, вложения
  данных, отправка пакетов. Реализации (`FabricPlatform`, `NeoForgePlatform`) находятся через `ServiceLoader`
  (`META-INF/services`). Вложения — `platform/Attachment` (`get/set/has/remove`, null = нет данных); на NeoForge
  это `AttachmentType` без значения по умолчанию, сохраняются как `{"value": ...}`, регистрируются в
  `DeferredRegister` — поэтому каждый класс с вложением грузится из `FairTrade.init()` (позже NeoForge не примет).
- События — `GameEvents` (клик по блоку/сущности, ломание, смерть/превращение, вход/выход игрока, тик, остановка
  сервера, команды): порядок обработчиков задан там, платформы только подключают свои события. Пакеты —
  `network/FairTradeNetwork` (сервер) и `client/FairTradeClient.HANDLERS` (клиент); на NeoForge они `optional()`.
  Блоки/предметы — `FairTradeContent.registerBlocks/registerItems/creativeTab`. Своя вкладка творческого режима
  (0.4.0) — `registerCreativeTab(builder, registry)`: строитель даёт загрузчик (Fabric 26.x
  `FabricCreativeModeTab.builder()`, Fabric 1.21.1 `FabricItemGroup.builder()`, NeoForge `CreativeModeTab.builder()
  .withTabsBefore(SPAWN_EGGS)`), в ней все вещи мода и витрина каждого ремесла (`showcase(trade)`: компонент
  `BLOCK_STATE` с `trade` и имя «Витрина: <профессия>»). Подсказка под именем каждой вещи — компонент `LORE` по
  умолчанию (`hint`, ключи `<item|block>.fairtrade.<id>.hint`). Плашка над торговлей рисуется
  миксином `MerchantScreenMixin`, а не событием экрана.
- NeoForge: ломание — `BreakBlockEvent` (решает сервер, клиенту возвращается блок), «после» — тот же event с
  `LOWEST` без отменённых; смерть — `LivingDeathEvent` `LOWEST`; превращение — `LivingConversionEvent.Post`.
  Инструменты NeoForm просят Java 21 — им отдаётся Java 25 (в скрипте), вторую JDK ставить не нужно.
- Проверка NeoForge: игровых тестов клиента, как у Fabric, там нет, поэтому есть dev-мод `fairtrade_smoketest`
  (`src/neoforge/smoketest`, в jar не попадает). `runServer -Pfairtrade.acceptEula -Pfairtrade.smoke=setup`:
  аудит всех миксинов, регистрация, команды, правила, житель у кафедры и колокол, торговля фейковым игроком с
  проверкой цены рынка, Гроссбух (событие сущности) не даёт открыть торговлю, по станку (событие блока),
  чужой колокол не ломается (событие ломания); `=reload`: после перезапуска на месте расписание жителя, законы и
  склад колокола, данные мира. `runClient -Pfairtrade.smoke=client` открывает копию того мира: аудит клиентских
  миксинов, плашка над торговлей, доска со складом, `/fairtrade config` — и скриншоты в
  `versions/<mc>/neoforge/run/client/screenshots`. Каждая фаза пишет «SMOKE PASSED/FAILED» и закрывает игру.
  `-Pfairtrade.neoforge=<версия>` собирает и запускает всё на другой сборке NeoForge: так проверена нижняя граница
  `neoforge_range` (26.2.0.57 — первая стабильная, 26.3.0.26-beta — была у игроков в лаунчере).

### Гроссбух-альбом

- ПКМ Гроссбухом в воздух (`GameEvents.useItem` → `LedgerActions.onUseItem`; Fabric `UseItemCallback`, NeoForge
  `RightClickItem`): сервер шлёт `LedgerBookPayload` (профессии, бонусы уровней лавки из конфига, страница для
  открытия), клиент открывает `client/ledger/LedgerBookScreen`. Без мода на клиенте: ничего.
- Данные профессий: `ledger/LedgerCatalog` на сервере: реестр профессий, по уровням `profession.getTrades(level)` →
  `TradeSet` → каждая `VillagerTrade.getOffer` с `LootContext`, как у ванили (образец-житель вне мира), плюс
  «сколько выбирает» (`calculateNumberOfTrades`); правило лавки (`required`, очки, `required_for`, `from_tier`,
  пороги). Кэш до перезагрузки датапаков (`ShopRuleManager.apply`) или остановки сервера. 26.2/26.3 различаются
  только `TradeSet.getTrades()`/`trades()` (`VersionBridge.trades`).
- Экран: разворот 396×200 из `textures/gui/ledger_book.png` (512×256), рисует `tools/LedgerBookTexture.java` в
  цветах предмета; числа раскладки: константы в `LedgerBookScreen` (трафарет для художника:
  `tools/LedgerBookTemplate.java` → `docs/art/ledger_book`). Вкладки: справка, профессии, деревня,
  чертежи (см. «Чертежи» ниже). Содержимое: `LedgerPages`: элементы (строка, заголовок, пункт списка с колонкой-префиксом,
  ссылка, фото-блок, ряд сделок, таблица уровней) раскладываются `Flow` по страницам по 157 пикселей; заголовок не
  остаётся в конце страницы без двух строк текста. Листание: стрелки, колесо, ←/→ и PgUp/PgDn. Книга помнит
  вкладку/страницу между открытиями. Если не влезает: рисуется уменьшенной (`pose().scale`); 3D-житель на фото
  (`InventoryScreen.extractEntityInInventoryFollowsMouse`) рисуется в экранных координатах, их пересчитываем
  сами; у жителя-образца отрицательный id (рендер его читает).
- Деревня (`ledger/VillageInfo`, собирается в `LedgerCatalog.village` при каждом открытии): ближайший колокол в
  `market_board.bell_radius`, его законы (владелец, совет, рабочий день), `Markets.view` и до 32 ближайших торговцев
  из `MarketBoard.survey` (вокруг игрока) с настроением, днями без прогулки и строками `/fairtrade inspect`. Страница
  жителя: фото (сам житель, если он есть на клиенте), состояние, отчёт (цвета чата переводятся в «чернила»
  `LedgerPages.ink`, строки «[+]/[-]» становятся пунктами), текущие офферы. ПКМ Гроссбухом по жителю открывает его
  страницу (`LedgerBookPayload.villagerPage`) и подсвечивает лавку; без мода на клиенте отчёт уходит в чат.
- Тест: `LedgerBookTest` (каталог, открытие по ПКМ, вкладки, листание, возврат на ту же страницу, деревня и
  страница жителя, ПКМ по жителю, скриншоты на
  английском и русском). Только его: `runClientGameTest -Pfairtrade.tests=LedgerBookTest` (фильтр точек входа
  тестового мода в `processGametestResources`). На NeoForge книгу открывает клиентская дымовая проверка.

### Чертежи

- Пакет `blueprint`. `BlueprintShape`: коробка клеток (x, потом z, потом y), каждая клетка = индекс в палитре или
  `VOID` («чертёж про эту клетку молчит»). Структуры 26.x не пишут воздух вовсе (`Level.findBlocksIn` отдаёт только
  блоки), так что у .nbt пустое = void; в .litematic воздух настоящий. Для плана разницы нет.
- `BlueprintReader`: .nbt (size, palette/palettes[0], blocks{pos,state}, старые версии через
  `DataFixTypes.STRUCTURE`) и .litematic (Regions: Position + Size, размер бывает отрицательным = регион выделяли в
  сторону меньших координат, тогда начало в `LitematicMath.min`; BlockStatePalette + BlockStates, плотная упаковка
  `LitematicMath.get`, число может переходить через границу long; старые версии через
  `References.BLOCK_STATE` поштучно). Блок в NBT 26.x пишется как `{id, properties}`, раньше `{Name, Properties}`;
  неизвестный блок читается как воздух, отличаем по имени и оставляем void (в лог предупреждение со счётом). Поэтому
  файл из 26.3 в 26.2 не читается (там ждут `Name`), а из 26.2 в 26.3 обновляется фиксером: чертежи мода сохраняем в
  26.2 (`demo_library.nbt` сохранён тестом на 26.2). Лимит `blueprints.max_size` (8–64, 48).
- 13 мастерских демо идут в моде чертежами `fairtrade:<профессия>_workshop` (11×6×9, без таблички с улицы).
  `WorkshopsTest` строит каждую по коду (`Workshops`) отдельно у колокола и проверяет: 3-й уровень (иначе список
  невыполненных условий), для каждого ванильного товара профессии `WorkRoutine.missing` пуст (все станции найдены и
  достижимы), каждый блок есть в списке материалов, у кузниц там два котла и вёдра лавы и воды. Затем сохраняет
  мастерскую чертежом и сравнивает с тем, что в моде: если код изменился, тест падает и оставляет новый чертёж в
  `config/fairtrade/blueprints` прогона 26.2, откуда его копируют в `data/fairtrade/fairtrade/blueprints`. Варианты
  построек игроков: цепи только под потолком, лава бассейном в полу, наковальня во дворе за 8 блоков; без наковальни
  отчёт называет её.
- Материалы: котёл с водой, лавой или снегом считается котлом и ведром (у таких блоков нет своего предмета, и они
  пропадали из списка), грядка и тропинка землёй.
- `BlueprintManager` (reload listener `fairtrade:blueprints`): мод и датапаки
  (`data/<ns>/fairtrade/blueprints/*.nbt|*.litematic` + `*.json` = `BlueprintMeta`), плюс своя папка сервера
  `config/fairtrade/blueprints` (id `fairtrade:own/<имя файла>`), её перечитывают `/fairtrade reload` и
  `/fairtrade blueprint save` (`StructureTemplate.fillFromWorld` + json с автором). Профессия: из json, иначе по
  рабочему месту в постройке (`PoiTypes.forState` + `heldJobSite`; если мест нескольких профессий, берём то, что
  стоит в одном экземпляре). `BlueprintMaterials`: предметы для блоков (двойная плита = 2, дверь один раз, горшок с
  папоротником = горшок + папоротник, вода = ведро; огонь и порталы ничего).
- Выделение палкой (0.4.0, `blueprint/BlueprintSelection`): первым в цепочке `GameEvents.useBlock`, на обеих
  сторонах. Только основная рука, обычная палка, не наблюдатель, `blueprints.stick_selection` и право
  `COMMANDS_GAMEMASTER` (как у `/fairtrade blueprint`); тогда SUCCESS, и блок (дверь, колокол) не срабатывает, у
  остальных PASS. Клик приходит обычным пакетом использования, его расстояние проверяет сам сервер. Углы по кругу:
  первый, второй, снова первый; повторный клик по последнему углу (зажатая кнопка) ничего не меняет. Углы в памяти
  сервера по UUID, в мир не пишутся, забываются при выходе. Клиенту `SelectionFramePayload` (измерение, углы, цвет
  ARGB: сервер сам решает, влезает ли область в `max_size`), `client/blueprint/SelectionFrame` хранит его,
  `GhostDrawing` (и файл 1.21.1) рисует рамку. `/fairtrade blueprint save <имя>` без координат берёт углы (то же
  измерение, оба угла загружены) и после удачного сохранения сбрасывает углы (иначе следующее сохранение под другим
  именем брало тот же дом: так у друга появлялись дубли), `/fairtrade blueprint clear` сбрасывает вручную.
  `BlueprintManager.save` выкидывает из NBT (`blocks`) блок-метку (`blueprints.marker_blocks`, по умолчанию лаймовый
  бетон) только на двух углах, по которым выбрана область: клетка становится пустой (structure void), а не воздухом,
  чтобы угол на уровне земли не вырезал ямку при генерации. Размер и лимит считают
  `BlueprintSelection.size/fits`, ими же пользуется `BlueprintManager.save`. Цвета `selection_color` и
  `selection_too_big_color` строками #RRGGBB. Тесты: `BlueprintSelectionTest`, `BlueprintsTest.stickSelection`.
- Сеть: список (`BlueprintSummary`: имя, автор, профессия, размер, материалы) едет в `LedgerBookPayload`; блоки
  отдельно по запросу при открытии чертежа (`BlueprintRequestPayload` → `BlueprintPlanPayload`, клетки сжаты
  повторами, не чаще раза в 5 тиков на игрока).
- Книга: вкладка «Чертежи» (список, страница: автор, профессия со ссылкой на её страницу, размер; справа
  `LedgerPages.PlanView`: слой сверху, север вверху; клетки от 10 пикселей рисуются предметами, мельче цветами карты;
  пустые клетки показывают слой ниже бледно; рабочее место в золотой рамке; стрелки, колесо над планом и ↑↓ меняют
  слой), потом материалы «с собой / нужно».
- Тест `BlueprintsTest`: сохраняет библиотеку демо командой и сверяет с миром; собирает .litematic из двух регионов
  (один с отрицательным размером, 3 бита на блок) и сверяет каждую клетку; каждый чертёж мода и сохранённый строит
  отдельно у колокола, с жителем на рабочем месте, и требует уровень из json; скриншоты книги. Юнит-тест
  `LitematicMathTest` упаковывает числа побитно и читает обратно. На NeoForge дымовая проверка: чертёж загружен, его
  блоки приходят в книгу.

### Ремесло: кончилось, житель делает ещё

- Пакет `crafting`. После сделки (`TradeController.onTradeCompleted`, до проверки сессии) `Crafting.onTrade`: если
  продаваемая сделка (не `Markets.isPurchase`) кончилась, у жителя есть лавка (уровень ≥ 1) и эту сделку сегодня
  делали меньше `crafting.times_per_day` раз, в очередь `CraftingState.Job` (индекс сделки, прогресс, длительность
  по уровню лавки: 3/4/5 мин). Игроку над хотбаром «кончилось, загляни через N мин, выкую ещё» с глаголом профессии
  (`fairtrade.crafting.verb.<профессия>`, иначе `default`). При открытии торговли, пока что-то делается, «ещё
  работаю».
- `CraftingState` на жителе (attachment `fairtrade:crafting`, сохраняется): очередь, день и счётчики «сделано
  сегодня» по индексам сделок. Тик раз в секунду из `VillagerMixin.customServerAiStep`, только у жителей с
  очередью: сделки, вернувшиеся сами (ванильное пополнение), выпадают; прогресс идёт только когда житель на месте в
  рабочие часы (`StateResolver ... atShop()`) и не торгует (открытая торговля показывает «перепутанные» и закрытые
  складом сделки распроданными и возвращает их в конце). Готово: `resetUses`, счётчик, частицы и звук профессии.
  Пока сделка в очереди (`Crafting.beingMade`), ванильное пополнение её не трогает: `VillagerMixin` оборачивает
  `resetUses` в `restock` и `catchUpDemand` и `needsRestock` в `needsToRestock` (иначе житель у станка пополнялся
  через полминуты после «загляни через 3 минуты», а пополнение ради одной такой сделки ещё и тратилось впустую).
  У жителя без ИИ (`setNoAi`) `customServerAiStep` не вызывается: он не работает, как и в ванили.
- «На работе» для ремесла (`Crafting.working`): рабочие часы, лавка есть, не в лодке и не заперт, не дальше 8
  блоков от станка (станции бывают дальше радиуса «у лавки», лава кузни например).
- Подготовка товара (0.4.0): без ремесла и заказа житель на работе при игроке рядом иногда идёт в «пустой» обход
  (`WorkRoutine.maybeIdle` из `checkExtraStartConditions`, раз в секунду шанс 1 из `crafting.idle_round_pause_seconds`,
  не раньше половины паузы после прошлого): `making()` отдаёт `Making` с ключом `IDLE_KEY` и предметом первого товара
  (`Showcases.goods`) на `crafting.idle_round_seconds`; в конце ничего не показывает (`done` пропускает `IDLE_KEY`),
  ничего не делается. Карты `IDLE`/`NEXT_IDLE` не сохраняются. `CraftingTest` выключает их на свои части и проверяет
  отдельно в конце. Холостой круг (0.4.2) не занимает станок (`AtWork.station`/`target` = null: игрок и другие
  жители им пользуются) и ничего не зажигает. Зажжённое для настоящей работы помнит attachment `fairtrade:work_lit`
  (сохраняется): если игра остановилась во время работы, `WorkRoutine.putOutLeftLit` (из `Crafting.tick`) гасит его.
- Анимации: `crafting/WorkRoutine` (Behavior в пакете WORK, приоритет 1, до StayAtShop): пока идёт ремесло, никто не
  торгует и рядом (48 блоков) есть игрок, житель обходит станции `WorkSteps` своей профессии. План при старте: для
  каждого шага ближайшая к станку подходящая станция (круг радиусом 10, ±3 по высоте, один обход объёма на все шаги,
  до 6 кандидатов, у которых вообще есть где встать: верхний ряд книжной стены не съедает попытки; блок ближе к
  занятому станку другой профессии, чем к своему, - чужая лавка, его не берут: флетчер не рубит палки из стен соседа;
  жители одной профессии делят станции, как два оружейника общую кузницу, `OrdersTest`) и место рядом с
  ней: свободно для ног (ковёр не мешает) и головы, не огонь, не посевы, без жидкости, пол не рабочий блок, не
  дальше `WORKPLACE` (12) от станка, и путь туда есть по навигации жителя (конец пути в этой клетке). Место у
  станка: за прилавком (`Counter.find`, ковёр на полу не мешает), иначе рядом. По высоте место от станции
  `Station.below` вниз (1: наковальня на прилавке; цепи 3: висят с потолка; свечи 2: на полке) и `above` вверх (1 у
  того, что бывает утоплено в пол: лава, вода, поле). Нет станции или пути: шаг пропущен; совсем ничего: повтор через
  10 с. Эффекты играют, если житель в 4.5 блоках от станции.
- Шаги (`WorkSteps`) идут как настоящая работа, доли примерно в процентах: оружейник лава 20, наковальня 22, лава 12,
  наковальня 20 (меч), вода 5, точило 21; бронник то же с закалкой в доменной печи; инструментальщик лава,
  наковальня, вода, точило, стол кузнеца; библиотекарь полка, кафедра, полка, кафедра; картограф бочка (бумага),
  полка или кафедра (атлас), стол; священник вода, стойка, свечи; рыбак вода (удочка), бочка (чистит), костёр или
  коптильня, бочка; мясник лёд, цепи, коптильня; фермер поле, сено, компостер, печь; лучник бревно, стол, мишень;
  кожевник сундук, котёл, ковёр; каменщик булыжник, камнерез; пастух шерсть, станок. Станции шагов те же блоки, что
  в правилах лавок, и для 3-го уровня они все обязательны.
- Круг зависит и от товара (`WorkSteps.of(профессия, предмет)`, по пути id предмета): алмазное (и незеритовое)
  гранится на точиле и садится на наковальне, без лавы и воды; золотое и колокол куются из золотого слитка без
  закалки; кольчуга из самородков; щит из досок и слитка; каменные инструменты из булыжника; мясник берёт ту же
  тушку (курицу для жареной курицы, кролика для рагу); фермер тыкву для пирога, а яблоко, золотую морковь и
  сверкающий арбуз не печёт; библиотекарь собирает фонарь, стекло, часы, компас и свечи из сундука; картограф
  рисует флаг на шерсти; священник без склянок для редстоуна, лазурита, светокамня и жемчуга; рыбак ловит треску
  прямо в ведро; лучник просеивает кремень из гравия; каменщик берёт глину для кирпича, андезит для полированного.
  План строится под товар первого задания и заново, если следующее задание требует другого круга.
- Житель в обходе (`WorkRoutine.atWork`) у лавки в пределах `Crafting.WORKPLACE`, а не только `atShopRadius`: иначе у
  дальних станций (книжная стена) вывеска закрывалась и цены менялись.
- Станции решают, что сделается (`crafting.stations_matter`): у шага `Step.need` NONE (для вида), QUALITY (без него
  хуже, у шага имя изъяна `flaw`) или KEY (без него не сделать). `Crafting.lacks` берёт `WorkRoutine.missingSteps`
  (план как у обхода: станция в досягаемости и путь до места) при сделке, распродавшей товар, и по окончании работы.
  Нет ключевого: работа не начинается («здесь не сделать: нет горна, до которого я дойду»), а если ключевое пропало
  за время работы, она кончается ничем; товар ждёт пополнения. Ключевые: лава и наковальня кузнецов для железа,
  золота, кольчуги и щита, наковальня для алмаза, вода для склянок священника, вода и костёр или коптильня для улова,
  вода для ведра рыбы, поле и печь фермера. Изъяны: не закалено (вода), не заточено (точило инструментальщика),
  грубая обработка (точило для алмаза и камня), сшито наспех (ковёр), не опробовано (мишень, вода для удочки), из
  плохого дерева (бревно), без холода и плохо разделано (лёд, цепи), не хватило камня, шерсти. Изъяны правят сам
  товар сделки (`MerchantOffer.getResult`): у вещей с прочностью +25% износа за каждый и красная строка описания, у
  стопок на треть меньше за каждый; прежние количество, износ и число строк описания в `CraftingState.Worn`. Хорошо
  сделанный товар или ванильное пополнение (`VillagerMixin` после `resetUses`) возвращает как было. Работа
  завершается, только когда житель стоит на земле: навигация строит путь лишь оттуда.
- Отчёт `/fairtrade inspect` и страница жителя в гроссбухе: что здесь не сделать и что выходит хуже, по каждому
  продаваемому товару, одинаковые круги считаются один раз.
- Один обход на всё время работы: шаг выбирается по прогрессу задания (`progress/duration`) и долям шагов
  (`Step.share`), так что слиток лежит в огне долго, а пришедший на середине игрок видит жителя у наковальни. Что в
  руке, вычисляется из шагов до текущего (в том числе пропущенных): «берёт» на месте (`holds`), «делает» в конце
  шага (`makesResult`); рука выставляется заново каждый тик, если не то. Предметы помечены `custom_data`
  `fairtrade_work`: `Crafting.tick` снимает только их и только когда обхода нет (после остановки сервера тоже), а
  ванильные предметы в руках (показ сделок) не трогает. Готово: житель 2 с держит сделанное, потом следующее задание
  или конец. Станцию сломали или место застроили: обход заканчивается и строится заново. Не дошёл за 10 с: работает
  оттуда, где стоит (эффекты только в 3 блоках от станции).
- Держит свою цель ходьбы всё время (на месте: свою же клетку, она «достигнута» сразу), поэтому прогулки и «за
  прилавок» не мешают. Пока идёт обход (attachment `fairtrade:at_work`, не сохраняется), `VillagerHandsMixin` не даёт
  начаться ванильным `ShowTradesToPlayer` (игрок рядом без товара в руке очищал руку жителя каждый тик, отсюда
  пропадавшие слитки), `UseBonemeal` и `HarvestFarmland`.
- `WalkNodeEvaluatorMixin`: для жителей клетка над рабочим блоком (`WorkSteps.workBlock`: станки-POI профессий,
  наковальни, котлы, сундуки и бочки, полки, печи и костры, варочные стойки, колокол) непроходима. В ванили путь
  идёт поверх точила или котла как поверх любого блока, и житель запрыгивал в котёл с лавой или водой. На время
  обхода штраф `FIRE_IN_NEIGHBOR` (клетка рядом с лавой или огнём, в ванили 8) у жителя 0: место у лавы кузни и есть
  рабочее, а со штрафом путь к нему шёл через колокол на стену загона и по её верху.
- Станция, у которой житель работает (`AtWork.station`, ставится по прибытии, снимается при уходе), занята
  (`crafting.lock_stations`): `GameEvents.useBlock` после законов и гроссбуха зовёт `WorkRoutine.onUseBlock`, тот на
  сервере ищет жителей в 12 блоках с этой станцией и отвечает FAIL с надписью «занято: здесь работает ...». Присесть
  с предметом в руке (поставить блок рядом) можно.
- Общие станции. В правилах магазина станции круга (лава, вода, наковальня, точило, лёд, цепи и прочие) в
  радиусе 8 и с `shared: true`: считаются всем лавкам вокруг, а не ближайшей, так что кузнецы рядом делят одну кузню;
  прочий декор (вывески, сундуки для хранения, прилавок) и библиотека из 12 полок по-прежнему у ближайшей: иначе
  библиотекари набивались бы вокруг одной стены полок. В плане у шага до `SPOTS` (3)
  станций одного вида (`Planned.spots`, ближайшие к станку, до которых есть путь). Перед шагом `freeSpot` берёт первую,
  которую не занял другой житель: ни `AtWork.target` (станция, к которой он идёт или у которой стоит), ни
  `AtWork.place` (клетка, где стоит). Все заняты: житель ждёт на месте, раз в секунду смотрит снова; шаг идёт по
  времени задания, так что долгое ожидание просто съедает шаг. `missingSteps` (для правил «станции решают») ищет
  одну станцию на шаг, как раньше.
- Печь, коптильня, доменная печь, костёр и свечи горят, пока житель у них работает: по прибытии LIT=true, если не
  горело (костёр и свечи через `canLight`: не залитые водой), по уходе гасятся, если печь не топится своим топливом
  (`FurnaceAccessor.litTimeRemaining`). Печь без топлива сама LIT не трогает (`AbstractFurnaceBlockEntity.serverTick`
  меняет его, только когда горение начинается или кончается).
- Эффект шага (`WorkSteps.Effect`): звук и частицы раз в N тиков (теперь 1-3 с, шаги длятся десятки секунд), звук
  по прибытии, удар руками; с `burst` серия из N действий и пауза на два (молот: четыре удара, передышка). Удар:
  событие сущности `WorkAnimation.BLOW` (101), клиент без мода его
  не знает; с модом `VillagerBlowMixin` запоминает время, `VillagerRendererMixin` кладёт подъём (синус за 8 тиков)
  в `VillagerRenderState` (`VillagerRenderStateMixin`, `BlowPose`), `VillagerModelMixin` поднимает руки и кивает
  головой. Выбран не ванильный взмах: его чтение разное в 26.2 (`getAttackAnim`) и 26.3 (`getSwingAnimation`).
- Тест `CraftingTest`: оружейник в загоне у точила и колокола, меч скупается дважды и оба раза делается заново (счётчик
  проверяет, что это ремесло, а не ванильное пополнение), третий раз в тот же день нет; покупаемое (уголь) не
  делается. Кузня: ряд станций поперёк загона (котлы с лавой и водой, наковальня, бочка) с проходом с одного края;
  путь жителя с одной стороны ряда на другую идёт в обход. Алмазный меч за 900 тиков при игроке с изумрудами в руке:
  каждый тик житель не на станции и не в лаве, слиток в руке без перерыва до меча, меч не раньше чем через 400 тиков
  после слитка, у лавы не меньше 150 тиков, в воде не больше 90, котёл с лавой, у которого он работает, игроку не использовать, а
  бочку можно, готовый меч житель показывает и убирает.

### Пополнения по расписанию

- Ваниль: пополнение у станка (`WorkAtPoi` → `shouldRestock` → `restock`) до 2 раз в день, второе через 2400 тиков, но
  «новым днём» считает и 12000 тиков с прошлого пополнения: счётчик обнуляется, а `catchUpDemand` ещё и бесплатно
  возвращает товар. Отсюда пополнения каждые 10 минут. На первом дне мира смену календарного дня ваниль не видит
  (`lastRestockCheckDay > 0`).
- `crafting/Restocks` (attachment `fairtrade:restocks`, сохраняется): календарный день, сколько пополнений в нём,
  время последнего, день и тик бесплатного возврата. При `crafting.restocks_on_schedule` ответ `shouldRestock`
  считается заново (`VillagerMixin`): есть что пополнять (без делаемого и заказа) и `Restocks.mayRestock`: меньше 2
  за день (хмурый по `leisure`: меньше 1), второе не раньше чем через 3500 тиков (полрабочего дня) после первого.
  `restock` на TAIL считает пополнение. Бесплатный возврат `catchUpDemand` проходит раз в календарный день (все
  сделки одного вызова, по тику). Ванильная бухгалтерия метода работает как была. Тест `RestocksTest`; раздел
  пополнений `LeisureTest` идёт на ванильном счёте (расписание выключено на время).

### Особые заказы

- Пакет `order`. Мастер (5-й уровень) профессии из `OrderGoods.PROFESSIONS` (оружейник, бронник, инструментальщик,
  библиотекарь, картограф, лучник, каменщик) без заказа на руках берёт заказы (`Orders.takesOrders`). Когда житель
  становится мастером, `Orders.tick` (раз в секунду) это видит по несохраняемому `fairtrade:seen_level`
  (`OrderMath.mastered`: был ниже 5, стал 5; при загрузке мира не объявляет): строка над хотбаром игрокам в 16
  блоках, искры и звук. В начале торговли (`TradeController`, после сессии) `Orders.quote` считает предложение для
  игрока (`fairtrade:order_quote`, не сохраняется, 5 минут): цена `OrderMath.quote` из `orders.price` с ванильными
  скидками, как у сделки мастера (репутация × 0.05, отдельно лечение, герой), наценкой сессии и порогом
  (`PriceFloor`), задаток половина, остаток остальное, не больше стака за раз; причина, почему нельзя: не магазин
  3-го уровня или нет ключевой станции всех кругов, какими может обернуться заказ (`Orders.lacks`). После открытия
  окна `Orders.sendQuote` шлёт `OrderQuotePayload` (контейнер, id жителя, можно ли, причина, задаток, остаток,
  дни, разбор цены, мастер (профессия и имя, если есть) и что он делает). Клиент: `MerchantScreenMixin` на `init`
  добавляет кнопку «Особый заказ» (`SpecialOrderButton`, через инвокер `ScreenAccessor.addRenderableWidget`) под
  списком сделок, видна только для своего контейнера; нельзя: серая с причиной в подсказке. Нажатие закрывает
  торговлю (`closeContainer`) и открывает бланк (`OrderFormScreen` с `OrderFormPayload.draft(quote)`, см. «Бланк
  заказа» ниже). Подписал: `OrderAnswerPayload` (id жителя и подпись) → `Orders.accept`: подпись настоящая
  (`Signature.valid`), то же предложение тому же игроку, не истекло, в 8 блоках, задаток есть (и в творческом режиме,
  как в любой сделке); берётся задаток, выдаётся квитанция с условиями и подписью, заказ начат. «Отказаться» ничего
  не шлёт. Игроку без мода на клиенте (`canSend` ложно) заказ, как раньше, последней сделкой
  (`MerchantOffer`, задаток из предложения, 1 раз); она живёт только эту торговлю: `Orders.tick` убирает её, когда
  торговли нет; ванильное пополнение её не трогает (`VillagerMixin`), цена сессии на неё не ложится (уже посчитана).
- Купили (`TradeController.onTradeCompleted` → `Orders.onTrade`, до ремесла и рынка): на жителя `OrderState`
  (attachment `fairtrade:order`, сохраняется): номер, заказчик, задаток (сколько заплатили), остаток, прогресс и
  длительность (`orders.work_days` × 7000 тиков, рабочий день ванильного жителя), конец перерыва. Пока заказ не
  готов, житель торгует только на перерыве (`OrderMath.onBreak`): `orders.break_minutes` после каждого круга работы
  (`OrderMath.breakAfter`, `OrderState.breakUntil`, сохраняется) и вне рабочих часов, пока не спит (слоты `IDLE` и
  `MEET` его расписания). На перерыве продаёт только сделки 1-го уровня (`OrderMath.offersOnBreak`: первые две,
  ваниль даёт по две на уровень), остальные на эту торговлю «распроданы» тем же механизмом, что путаница усталого
  (`TradeSession.confused`, `Laws.CONFUSED_OFFERS`), строка «на перерыве, только самое простое». Вне перерыва
  `Orders.busy` отказывает («занят заказом, приходи в перерыв»), а торговля, открытая на перерыве, закрывается, когда
  он кончается. На перерыве он не работает и не ходит по станциям (`Orders.working` в `WorkRoutine.making`). Прогресс идёт раз в секунду, только когда `Crafting.working` (рабочие часы, у лавки, не в лодке и не
  взаперти) и есть ключевые станции (проверка раз в минуту, `fairtrade:order_stations`, не сохраняется); заодно
  копится «напряжение»: 1 за секунду, когда житель устал или скучает, 2, когда измотан или хандрит.
- Готово (житель на земле, ключевые станции на месте): `Quality.roll`. Шедевр 10% × (1 − доля напряжения), отличный
  30% × (1 − доля/2), иначе хороший; каждый недостающий шаг качества (изъян) на ступень хуже. В состоянии остаются
  качество, изъяны, случайное зерно и день готовности; заказчик, если в сети, получает сообщение. Что именно выйдет,
  решается только при получении (`OrderGoods.make` из зерна), так что до тех пор это сюрприз.
- `OrderGoods.make`: кузнецы и лучник дают вещь (алмазную; у лучника лук или арбалет) с 3/4/5 чарами (без проклятий;
  сокровищные вроде починки только в шедевре; совместимые между собой), каждая не ниже середины уровней, в отличном
  одна на максимуме, в шедевре все; прочность ×1.5, у шедевра ×2 (`MAX_DAMAGE`). Библиотекарь: книга с 1/2/3 чарами на
  максимуме. Картограф: 1/2 карты (подводная крепость, испытательные камеры, храм в джунглях, хижина ведьмы), шедевр:
  лесной особняк и ещё две; цели по тегам структур мода `fairtrade:order_map/*` (в 26.3 ванильных тегов карт
  исследователя нет), поиск как у ванили (`findNearestMapStructure`, 100 чанков). Лучник ещё и 32/48/64
  стрелы с сильными зельями, каменщик 1/2/4 стопки красивого камня. В описании качество цветом, изъяны красным и кто
  сделал; шедевр с редкостью EPIC.
- Получение: ПКМ по мастеру с квитанцией в руке (`GameEvents.useEntity`, первым; торговля не открывается). Не тот
  житель, нет такого заказа, не готово, не хватает остатка: сообщение (`Orders.collectable`). Иначе клиенту с модом
  уходит бланк со строкой «Получил» (`OrderForm.Mode.SIGN_RECEIPT`); подписал: `OrderReceivePayload` (id жителя,
  номер заказа, подпись) → `Orders.receive` проверяет всё заново (подпись, 8 блоков, квитанция этого заказа в
  инвентаре, готово, остаток) и только тогда начинает сценку. Без подписи заказ не забрать. Клиент без мода
  расписаться не может: ему сценка начинается сразу, как раньше. Сценка (`fairtrade:order_ceremony`, не
  сохраняется, с подписью «Получил»): вещь делается сразу (`OrderGoods.make`), копия с меткой `fairtrade_order_shown` в руке у мастера
  (шанс выпадения 0), взмах, частицы и звук зачарования, строка над хотбаром «поднимает ..., чтобы все видели»,
  жители в 12 блоках смотрят на него (`LOOK_TARGET` на 3 с, обновляется). Через 2 с (раз в секунду из
  `Orders.tick`): игрок в 8 блоках, остаток есть, квитанция этого заказа в инвентаре: забирается остаток, квитанция
  остаётся у игрока со штампом «ВЫПОЛНЕНО» и обеими подписями (`Orders.stamp`), вещи в инвентарь (не влезло: под ноги), звук и частицы по качеству. Нет: мастер опускает вещь, заказ
  ждёт. До конца сценки ничего не заплачено и не выдано, так что остановка игры посреди неё ничего не теряет; копия
  в руке убирается. Картограф не нашёл ни одной структуры: задаток возвращается сразу.
  Готовый заказ не держит торговлю; не забран за `orders.keep_days` дней: пропадает вместе с задатком. Житель погиб
  или превратился (`GameEvents.gone`): задаток выпадает на месте.
- Пока заказ в работе, обход станций идёт и без распроданного товара: `WorkRoutine.making` даёт задание ремесла,
  а если его нет, заказ кругами по `Orders.roundTicks` (время ремесла в магазине 3-го уровня), у каждого круга свой
  ключ (-2 и ниже) и свой вид вещи из списка профессии по очереди, чтобы не выдать, что выйдет.
- `/fairtrade inspect` и страница жителя в гроссбухе: «выполняет особый заказ: осталось около ...», «стоит: нет
  наковальни...» или «готов и ждёт квитанцию».
- Тест `OrdersTest`: мастерская оружейника из демо; мастер 5-го уровня считает заказ при торговле (строки в списке
  сделок у клиента с модом нет), без задатка не берёт, с задатком даёт квитанцию и после этого не торгует, последние
  полминуты ходит по станциям; квитанция без остатка ничего не даёт, с остатком мастер сначала держит вещь в руке,
  через 2 с отдаёт алмазный меч или топор с 3+ чарами и прочностью ×1.5; второй оружейник у той же кузни: за 900 тиков оба работают, ни разу у
  одной станции, один ждёт другого; погибший с заказом роняет задаток. `QualityTest`: шансы и напряжение.
  `OrderMathTest`: цена с задатком и остатком, скидки и порог, стак за раз, дни, перерывы, сделки на перерыве,
  объявление мастера.

- Бланк заказа (0.3.0). Чистая логика: `OrderForm` (`order`, JUnit `OrderFormTest`): стадии `DRAFT` (оформление),
  `WAITING` (в работе), `READY` (готов), `DONE` (выполнен) и `GONE` (заказа больше нет), режимы `READ`, `SIGN_ORDER`,
  `SIGN_RECEIPT`; что можно подписать, когда строка «Получил» и штамп, дни (точные у мастера, иначе оценка по
  квитанции), номер (последние 4 цифры). Подпись: `network/Signature` (точки 140×34, не больше 800, `CODEC` со
  списком ограниченной длины, `valid` отсекает мусор; JUnit `SignatureTest`); подпись петиции пользуется тем же.
- Квитанция хранит в `custom_data` `fairtrade_order`: номер, житель, профессия, имя, задаток, остаток, дни, день
  заказа, мастерская, стадия (`waiting`/`ready`/`done`), подпись и подпись «Получил». Квитанция старого формата
  (только номер и житель) читается: остальное пустое, забрать по ней можно (подпись «Получил» берётся при получении).
  Стопка 1. С `register_content` модель `fairtrade:order_ticket`, выполненная `fairtrade:order_ticket_done`
  (`VersionBridge.itemModel`: в 26.x `ITEM_MODEL`, в 1.21.1 ничего), текстуры из `tools/GenerateTextures order_ticket`.
- ПКМ квитанцией в воздухе (`Orders.onUseItem`) открывает бланк только для чтения (`OrderFormPayload`, 7 полей:
  id жителя, номер, мастер, что делает, числа, подписи). Стадия и дни: если мастер где-то загружен
  (`getEntity(UUID)` по всем мирам), по его `OrderState`; иначе как квитанция слышала последний раз, дни
  `OrderForm.estimatedDaysLeft`. Когда заказ готов, квитанции заказчика в сети помечаются «готово» (`Orders.mark`).
  Без мода на клиенте бланк приходит текстом в чат.
- Клиент: общий лист и подпись вынесены в `client/paper` (`PaperSheet`: бумага, абзацы, линия подписи пером,
  штамп под углом; `SignaturePad`: подпись мышью, `InputConstants.MOUSE_BUTTON_LEFT`). `PetitionScreen` и
  `OrderFormScreen` рисуют через них. Бланк 320 пикселей: шапка, номер, мастер, что сделает, цена (сейчас и при
  получении; подсказка с разбором цены при оформлении), порог цены, срок, условия, состояние, внизу подписи заказчика и
  «Получил» рядом, кнопки под подписью. Скриншоты в `OrdersTest`: `fairtrade_order_form`, `fairtrade_order_ticket`,
  `fairtrade_order_receipt`.

### Карта рынка и сигналы для компаратора (0.4.0)

- `MarketMap.make`: ПКМ пустой картой по доске (`MarketBoardBlock.useWithoutItem` смотрит на обе руки, так обходится
  разница `useItemOn` 26.x/1.21.1) → `MapItem.create` с центром у ближайшего колокола (`market_board.map_scale`), на
  рабочий блок каждой лавки (торговцы доски, уровень ≥ 1) свой значок профессии `MapItemSavedData.addTargetDecoration`:
  14 типов `MapDecorationType` мода (`FairTradeContent.registerMapDecorations`, `fairtrade:shop_<профессия>`, чужая
  профессия — `other_trade`; `VersionBridge.mapDecoration`: в 26.3 у типа 3 поля, в 26.2 и 1.21.1 — 5), рисунки 8×8 в
  `textures/map/decorations` (атлас карт берёт их сам). Список лавок в `LORE`, имя `fairtrade.map.name`. Метки один раз.
- `BoardSignal`: доска считает открытые лавки (торговцы в `market_board.radius` с лавкой в свой рабочий день, не в
  клетке, не в выходной и не на больничном; стоять у станка не нужно, иначе сигнал мигает) по
  своему тику раз в `market_board.signal_seconds` (`onPlace` запускает, случайный тик подхватывает доску из генерации),
  счёт в кэше, `updateNeighbourForOutputSignal` при смене; `getAnalogOutputSignal` только читает кэш.
- `BellSignal` + `BellPhase` (`core`, JUnit `BellPhaseTest`): фаза дня колокола по `VillageLaws.schedule()` (без законов
  `WorkSchedule.VANILLA`) и `Laws.dayType`: 1 досуг, 2 работа, 3 сбор, 4 сон, 5 выходной (весь день), 6 рабочие часы
  рынка. Миксины `BellBlockMixin` (добавляет `hasAnalogOutputSignal`/`getAnalogOutputSignal` ванильному колоколу) и
  `BellBlockEntityMixin` (`serverTick`, раз в секунду: сменилась фаза — обновить соседей). В 1.21.1 сигнатура
  `getAnalogOutputSignal` без `Direction` — правило порта. Настройка `calendar.bell_signal`.
- Табличка лавки из генерации (`ShopSignBlock`) не получала `onPlace` и не запускала свой круг тиков: её запускает
  хозяин на работе (`StayAtShop`, раз в 20 с `ShopSigns.wake` вокруг рабочего блока) и случайный тик
  (`isRandomlyTicking`), если тик не запланирован; дальность связи с рабочим блоком `shops.sign_radius` (5: табличка над
  дверью). Тест `MarketExtrasTest` (со скриншотом карты), табличка — в `RichVillageTest`.

### Витрина (0.4.0)

- Блок `fairtrade:showcase` (`ShowcaseBlock`: `HorizontalDirectionalBlock` + `EntityBlock`, свойства `facing` и `trade`
  — `ShowcaseTrade`, 13 профессий и `none`) и первый в моде блок-сущность `ShowcaseBlockEntity`: три `ItemStack` на
  показ. Не контейнер, в мир не сохраняется (`saveAdditional` не пишет), приходит клиенту только в
  `getUpdateTag`/`getUpdatePacket`, поэтому товары нельзя взять, и при поломке они не выпадают.
- Сервер (`Showcases.tick`, тикер только на сервере, раз в `shops.showcase_update_seconds` со сдвигом по позиции,
  во время поручения раз в 10 тиков): простая витрина (`trade=none`) берёт вид ближайшего занятого рабочего блока
  (`PoiManager.findClosest`, `IS_OCCUPIED`, `shops.showcase_radius`) навсегда; витрина с видом служит только лавке своей
  профессии и сохраняет вид без неё (сломать и поставить — снова простая). Товары — первые `shops.showcase_items`
  сделок хозяина (`JOB_SITE`, `shops.showcase_keeper_radius`), где он продаёт (`Showcases.sells`: не распродано,
  результат не изумруд; новичок, который только покупает, — что он покупает), и только пока выложены (`open`).
- Выкладка: `working` = рабочие часы по расписанию (`Laws.scheduledActivity == WORK` или рынок), не выходной, не
  больничный. Расходится с `open` — поручение: хозяину `WALK_TARGET` на клетку перед витриной (`FACING`) и
  `LOOK_TARGET` на неё (не во время круга по станкам `WorkRoutine.atWork`; `Showcases.onErrand` держит `StayAtShop`,
  чтобы прилавок не перетягивал); дошёл (1.8 блока) — `open` меняется, звук рамки (если было что); не дошёл за `shops.showcase_errand_seconds`
  или хозяина нет — меняется сам. Только что поставленная/загруженная витрина (`settled`) берёт состояние сразу.
  Поля `open`, `settled`, `errandSince` не сохраняются.
- 0.4.1, чаевые (`tips/Tips`, `core/TipMath`): шифт + ПКМ изумрудом по взрослому жителю (`GameEvents.useEntity`, после
  контрактов). Что игрок дал жителю, лежит на жителе (вложение `tips`: игрок -> `TipMath.Tip` с `format`), по игроку и
  по жителю. Конфиг `tips.*`: `emeralds_per_day` (4), `emeralds_per_point` (2), `discount_chance` (0.35),
  `discount_percent` (4). Каждые `emeralds_per_point` изумрудов смягчают одно очко обиды деревни (`Union.soften`,
  `UnionMath.soften`, жилой колокол житель берёт из `MEETING_POINT`); первые чаевые дня с шансом дают скидку у этого
  жителя на следующий день: `Tips.priceMultiplier` входит множителем в `TradeController.wellbeingSession`, потолок цен
  и нижний предел цены действуют как всегда. Тесты: `TipMathTest`, `UnionMathTest`, игровой `TipsTest`.
- 0.4.1, клик по витрине (`Showcases.introduce`): хозяин лавки светится `market_board.glow_seconds`, над хотбаром имя,
  уровень, открыто или закрыто; витрина вдали от лавок говорит, что хозяина нет. Предмет витрины в творческой вкладке
  выбирает модель по `trade` в `items/showcase.json` (у 1.21.1 его читает `ItemFrames`).
- 0.4.1, вывески лавок рисуют значки вместо слов (`tools/DrawSignIcons.ps1` перерисовывает три текстуры).
- 0.4.1, спрос деревни (`core/DemandMath`, `market/Demand`): на колоколе вложение `village_demand` (предмет ->
  `Demand` с `format`: день, покупок за день, наценка в процентах). Покупка у жителя (`Demand.isSale`: изумруды за
  предмет) после `demand.free_per_day` за день прибавляет `demand.step_percent`, не больше `demand.max_percent`;
  наценка остывает на `max_percent / cool_days` в день. Цена идёт через `MarketTrade.price` (теперь `Markets.open`
  создаёт его и без склада, если спрос включён), открытая торговля дорожает сразу (`Demand.bought` из
  `TradeController.onTradeCompleted`). Нижний предел цены и `max_multiplier` действуют. Тесты: `DemandMathTest`,
  игровой `DemandTest`.
- 0.4.1, перерыв и обед: `WorkSchedule.isBreak(hour)` = досуг (IDLE, не сбор), у которого ближайший не-досуг и до,
  и после работа. Перерыв отдыхает: `Laws.condition` даёт RESTING вне работы при `Laws.onBreak`, `FatigueMath.skip` и
  `dailyChange` считают часы перерыва отдыхом без кровати. Обед (`leisure/Lunch`, раз в секунду из `Leisure.tick`,
  `laws.lunch`, `laws.lunch_radius`): житель под законами, не нанятый, не свалившийся, не на митинге и не в торговле
  идёт (`WALK_TARGET` раз в секунду) к ближайшему костру (#campfires) у рабочего места, иначе к колоколу, и ест хлеб:
  хлеб в руке с меткой в `CUSTOM_DATA` (`Lunch.isBread`), шанс выпадения 0, после перерыва и после загрузки убирается.
  Звук `FOX_EAT` (обычный `SoundEvent` во всех версиях), частицы `ItemParticleOption(ITEM, Items.BREAD)` (для 1.21.1
  правило порта со стеком). Тест: игровой `LunchTest`.
- 0.4.1, заготовки графика: `WorkSchedule.LUNCH`, `SPLIT`, `NIGHT` (не больше 8 ч работы, не меньше 8 ч сна) и
  ваниль; кнопка на экране законов перебирает их (у жителя ещё график деревни из `LawsScreenPayload.villageSchedule`),
  покраска рукой сбрасывает название. На сетке обведён текущий час, у клетки под мышкой подсказка (час, вид, перерыв).
  Отчёт жителя и Гроссбух пишут работу промежутками `WorkSchedule.workSpans()` («8-12, 13-17») и часами.
- 0.4.1, спрос на доске: `MarketView.demand` (`Hot`: предмет, процент, дней до обычной цены, не больше 16, дороже
  первыми) из `Demand.view`; доска рисует их красной рамкой после «Нужно сегодня», Гроссбух строками.
- 0.4.1, исправлено: мастер с заказом, над которым не может работать (`Orders.stalled`: `Crafting.working` ложь или нет
  ключевого станка), больше не отказывает всем в рабочие часы, а торгует как на перерыве.
- 0.4.1, третий проход: поиск по буквам `core/LetterSearch` (каждое слово запроса: первая буква в начале слова
  текста, остальные по порядку, регистр и «ё» не важны; `LetterSearchTest`). Экран настроек: поле поиска над списком,
  строки фильтруются по подписи и ключу, раздел целиком по заголовку (`ConfigScreen.filter`, список через
  `OptionList.show`, на 1.21.1 `replaceEntries` защищённый). `SearchQuery` (доска) находит и подстрокой, и по буквам.
  Экран законов: Ctrl+C / Ctrl+V копируют день (строкой `encode`, только в этой игре; модификаторы GLFW 0x2 и 0x8).
  Вывеска: `ShopSignDay.LUNCH` (хлеб) при `Laws.onBreak`, модель `shop_sign_lunch`, текстура из
  `tools/DrawSignIcons.ps1`. Достижения `generous` (чаевые), `lunch_break` (сохранён день с перерывом, у колокола или у
  жителя), `in_demand` (спрос на пределе). Главы Гроссбуха `schedule`, `tips`, `speech`. Jade: `fairtrade_on_break`.
- 0.4.1, режим речи `messages.speech_style` (`SpeechVoice`, по умолчанию IMMERSIVE): `Speech.say/sayTo` вместо слов
  дают звук (SAY: `VILLAGER_TRADE`, CHANT: три удара `NOTE_BLOCK_BASEDRUM` через `later`, CHEER: колокольчик) и,
  если игроку нужно знать, нейтральную строку `Speech.neutral`: ключ `fairtrade.neutral.<ключ реплики без
  "fairtrade." и номера>` с теми же аргументами, в рамке `fairtrade.speech.neutral_line` («Библиотекарь: ...»),
  с примечанием (цена). Нет нейтрального ключа: только звук (выкрики, болтовня). Пузырей в этом режиме нет. NORMAL:
  всё как раньше. `AdvancementsTest` снимает пузыри в NORMAL.
- 0.4.1, график по часам: `WorkSchedule(List<Slot> hours)`, 24 значения по часам с 0:00 (IDLE, WORK, MEET, REST),
  сохраняется строкой `hours` по букве на час (I, W, M, R); старая запись из четырёх часов (`wake_up`, `work_start`,
  `work_end`, `bedtime`) читается и переводится старым правилом (сбор 2 ч после работы). Конструктор из четырёх часов
  остался для кода и тестов; `wakeUp()` и остальные теперь выводятся из часов (первый час после сна и т.д.). Годен
  график с хотя бы одним рабочим часом. Пакеты шлют строку (`LawsScreenPayload.SCHEDULE_CODEC`), сервер проверяет
  `isValid`. Экран законов: две строки по 12 клеток с рассвета, клик меняет час по кругу (работа, досуг, сон, сбор),
  протяжка красит тем же, кисти внизу красят своим видом. Левая кнопка мыши в 26.x имеет номер 1
  (`InputConstants.MOUSE_BUTTON_LEFT`), не 0. Тесты: `WorkScheduleTest`, игровой `LawsTest.paintWithTheMouse`.
- Генерация: `tools/AddVillageJigsaws` ставит в дома `_tier2` витрину у входа (`showcaseSpot`: край рядом с
  соединителем, затем ряд-два внутрь под открытым небом; земля под ней, место над ней), `facing` наружу, `trade` из
  имени файла. В 60 из 65 домов есть место. `RichVillageTest` проверяет вид витрин и что у `_tier1` их нет.
- Клиент: `ShowcaseRenderer` (26.x — render state и `ItemStackRenderState`, `PoseBridge.rotate`; 1.21.1 — свой файл с
  `ItemRenderer.renderStatic`), товары лежат в ряд вдоль `facing` на высоте `ShowcaseTrade.surface()`, каждый чуть повёрнут.
  Регистрация: `BlockEntityRenderers.register` (Fabric), `EntityRenderersEvent.RegisterRenderers` (NeoForge); тип —
  `FairTradeContent.registerBlockEntities` (в 1.21.1 через `BlockEntityType.Builder`, правило порта).
- Модели: 14 моделей `models/block/showcase_<trade>.json` из ванильных текстур (стекло, лёд, бочка, сено, шерсть,
  железные прутья...; у шкафов библиотекаря и клерика стеклянный верх), блокстейт на 56 вариантов; в 1.21.1 `render_type: cutout` правилом ресурсов и
  `BlockRenderLayerMap` на Fabric. Тест `ShowcaseTest`: 13 лавок, вид и товары каждой, распроданное уходит, хозяин
  ушёл — пусто, без лавки — простой прилавок, три скриншота.

### Конкуренция лавок (0.4.0)

- `CompetitionMath.multiplier(rivals, perRival, max)` (`core`, JUnit `CompetitionMathTest`): `1 − min(rivals × perRival,
  max)`. `trader/Competition.rivals(villager, level, config)`: жители того же колокола (`Union.villagersOf`, по
  `Laws.bellOf`) той же профессии, не дети, не на больничном (`COLLAPSED`), у которых оценка (`TraderInspector.inspect`
  + `StateResolver`) — `atShop()` и уровень ≥ 1, то есть не в клетке, не в лодке, в рабочие часы (на рынке тоже), у
  лавки. Сам житель не считается. Набор UUID хранится на (колокол, профессия) `shops.rival_recount_seconds`
  (кэш `COUNTS`, чистится в `GameEvents.serverStopped`).
- Цена: `TradeController.competitionMultiplier` (1.0, если житель не у лавки) входит в часть сессии рядом с
  самочувствием и календарём (`wellbeingSession`), значит проходит через `min/max_multiplier` и порог цены; Jade
  считает так же. Значок: число конкурентов в битах `TraderStatusPayload.calendar` начиная с `RIVALS_SHIFT` (8), формат
  пакета прежний, старый клиент читает только младшие биты; `fairtrade.state.rivals`. Inspect: строка
  `fairtrade.inspect.rivals` (`InspectReport.rivals`).
- Настройки в `shops`: `competition`, `rival_discount` 0.03, `max_rival_discount` 0.1, `rival_recount_seconds` 5.
  Игровой тест `CompetitionTest`: три ларька библиотекарей у колокола (по 2 конкурента, −6%), один в стеклянной клетке
  (у остальных по 1, −3%), мясник не в счёт, настройка выкл. — 0.

### Порог цены

- `PriceFloor` (`core`, без Minecraft, JUnit `PriceFloorTest`). Все скидки складываются и видны, но цена сделки не
  ниже доли базовой: `pricing.price_floor` (30%), у обиженного жителя `pricing.price_floor_mistreated` (55%; берётся
  большая из двух). Обиженный (`TradeController.floor`): в штрафах оценки `CONFINED` или `IN_VEHICLE`, усталость
  `TIRED`/`EXHAUSTED` или расписание длиннее `rallies.fair_work_hours` (`Union.overworked`). 0% отключает порог
  (цены как в ванилле). Порог цены = `ceil(base × доля)`, не меньше 1.
- `TradeController.applySession(villager, player)` (из `VillagerPricesMixin` обеих версий, теперь с игроком): для
  каждой сделки `PriceFloor.breakdown`: ванильная часть (`specialPriceDiff` к этому моменту) раскладывается на героя
  (`heroDiscount`: `max(1, floor((0.3 + 0.0625 × уровень) × base))`, как в ванили), лечение (доля репутации от сплетни
  `MAJOR_POSITIVE`, `floor(rep × priceMultiplier)`, не больше всей скидки за репутацию) и остальную репутацию
  (`VanillaDiscounts.of`); дальше наценка мода (`PriceMath.delta` от множителя сессии, как раньше) и сколько вернул
  порог. В `specialPriceDiff` добавляется наценка плюс возврат. Спрос (`demand`) порог не трогает: это надбавка
  сверх. Сделка заказа (для игрока без мода) пропускается: её цена уже посчитана.
- Разбор хранится на жителе (`fairtrade:prices`, не сохраняется, убирается в конце торговли) и уходит клиенту
  `PriceBreakdownPayload` (7 чисел на сделку, `PriceFloor.pack`): после открытия окна и при каждом пересчёте во время
  торговли (пополнение, сплетни), если включён `features.status_badge`. Клиент: `PriceTooltip` из
  `MerchantScreenMixin.extractContents`: мышь над строкой сделки (ряды ванили: x 5, y 18, 88×20, 7 штук, сдвиг
  `MerchantScreenAccessor.scrollOff`), но не над её предметами (у них свои подсказки): база, лечение, репутация,
  герой, «лавка и условия», спрос (цена сейчас минус посчитанная), порог (и сколько вернул), цена сейчас. Скидки
  зелёным, наценки красным. Тот же разбор в окне особого заказа.

### Призрак чертежа

- Только клиент: `client/blueprint/BlueprintGhost` (один на игрока, забывается при выходе и смене измерения).
  Сначала следует за прицелом (`player.pick` на 48 блоков, центр основания в клетке перед гранью), в начале
  клиентского тика перехватывает клики: ЛКМ поворачивает (`Rotation`), ПКМ ставит, присесть + ПКМ убирает;
  `consumeClick` + `setDown(false)`, чтобы игра не ломала и не использовала. Повёрнут так, чтобы северная сторона
  чертежа смотрела на игрока.
- Поворот клеток как у структур (`StructureTemplate.transform`, тест сверяет), блоки через `BlockState.rotate`.
  Сверка с миром раз в 5 тиков (в режиме следования каждый тик): «на месте» = тот же блок и те же свойства формы
  (facing, axis, half, тип плиты...), горящая лампа или соединения забора не важны; воздух или заменяемый блок =
  «нет»; иначе «мешает».
- Рисование отдельно от логики, в `client/blueprint/GhostDrawing` (у 1.21.1 свой файл); призрак отдаёт ему
  `drawn(level)`, видимые слои (`shownBottom/shownTop`), недостающие и мешающие клетки слоёв (`missingShown`,
  `wrongShown`) и `hidesFace`. Вызов из `FairTradeClient.submitLevel`: Fabric `LevelRenderEvents.COLLECT_SUBMITS`, NeoForge
  `SubmitCustomGeometryEvent`; одинаково в 26.2 и 26.3. Рамка всей постройки и красные рамки через
  `submitShapeOutline` (`RenderTypes.lines()`); недостающие блоки через `submitCustomGeometry` с
  `Sheets.translucentBlockItemSheet()`: квады модели (`BlockStateModelSet.get(state).collectParts`) пишем сами с
  альфой 0x90 и полным светом; тонируемые квады красим цветом блока на карте (API цветов биома разное в версиях);
  грани к сплошному блоку мира или к такому же призраку не рисуем. `TransientBlocks` из 26.3 не подошёл: его нет в
  26.2.
- Слои как в Litematica: `BlueprintGhost.Layers` ALL / ONLY / UP_TO и текущий слой. Клавиши `client/blueprint/GhostKeys`
  (Page Up, Page Down, Home; своя категория в управлении: на Fabric `KeyMapping.Category.register`, на NeoForge
  `RegisterKeyMappingsEvent.registerCategory`, поэтому категорию передаёт лоадер). Коды клавиш в 26.2 (GLFW) и 26.3
  (SDL) разные, но это константы, а каждая версия собирается против своего Minecraft. Переход из ALL в слой
  начинается с нижнего недостроенного; слой, который при сверке стал готовым, сам сменяется следующим недостроенным.
  Слой плана в книге и слой призрака общие. Ещё клавиши: K (следующий недостроенный слой), N (ось X/Y/Z/нет) и
  стрелки (→ и ↑ плюс, ← и ↓ минус: игроки жмут обе пары), M (панель). `GhostKeys.Key` перечисляет все с клавишами по
  умолчанию.
- `client/blueprint/MaterialsPanel`: список в правом верхнем углу без фона (Fabric `HudElementRegistry.addLast`,
  NeoForge `RegisterGuiLayersEvent.registerAboveAll`, обе с `(GuiGraphicsExtractor, DeltaTracker)`): что ещё нужно для
  показанных слоёв (недостающие и мешающие блоки через `BlueprintMaterials.items`). M выдвигает и задвигает (5 тиков,
  кубическое замедление); строки по одной раз в 3 тика. Звук (чаровальный стол, потом опыт всё выше) только при
  первом счёте для нового призрака, дальше молча: игроку надоедало. Пересчёт при смене чертежа, режима или слоя
  (`BlueprintGhost.panelKey`).
- Блоки без своей модели (сундук, кровать, таблички: их рисует свой рендерер) призрак рисует формой блока
  (`getShape().toAabbs()`) в текстуре-частице. Готовая постройка убирает призрак (`client.hide_finished_ghost`).
- Книга: под описанием чертежа `LedgerPages.GhostControls` (показать; прогресс; передвинуть, убрать, какие слои;
  «Построить сейчас» в креативе).
- «Построить сейчас»: `BuildBlueprintPayload` (id, угол, поворот) → `BlueprintBuilder`: игрок в креативе и
  `blueprints.build_now` (`InstantBuild` CREATIVE / OPERATORS / NEVER, по умолчанию OPERATORS, в одиночной игре игрок
  оператор), постройка ближе 64 блоков, раз в секунду. Мгновенная и пошаговая идут одним заданием (`Job`, мгновенная
  целиком за тик). Каждая клетка: `mayInteract` игрока при начале, `changeable` при установке (граница мира, не
  неразрушимый, без block entity, не колокол и не его опора, кроме колокола этой же постройки); не тронутые
  считаются и называются игроку. Ставит как структуры: сначала блоки без обновлений, потом
  `Block.updateFromNeighbourShapes` (заборы, стёкла) и соседей. Поворот общий с призраком
  (`blueprint/BlueprintPlacement`).
- Стройка на глазах (для трейлера и просто красиво): при `blueprints.build_seconds` > 0 (по умолчанию 5) запрос
  становится заданием `BlueprintBuilder.Job`, которое `GameEvents.serverTick` двигает каждый тик. Клетки, отличные от
  чертежа, по слоям снизу вверх, в слое волной от угла, ближнего к игроку (манхэттенское расстояние); за тик
  `ceil(клеток / (секунды × 20))`, так что любая постройка встаёт примерно за заданное время. У каждого блока облачко
  его частиц, звук установки один на тик (последнего блока). По ходу соединяются только заборы, стёкла и решётки
  (`CrossCollisionBlock`) и стены: общая подгонка формы ломала бы нижнюю половину двери без верхней и изножье
  кровати без изголовья; остальное подгоняется в конце, как при мгновенной постройке. Одно задание на игрока («прошлая
  постройка ещё строится»), при остановке сервера задания бросаются. Призрак у игрока сам «тает» по мере стройки.
- Тесты: `BlueprintsTest` ставит призрак настоящими кликами (поворот ЛКМ, установка ПКМ), строит пол и кладёт камень
  не туда, проверяет счёт, повороты против структур, скриншоты; NeoForge: дымовая проверка ставит призрак и
  фотографирует.
- Общий призрак (просьба игроков: строить один дом вдвоём). Клавиша J (`GhostKeys.SHARE`) открывает
  `ShareGhostScreen`: «только я», «все» или игроки из списка вкладки (`getListedOnlinePlayers`) кнопками-флажками.
  Выбор в `GhostSharing` держится и для следующих чертежей, до выхода из мира. Каждый тик `GhostSharing.sync`
  сравнивает призрак (поставлен, место, поворот, слои) с тем, что серверу сказано в последний раз, и при разнице шлёт
  `ShareGhostPayload`; убран, следует за прицелом или «только я»: шлёт `ONLY_ME`. Сервер (`blueprint/SharedGhosts`,
  только в памяти) рассылает `SharedGhostPayload` тем, кому можно и у кого есть мод; блоки чертежа идут только в
  первом сообщении каждому зрителю, потом лишь место и слои. Не чаще: сообщение раз в 2 тика, блоки раз в секунду на
  владельца (`mayGo`); что пришло раньше, ждёт в `WAITING` и уходит из `SharedGhosts.tick`. Вышел владелец: призрак пропадает у всех; вошёл игрок:
  получает показанные ему. Клиент держит чужие призраки в `BlueprintGhost.SHARED` по владельцу, сверяет их с миром
  и рисует как свой, но слой у них от владельца (сам не перелистывается), клавиши и панель материалов только для
  своего. Настройка `blueprints.share_ghosts`. Тест: `BlueprintsTest.sharing` (сервер получает и забывает призрак,
  чужой показывается, двигается без повторной отправки блоков и пропадает).

### Модели доски и вывески

- Нарисованы в Blockbench (исходники прислали вместе с текстурами; имена текстур переведены на латиницу, игра
  не принимает кириллицу в путях). Доска: щит на ножке, листовки с наклоном 5° (в 26.x углы поворота элементов
  модели любые). `groups` в модели от Blockbench, игра их пропускает; оставлены, чтобы модель открывалась
  обратно с группами.
- Вывеска подвесная: `canSurvive` как у фонаря (`Block.canSupportCenter` сверху: потолок, цепь, забор), без опоры
  падает предметом (`updateShape`), без коллизии. Одна текстура на обе надписи; буквы чуть подкрашены (OPEN
  зелёный, CLOSE красный). Модель `shop_sign_closed` наследует `shop_sign_open` (display) и меняет только UV:
  с обеих сторон одна и та же надпись. Демо вешает её под лампу над прилавком (`DemoBuilder.LIBRARY_SIGN`).
- `tools/GenerateTextures.java` старые заглушки вывески и доски больше не рисует.
- Модели martyr_1 для 0.6.0 (Гроссбух закрытый и открытый, планшет с листочками, календари, доска на стене) переносит
  `tools/ImportModels.java "папка с моделями"`: латинские имена, кадры анимаций, копии для 1.21.1 (там деталь
  поворачивается вокруг одной оси на 22,5 или 45°, поэтому четверти оборота вкладываются в саму коробку). Руками эти
  json не править: поменялась модель, запусти инструмент снова. Он же рисует гирлянду и кладёт её проект для Blockbench в
  `art/garland.bbmodel` (правки в проекте сами в мод не попадут).
- Доска: состояние `wall` (клик по боку блока вешает её, держится на блоке сзади). Календарь: состояние `floor`
  (клик сверху ставит настольный), на стене одна из четырёх картинок, случайная по месту блока. Старые миры грузятся
  как есть: у обоих новое состояние по умолчанию `false`.
- **Анимации в руке** (`client/HandAnimations`, все версии, `client.hand_animations`): числовое свойство модели предмета
  `fairtrade:hand_animation` с полем `track` (`ledger`, `tablet_paper`, `tablet_flip`), кадры выбирает
  `range_dispatch` в `items/ledger.json` и `items/union_tablet.json`. Время и кадры считает `core/HandMath` (JUnit
  `HandMathTest`). Пакет экрана пришёл, предмет в руке и другого экрана нет: сначала 0,32 с раскрытия, потом экран;
  закрыл экран, книга закрывается в руке. Только у своего игрока: у чужих предмет неподвижен. Свойство регистрируется
  до загрузки моделей: Fabric через `RangeSelectItemModelProperties.ID_MAPPER`, NeoForge своим событием. В 1.21.1
  нет ни свойств, ни определений `items/*.json`: их читает `ItemFrames` версии (см. «1.21.1: что отличается»).
  Значок Гроссбуха в инвентаре остаётся рисунком владельца.
- **Позы для других игроков** (`content/BusyPlayers` на сервере, `client/BusyPoses` и `BusyPoseMixin` на клиенте, все
  версии): клиент каждый тик по своему экрану решает, чем занят игрок (`UnionTabletScreen` или `TabletModulesScreen`
  с планшетом в руке, `LedgerBookScreen` с Гроссбухом, `FirScreen` с её елью), и при смене шлёт C2S `BusyPayload`.
  Сервер проверяет и каждый тик перепроверяет (предмет в руке, ель на месте и в 8 блоках, не наблюдатель), при
  смене сразу, а пока длится раз в 2 с (`RETELL_TICKS`) шлёт S2C `PlayerBusyPayload` игрокам в дальности прорисовки
  с модом. Клиент забывает чужое через 5 с без вести. `BusyPoseMixin` после `PlayerModel.setupAnim` ставит руки:
  планшет перед лицом, Гроссбух ниже, у ели рука тянется вверх и покачивается (в 1.21.1 рукава копируются заново).
  Своего игрока в первом лице не трогает. У чужого с Гроссбухом свойство `hand_animation` отдаёт раскрытую книгу.
  Не сохраняется. Выключается `client.hand_animations` у смотрящего. Тест: `TabletTest` (поза, проверка сервера,
  `BusyPoses.pin`).
- **Чертёж в Гроссбухе в руке** (`client/ledger/LedgerInHand`, все версии, `client.blueprint_in_hand`): пока есть свой
  призрак (`BlueprintGhost.current`) и Гроссбух в руке, `HandAnimations` держит его раскрытым без экрана и без
  перелистывания раз в несколько секунд (`ledgerPlan`); при смене слоя призрака страница перелистывается один раз.
  `LedgerInHand.place` (из `TabletInHandMixin`, как планшет) переносит раскрытую книгу из позы руки к низу взгляда,
  `draw` рисует на страницах модели `open.json` через `SheetInk` (поверхность `Page` повторяет наклон элементов
  страниц): слева план слоя по `BlueprintGhost.plan` (север вверху, готовые блоки бледные, недостающие в цвете карты,
  не те красные, игрок точкой), справа `stillNeeded(layer)`. `grip` рисует руку игрока снизу под корешком
  книги. Движения поверх позы (`LedgerMotion`, только клиент, свои часы): дыхание, покачивание по пройденному
  пути, толчок при нажатии кнопок использования и атаки, если книга во второй руке; стоя, раз в 22-47 с случайный
  жест (`Fidget`: TIRED, CLOSER, SHUT прикрывает книгу кадрами раскрытия через `HandAnimations.frame`, COVER
  поворачивает к обложке вокруг корешка, RIFFLE листает, REGRIP меняет хват, COMPARE сверяет план с материалами,
  SQUARE выравнивает листы, LIGHT ищет лучший свет), настройка
  `client.ledger_fidgets`; `LedgerInHand.fidget(name)` запускает жест для тестов. Тест: `BlueprintsTest` (книга в
  основной и во второй руке, перелистывание при смене слоя).
  При движении игрока жест плавно заканчивается. На поворотах книга чуть отстаёт от взгляда, при приземлении
  пружинит. Лист чертежа (`LedgerInHand.leaf`) изгибается от корешка к краю, направление зависит от смены слоя.
- **Гроссбух поднимается к глазам** (все версии, `client.ledger_raised`): пока Гроссбух открывается для экрана и читается
  (`HandAnimations.ledgerBook`), `LedgerInHand.raised` растёт 0→1 за 280 мс (вниз 380 мс), и `place` переводит книгу
  из руки (или из позы плана) к глазам: смотрит в глаза с наклоном 12°, на ходу откинута сильнее (чтобы страницы
  были освещены), растянута неравномерно так, что контур модели (`OUTLINE_*`, с тонкими листами) лежит чуть внутри
  разворота экрана (`LedgerBookScreen.spread` даёт его место, поле зрения руки `hudFov`, `READ_FIT`). Пока книга
  поднята, модель сама не листает; закрывается она, только опустившись ниже `SHUT_BELOW`.
- **Разворот печатается на страницах поднятой книги** (все версии): элементы страниц (`LedgerPages`), закладки,
  стрелки и номера рисуют через `LedgerCanvas` в пикселях разворота. `LedgerCanvas.OnScreen` рисует на экране
  текстурой книги; `LedgerInk` записывает кадр в своём оформлении (тёплые чернила на пергаменте, тканевые закладки
  с вышитыми значками, бледные слоты, печатное фото) и отдаёт его руке: `LedgerInHand.draw` при открытом экране
  кладёт его на две наклонные страницы модели (пиксели запекаются плоско `SheetInk.flattened` и заново только при
  изменении, буквы текстом игры со стилями, предметы `PageItem` плоско как в инвентаре, их число поверх). Над левой
  страницей место для закладок (`OVER`), рядом листки и лента из `open.json`. Мышь: луч из глаза по позе, с которой
  страницы нарисованы в последний раз, даёт точку разворота для обычных наведений, щелчков и колеса; подсказка у
  настоящей мыши. Фото: `LedgerPortrait` собирает лицо, нос, робу и руки из слоёв внешности клиента (житель, одежда
  его биома, профессия; ресурспаки и чужие профессии тоже), тонирует под старый снимок. При смене разворота над
  страницами проходит изогнутый лист (`LedgerInHand.leaf`, 360 мс). Пока книга поднимается, экран пуст, мир без
  затемнения, HUD скрыт; текст проявляется с последней трети подъёма. Если рука книгу не рисует (третье лицо,
  анимации рук выключены, `onlyBook` в тестах), разворот плоский на экране, как раньше (`LedgerBookLift`: лёгкое
  затемнение, бумага проявляется за 120 мс, лист 260 мс). 1.21.1: тот же код через `Submits` (предмет
  `renderStatic`) и правила порта (тип и профессия жителя из реестров, пиксели ABGR). Тест: `LedgerBookTest`
  (подъём, книга под разворотом, лист на середине, стрелки и закладка щелчком через 3D-страницы, спуск).

### Митинги профсоюза

- Пакет `union`. Состояние (`UnionState`) с 0.4.2 — вложение уровня `fairtrade:unions` по позиции колокола
  (`Union.peek`/`store`; старое `fairtrade:union` на `BellBlockEntity` переезжает при первом чтении). Колокол пропал:
  жители, взяв новый, переносят его профсоюз (`BellLink.FORMER_BELL`, `Union.carry`, `UnionMath.merge`), ничейные
  записи чистит `forgetLostBells` через `rallies.lost_bell_days`. Удары — своя причина `HITS` (без митинга, отказ
  только виновнику), `Standing` хранит день доброго слова и дни откупов. Состояние: день, обиды по игрокам
  (`Grievance`: имя, очки, причины, день последней обиды, проигнорированные митинги, конец бойкота), митинг
  (`Rally`: виновник, требования, день, идёт ли, пикетируемый пленник, петиция) и день, раньше которого новый митинг не
  планируется; сделки по игрокам (`Patron`), сбор благодарности (`Thanks`) и день, раньше которого новой не будет. Пустое состояние не сохраняется. Чистая логика без мира — `UnionMath` (JUnit `UnionMathTest`).
- Обиды (`rallies.*_points`): торговля с жителем, который заперт или в лодке (`TradeController` после оценки, даже если
  он отказал; раз в день на жителя, несохраняемое вложение `fairtrade:prisoner_trades`), убийство жителя игроком
  (`GameEvents.gone`, `getLastHurtByPlayer`), больничный (`Laws.collapse`: автору личного графика, иначе владельцу
  колокола). Колокол — `Laws.bellOf`. Очки не больше 100, за день без новых обид прощается `forgive_per_day`.
- Дети (`Union.watchChildren`, из `run` раз в 10 с по всем детям колокола, несохраняемое вложение
  `fairtrade:child_watch`): ребёнка впервые смотрят не раньше 10 с после рождения (ферма успевает его выпустить).
  Заперт тогда и моложе минуты — родился в клетке: `birth_points` один раз. Дальше, если ребёнок хоть раз был на
  воле, а теперь заперт или в лодке, — `child_points` раз в день (вдвое больше пленника). Ребёнок, родившийся
  взаперти и так и не вышедший, больше не считается: это ферма, а не жестокость. Обида достаётся ближайшему игроку в
  48 блоках (не наблюдателю), причина `CHILDREN`; спящих не проверяют. Требование `CHILDREN` выполнено, когда ни
  один ребёнок не заперт; пикет тогда может стоять и у клетки ребёнка (`prisoner` по требованиям).
- Ничего не тикает само: жители колокола раз в секунду (`Union.tick` из `VillagerMixin`, сам колокол не чаще раза в
  секунду, `UPDATED`) доводят состояние до сегодня (`at`, по `LeisureMath.day`) и ведут митинг (`run`): набралось
  `threshold` — митинг на завтра против того, на кого больше всего обид (предупреждение в чат раз в день); начинается
  в рабочие часы закона колокола (без закона ванильные), только когда виновник в игре, и сразу отменяется, если
  требования уже выполнены. Идёт до конца рабочего дня; каждые 5 с проверка требований (`demandsMet`: никто из
  деревни не заперт и не в лодке; рабочий день по `Laws.governing` не длиннее `fair_work_hours`; убийство не
  исправить), каждые 10 с выкрик (`rallies.chants`) игрокам в 24 блоках.
- Конец (`UnionMath.Outcome`): требования выполнены — обиды и игноры обнулены, участникам `MINOR_POSITIVE` gossip
  (немного дешевле); откуп — ПКМ по колоколу с `payoff` изумрудами (`Union.onUseBlock` после законов), половина обид
  прощена; рабочий день кончился — игнор, третий (`boycott_after`) — бойкот на `boycott_days`: жители колокола не
  торгуют только с ним; по окончании половина обид прощена, игноры обнулены; выполненные требования снимают бойкот
  раньше (проверка раз в 30 с). После любого митинга перерыв `cooldown_days`.
- Отказ (`Union.refuses` в `TradeController` рядом с `Orders.busy`): идёт митинг — никому, бойкот — виновнику.
- Участники (`joins`, несохраняемое вложение `fairtrade:rallying`): взрослые жители колокола, кроме нанятых, на
  больничном, спящих, в лодке, самого пленника и запертых (проверка при вступлении). Пока житель митингует,
  `Laws.override` (раньше `appliesTo`, так что и без законов) отдаёт `IDLE`: работа, обход станций, заказы и ремесло
  стоят. `RallyBehavior` в idle-пакете (`VillagerGoalPackagesMixin`, приоритет 1): место в кольце радиусом 4 вокруг
  колокола или 3 вокруг пленника (угол от UUID жителя, первая клетка `WALKABLE` по кругу), держит цель ходьбы как
  `WorkRoutine`, смотрит в центр, раз в 3-8 с удар (`WorkAnimation.BLOW`), сердитые частицы, иногда «хмм». Ванильные
  поведения idle-пакета (болтовня с соседом, прогулки, показ товара, взгляд по сторонам; все, кроме обновления
  расписания, 99) обёрнуты в `NotWhileRallying`: на митинге не стартуют, начатые останавливаются. Иначе соседи по
  кольцу сходились поболтать (`InteractWith` + `TradeWithVillager` ведут обоих друг к другу). Рейд или
  зомби уводят его из idle и из митинга. Табличка — `fairtrade:placard` (без контента дубовая табличка) с меткой
  `fairtrade_rally`; `VillagerHandsMixin` не даёт ванили её снять, `Union.tick` снимает оставшуюся.
- Дети на митинге (`children_join`, `Rallying.child`): тот же `RallyBehavior`, но ребёнок бегает (скорость 0,7) по
  кольцу на 2 шире взрослых, от точки к точке через 45°, иногда разворачивается, подпрыгивает с зелёными искрами и
  радуется. Точки только на ±1 блок по высоте (иначе выбирает верх стены), застрял на секунду — бежит к следующей. В
  руке флажок: та же `placard` с картинкой `flag` (своя модель: палка и полотнище).
- Картинка на табличке (`UnionMath.placardPicture`, детерминированно от UUID жителя): требования (каждое дважды), два
  лозунга (`emerald`, `fist`) и примерно в 20% лицо виновника, если он в сети. Сервер кладёт имя картинки в
  `custom_model_data` (строка 0), для лица ещё `profile` игрока. `items/placard.json` выбирает модель по строке; в
  инвентаре плоская иконка. Лицо — `composite`: доска, `minecraft:special` `player_head` со сплющенной трансформацией
  (голова становится лицом на доске) и знак «нельзя» поверх. Модель доски нарисовал martyr_1 (Blockbench), дерево —
  ванильные текстуры по ссылке, картинки 32×16 в атласе блоков (`tools/GenerateTextures boards`).
- Клиент: `VillagerRendererMixin` замечает табличку в руке (`BlowPose.placard`), `VillagerModelMixin` выставляет
  скрещённые руки вперёд на уровне груди (ниже носа, и при встряхивании тоже), `CrossedArmsItemLayerMixin` рисует
  табличку вместо скрещённых рук: низ палки в руках, палка перед носом, доска над глазами (поворот на пол-оборота
  через отрицательный масштаб: в 26.3 нет `mulPose` с кватернионом, в 26.2 нет `rotate` с осью). У детей своя модель
  (`BabyVillagerModel`, обе версии: голова от 8 до 16 пикселей, руки на 17,5), поэтому для них руки ванильные, а
  флажок ставится отдельными константами: палка в руках сбоку от головы.
- Петиция (`Petitions`, `rallies.petitions`): пока митинг запланирован и петиции нет, раз в 2 с ближайший к
  виновнику взрослый житель колокола в 16 блоках (не спящий и не запертый) отдаёт её: в инвентарь, при полном под ноги
  (`UnionMath.handPetition`, `Rally.petition`: id, статус `handed/signed/refused/broken`, срок). Не в рабочие часы дня
  митинга, когда он вот-вот начнётся. Предмет — бумага с меткой `fairtrade_petition` в `custom_data` (id, колокол,
  измерение, виновник, требования, статус, подпись), с контентом ещё `item_model` `fairtrade:petition`; так что
  работает и без контента. ПКМ (`GameEvents.useItem`) шлёт `PetitionScreenPayload`: строки требований строит сервер
  по миру сейчас (пленники по имени и месту, выполненное зачёркнуто с галочкой), состояние листа
  (`OPEN/SIGNED/REFUSED/CLOSED/FOREIGN`) и подпись. Клиент без мода получает текст в чат. `PetitionScreen`: лист,
  прочерк подписи 140×34, рисование мышкой (`MOUSE_BUTTON_LEFT`: в 26.2 это 0, в 26.3 1), «Подписать», «Стереть»,
  справа сверху «Отказаться» → «Точно?» + «Да»; ответ — `PetitionAnswerPayload` (точки `x << 8 | y`, бит 16 —
  начало штриха, не больше 800). Сервер проверяет, что лист у игрока, петиция та самая и без ответа
  (`UnionMath.answerable`). Подпись: митинг переносится на `petition_days` (срок), подпись сохраняется в предмете.
  Отказ: ближайший житель в 24 блоках отвечает («Всё ясно с вами», `VILLAGER_NO`), митинг по плану. Подписанный: раз
  в 5 с (и в день срока каждую секунду) `UnionMath.kept` — исправимое исправлено (`Union.fixed`), а при убийстве
  наступил срок — исход `KEPT`, всё прощено. Новая обида этому колоколу до срока (`UnionMath.offend`) — статус
  `broken`, митинг сегодня же. Митинг после подписи (`Rally.promiseBroken`) злее: откуп вдвое
  (`UnionMath.payoff`), игнор за два, половина выкриков `chant.broken.*`, лицо виновника на 40% табличек. Подписанный
  митинг не отменяется из-за спада обид (`newDay`). Без ответа к сроку митинг обычный.
- Благодарность (`rallies.thanks`): митинг «за». `UnionState.patrons` считает сделки игроков с жителями колокола
  (`Union.onTradeCompleted` из `TradeController.onTradeCompleted`, до 100 000) с прошлой благодарности.
  `UnionMath.patron`: больше всех сделок и не меньше `thanks_min_trades`, только если обид нет ни на кого (даже
  игноров и бойкотов), митинга нет и наступил `next_thanks_day`. День благодарности — `UnionMath.thanksDay`
  (SplitMix64 от `bell.asLong()` и дня, `thanks_chance` из 100, один ответ на весь день). Раз в 5 с в рабочие часы,
  если митинга и виновника нет: такой день, игрок в сети в 128 блоках от колокола и `Union.allWell` (есть взрослые;
  никто не заперт и не в лодке, дети тоже; никто не работает дольше `fair_work_hours`) — сбор (`UnionState.Thanks`:
  игрок, имя, день, игровое время конца — 3 минуты). Участники те же (`joins`, `Rallying.thanked`), `RallyBehavior`
  ставит их в кольцо у колокола с флажками (без контента мак), смотрят на игрока в 24 блоках, машут, зелёные искры и
  «радуются»; дети бегают как на митинге; выкрики `chant.thanks.*`. Торговать с ними можно. Через 15 с после начала
  сбора (успели собраться), когда игрок в 8 блоках от колокола, ближайший к нему взрослый участник становится дарителем
  (`GIVERS` по колоколу, не сохраняется; `Rallying.giver`): `RallyBehavior` ведёт его к игроку. В 2,5 блока начинается
  речь (`SPEECHES`, по секунде из `thanking`): три реплики в чат игрокам в 24 блоках через 3 с (средняя из трёх
  вариантов), потом в руке `ThanksGift.shown()`, через 2 с вручение. Игрок отошёл дальше 8 блоков или даритель пропал —
  речь сбрасывается, подарок из руки убирается (и `Union.tick`, если остался). Подарок `ThanksGift`: ванильный
  `red_bundle` без `bundle_contents` (в него ничего не положить), `custom_data` `fairtrade_gift` со строкой
  содержимого, имя, описание, блеск; работает без контента и на клиенте без мода. Содержимое при вручении
  (`UnionMath.gift`, JUnit): `thanks_gift` изумрудов, случайный цветок из 11 и вещь из `GIFT_POOL` по редкости
  (обычные 60, необычные 30, редкие 10 из 100), в каждом третьем вторая, другая; запись `writeGift/readGift`
  (`id*count`, `!` у редкой). С редкой в описании «Тяжелее, чем кажется...». ПКМ (`GameEvents.useItem` после петиции)
  разворачивает (в инвентарь, при полном под ноги; неизвестный id пропускается, подарок старого вида без строки —
  изумруды и мак), звук и искры, у редкой ещё звук уровня и частицы тотема, список в чат; подарок исчезает и в
  творческом режиме. После вручения участникам `MINOR_POSITIVE` 25, сделки обнуляются, следующая через `thanks_cooldown_days`. Не пришёл за 3 минуты,
  кончился рабочий день или день, в деревне что-то не так (проверка раз в 5 с) — расходятся, следующая не раньше
  завтра. Любая обида (`UnionMath.offend`) сразу отменяет сбор. Без петиций и откупа: не праздник, а короткий сбор.
- Эскалации (обе в `UnionMath` с JUnit, мировая часть в отдельных классах, ничего из хода не сохраняется, кроме дня
  голема).
  Побег из клетки (`rallies.jailbreak`, `Breakout`): `UnionMath.breaksOut` — идёт пикет у пленника, у виновника не
  меньше `jailbreak_after` игноров (`Grievance.ignored`) и `Breakout.mayBreakOut`. С 0.4.2 `rallies.jailbreak_mode`:
  `ESCAPE` (по умолчанию) — через 30 с пикета пленник выходит из лодки, в клетке остаётся бумага-записка (имя и
  описание), он телепортируется на ближайшее место у колокола (`spotNear`), ничего не ломается и `mobGriefing` не
  нужен. `BREAK` — как ниже, мягкие блоки только из тега `fairtrade:cage_breakable`, перед ударом
  `Platform.mobMayGrief` (Fabric: правило; NeoForge: `EventHooks.canEntityGrief`), нельзя — пикет просто пикетирует. Из
  `Union.run` раз в секунду `Breakout.step` (`JOBS` по колоколу): 30 с пикет стоит, потом стену выбирает
  `UnionMath.breach` — по клеткам, куда пленник может дойти (`ConfinementCheck.standableCells`, до 256), стороны со
  стеной (`Side`: блок у ног и у головы — `Cell.OPEN/SOFT/DOOR/HARD`, есть ли где встать за стеной), ближние к колоколу
  первыми; ломают один блок: мягкий у ног над пустотой, у головы над пустотой или дверь (обе половины). Мягкий —
  брёвна, доски, деревянные заборы, калитки, двери, люки, стекло (`BlockTags.IMPERMEABLE`) или звук дерева/стекла;
  не с блок-сущностью и не неразрушимый. Одним блоком не выйти — пикет просто пикетирует. Ломает ближайший взрослый
  пикетчик (`Rallying.walkTo` ведёт его в `RallyBehavior`), в 3,5 блока: 6 с удары (взмах, звук удара блока, трещины
  `destroyBlockProgress`, `UnionMath.cracks`), потом `destroyBlock` без дропа и сам блок предметом (`popResource`,
  стекло тоже). В лодке/вагонетке (не живой транспорт) — бьёт её `hurtServer` насмерть, выпадает предметом.
  Освобождённый получает `Rallying.walkTo` = колокол, остальные пикетируют вокруг него по дороге; MET-проверка ждёт
  (`Breakout.freeing`). У колокола (3 блока) или через 30 с — исход `FREED`: обиды как у `MET`, но без gossip, своё
  сообщение. Сообщение `union.breaking`, когда пикетчик идёт ломать.
  Предупреждение голема (`rallies.golem_warning`, `GolemWarning`): `UnionMath.golemDue` — бойкот или не меньше
  `golem_after` игноров, и сегодня голем не ходил (`Grievance.golemDay`, сохраняется, `-1` — никогда; переживает
  обиды, новый день и конец митинга). Раз в 5 с из `Union.run`, кроме мирной: игрок в сети в 64 блоках от колокола,
  не творческий, не наблюдатель; ближайший к нему в 32 блоках голем деревни (`!isPlayerCreated`, без цели).
  День отмечается сразу (`golemSent`). Голем идёт `getNavigation().moveTo` до 2,5 блока (30 с, иначе сдаётся),
  взмах — событие сущности 4 (анимация и звук у клиента), урон `UnionMath.golemDamage`: 6, но здоровье не ниже 8; на
  сложном делится на 1,5 заранее; меньше 1 — только взмах. `hurtServer` с `mobAttack(golem)`: обычный отброс, и если
  игрок ударит в ответ, голем враждебен по-ванильному.
- Исправления после игры (0.3.0), у каждого тест.
  Клетка по высоте лица: `ConfinementCheck` судил клетки по типам пути, а стеклянная панель, решётка, цепь для
  `getPathTypeFromState` «открыты» (не полный блок). Теперь клетка засчитывается, только если тело моба в неё влезает
  (`fits`: короб 0,58 в ширину от 0,55 над полом до роста, `level.noCollision`); двери (закрытая деревянная, открытая)
  по-прежнему проход. Шаг вверх требует места для прыжка над текущей клеткой, шаг вниз - прохода по краю. Игровой
  тест `EscalationTest.cellAtFaceHeight` (панели вокруг головы: заперт; без них свободен; решётка с одной стороны:
  свободен).
  Побег: `UnionMath.breach` теперь даёт проём, а не блок (`Breach.feet/head`): один мягкий блок, где хватает одного,
  иначе мягкая стена в два блока целиком; клетка 1x1 из стекла в два блока раньше давала «не выйти» и пикет сдавался
  (JUnit `aSoftWallTwoBlocksHighIsOpenedBothBlocks`). Трещины на оба блока (второй с id `-1 - id`). Пикетчик, который
  за 20 с не подошёл на 3,5 блока, бьёт с места, если ближе 8 (переполненный зал, лодка на воде). Лодка ломается
  `hurtServer`; если не сломалась, снимается и падает предметом (`getPickResult`); пленник, всё ещё запертый после
  лодки или в клетке внутри клетки, - сразу следующий проём. `UnionMath.breakoutBlock` называет причину, если побег не
  начался (выключен, нет митинга, митинг у колокола, мало игноров, нет `mobGriefing`); игнор считается только у
  митинга, кончившегося с рабочим днём (остановленный командой - нет).
  Голем: день отмечался сразу при выходе голема, и задержанный в пути (обход стены, собственные цели) больше в этот
  день не приходил; брались только големы, рождённые деревней. Теперь день отмечается после удара, неудачный поход
  повторяется через 2 минуты (`RETRY`, не сохраняется), путь к игроку пересчитывается каждую секунду, на дорогу 60 с,
  удар с 3 блоков; без своего голема деревни идёт построенный игроком (ванильные правила: такой не враждует с игроками).
  `UnionMath.golemReason` (выключен, обид нет, рано, уже сегодня) + в мире мирная сложность, не в сети, творческий
  режим, далеко, повтор, нет голема. Игровой тест `EscalationTest`: бойкот, голем деревни в 8 блоках, игрок в
  выживании: здоровье упало, не ниже 8, день отмечен, второго удара нет.
  `/fairtrade rally [<колокол>] debug` (`Union.debug`): строка побега (`Breakout.status`: почему нет, ждёт N с, кто
  идёт и сколько осталось, что ломает и какой удар, свободен) и по строке голема на каждого игрока с обидами
  (`GolemWarning.status`).
- Причины обид (`UnionState.Cause`: клетки, лодки, переработка, убийства, дети, удары) копятся в `Grievance.causes`
  (сохраняется, `causes`), рядом с причинами митинга (`Reason`). Очки угасают и прощаются целиком, поэтому показ - доля:
  `UnionMath.causePoints` масштабирует данные очки к оставшимся; что было до учёта причин, показывается как «прежние».
- Планшет профсоюза (`fairtrade:union_tablet`, `UnionTablet`, только с `register_content`): картограф 2-го уровня и
  выше продаёт его по `rallies.tablet_price` (12 раз до пополнения, 5 опыта, множитель 0,05), предложение добавляется в
  начале торговли (`TradeController`, до цен) и сохраняется с остальными; выключен - убирается. ПКМ (`GameEvents.useItem`
  после подарка) - ближайший колокол в 64 блоках, строки собирает сервер: «Мои дела» (настроение деревни, разбивка по
  причинам, до ропота - сколько проступков обычного размера `prisoner_points`, когда митинг, петиция, игноры,
  бойкот) и «Жители» (профессия или «ребёнок», усталость, заперт, в лодке, больничный; в творческом - проценты, в
  чате и уровень). В выживании слова (`TabletWords`, JUnit `TabletWordsTest`: доли порога 34% и 75%, проступки 1 и до 3,
  сегодня/завтра/через несколько дней, усталость от половины до «устал», дни бойкота), в творческом цифры.
  Сервер шлёт `UnionTabletPayload` с цифрами отдельно: неделя очков (`history`: конец каждого из шести прошлых дней и
  сейчас), пороги ропота и митинга (`limits`: `TabletWords.murmurAt`, треть порога, и сам `threshold`), очки по
  причинам (`causes`, по порядку `Cause`, последними «прежние»), короткие строки (`notes`: настроение, до митинга,
  митинг, петиция, игноры, бойкот; словами или цифрами по режиму) и жители (`Resident`: имя или профессия, усталость в
  процентах или -1, флаги ребёнок/заперт/в лодке/больничный и слово усталости), до 64 в каждом списке. Без мода на
  клиенте - строки в чат, в сборке 1.21.1 тоже в чат. Текстура - `tools/GenerateTextures union_tablet`.
- **Планшет держит бумаги** (0.6.0, `content/TabletItem`, `content/TabletSheets`). Что можно цеплять: тег предметов
  `fairtrade:tablet_sheets`, сколько: `rallies.tablet_sheets` (1, до 32) и ещё `rallies.tablet_clip_sheets` (3) с
  большим зажимом. В руке без зажима бумагу держат две кнопки, с зажимом его пластина (`client/union/TabletFittings`).
  Лишние бумаги (зажим сняли, число уменьшили) не пропадают, `TabletSheets.hasRoom` только не даёт цеплять новые.
  Старые числа 7 и 9 из файла настроек тестовых сборок `FairTradeConfig.migrate` меняет на 1 и 3 (`config_version` 2).
  Хранится в ванильном компоненте `CONTAINER`,
  верхний лист первым; доска профсоюза всегда среди листов: это пустой слот между бумагами, а если пустого нет, то
  последняя. Планшет без бумаг равен обычному, старые планшеты менять не надо. Цепляет и снимает `TabletItem` (хуки
  мешочка, ПКМ в инвентаре), листает `TabletSheets.turn` (Shift + ПКМ в воздухе).
  - Верхний лист работает как в руке: `TabletSheets.withTop` на время обработчиков мода (`GameEvents.useEntity`, чтение
    бумаг в `useItem`) кладёт его в руку вместо планшета, потом возвращает планшет и записывает, что стало с листом
    (потрачен, проштампован). Поэтому новый обработчик бумаги, который смотрит в руку, с планшетом работает сам.
    Клики по блокам так не подменяются.
  - Искать бумагу у игрока только через `TabletSheets.find` и `replace` (инвентарь и планшеты в нём), проверять «держит
    ли» через `TabletSheets.holds`: своя петля по инвентарю не увидит лист на планшете.
  - Картинка верхнего листа: `VersionBridge.tabletPicture` пишет номер в `CUSTOM_MODEL_DATA`, модель выбирает
    `paper_N` (видно и другим игрокам, в 1.21.1 через `overrides`). Список листов пишется в `LORE`. Лист сменился в
    руке: `HandAnimations` один раз прокручивает перелистывание. Игровой тест `TabletSheetsTest`.
- История обид у колокола: `UnionState.history` (`GrievanceHistory`, кольцевой буфер на 7 игровых дней; сохраняется
  как `history` с `format`, сохранения без неё грузятся). `UnionMath.newDay` записывает каждому игроку с обидой или
  историей очки на конец каждого прошедшего дня (за тихие дни уже с прощением, `UnionMath.history`); пропущенные дни
  (сервер стоял) повторяют последнее значение, игрок с одними нулями выпадает. JUnit: `ChalkboardTest`,
  `UnionMathTest`.
- Экран планшета с 0.6.0 - бумага под зажимом (`UnionTabletScreen`, доска и лист - `PaperBoard`, цвета с модели
  martyr_1; до 0.6.0 была меловая доска, она осталась у старосты: `ElderSlateScreen`, `ChalkBoard`). Рисует тот же
  `Chalk`, но карандашом (`Chalk.pencil`: без пропусков, ровнее), красным и зелёным из `PaperBoard`.
  - **Живой планшет** (все версии, `client.hand_animations` включены, вид от первого лица, интерфейс не спрятан):
    `TabletInHand` рисует прямо на листе модели. Страницы одни и те же: они рисуют на холсте `PaperCanvas`, а он или
    экран (`PaperCanvas.of`), или лист модели (`SheetInk`: пиксели квадратиками через `submitCustomGeometry` с белой
    картинкой `textures/misc/white.png`, буквы через `submitText`, слои через `order`).
    - В руке: график недели, ступень, настроение, день митинга. Данные шлёт сервер (`UnionGlancePayload`): раз в 4 тика
      смотрит, у кого в руках планшет со страницей профсоюза сверху, и шлёт, когда планшет взяли, а потом раз в
      `rallies.tablet_live_seconds` (1; 0 выключает), только если что-то изменилось. Колокола рядом нет, лист пустой.
    - ПКМ: экран открывается сразу (`UnionTabletScreen.inHand`), но сам ничего не рисует, он ловит мышь. Предмет за
      0,45 с (`HandMath.RAISING`) поднимается к глазам и ложится набок, зажим слева; наклоняется за мышкой до 4 градусов.
      Мышь на лист переводит `TabletInHand.finger` (луч из глаза на плоскость листа), кнопки нарисованы карандашом. Лист
      переворачивается дугой через зажим (`core/PageCurl`, JUnit `PageCurlTest`) и остаётся под ним: перекинутый через
      зажим, огибает край доски и ложится на оборот; там висит по листу на каждую страницу перед текущей
      (`UnionTabletScreen.thrownBack`, каждый следующий чуть шире прежних, `PageCurl` с `before`, чтобы не входил в них),
      а при переходе на первую страницу все они разом раскрываются обратно (`returning`). Раньше лист выскальзывал из-под
      зажима и пропадал, а потом копился без счёта. Свет только
      мира и лампочки (см. «Модули»). `TabletHudMixin` прячет интерфейс, пока читаешь. Ударили, забрали планшет, сменили вид: экран
      закрывается.
    - Вызывает `TabletInHandMixin` в `versions/26.2`, `26.3` и `1.21.1` (классы отрисовки рук там разные). Числа `RIGHT`, `LEFT`,
      `BOARD` и размеры в `SheetInk` повторяют модель планшета: поменялась модель, поправь и их.
    - Бумага сверху (`TabletInHand.drawPaper`): имя и строки подсказки (`LORE`) без серых, те про управление. Заполненная
      карта рисуется самой игрой (`MapRenderer`), её данные на планшете шлёт `UnionTablet.showMap`.
  - **Модули планшета** (0.6.0, `content/TabletModule`, `content/TabletModules`). Восемь предметов `fairtrade:tablet_*`,
    ставятся и снимаются теми же ПКМ в инвентаре, что бумаги (`TabletItem`; сначала снимаются бумаги). Лежат в
    `CUSTOM_DATA` планшета под `fairtrade_modules`: `on` (ключи через запятую, в порядке установки) и `charge` (секунды света
    в лампочке; снятая лампочка уносит его с собой). Порядок в `TabletModule` это порядок флагов `custom_model_data`,
    по ним `items/union_tablet.json` рисует модули; флаг «горит» стоит седьмым (индекс 7), антенна после него (8): старые сохранённые модели не сдвигаются; новый модуль добавлять в конец, после антенны.
    Модели для инвентаря и предметы рисует `tools/TabletModules.java`. В 1.21.1 флаги читает `ItemFrames` версии прямо из `TabletModules.flags`.
    - В первом лице `minecraft:display_context` выбирает `item/tablet/hand_1..7` с общей рамкой.
      Плоскость бумаги та же. `TabletFittings` размещает приборы в полях рамки 228 x 168, `SheetInk.flattened` один раз
      убирает наложение цветных прямоугольников. `TabletInHand.grip` подводит руку игрока под край. Поворот и скин
      рисуют через `TabletInHandMixin` нужной версии. `TabletHudMixin` узнаёт серверное оповещение `fairtrade.tablet.bell`
      и запускает затухающее качание. Для карты используется её страница; на рамке она 3D-свиток на нижнем торце в
      медных скобах (`TabletFittings.scroll`: скобы, бумага, медные ручки, латунные ремешки, суша, море и тропинка,
      красная лента).
    - Антенна в руке (`TabletAntenna`, все версии): медная мачта с аметистом в правом верхнем углу (при чтении).
      В руке она сложена вдоль верхнего края, при подъёме планшета (`HandAnimations.tabletRaised` от 0,4 до 0,9,
      плавно) поворачивается и встаёт, наклонённая наружу. Пружинит как колокольчик (те же шаги от глаза, но тянет к
      своему положению, отклонение до 35°, сложенная почти не качается), камень слегка светится. Цветные коробки у
      колокольчика, антенны и свитка общие (`GearBoxes`). Экран модулей ведёт линию гнезда антенны в тот же угол и
      рисует её там же плоско; модель планшета (`item/tablet/module_link`) сложенная.
    - Правый клик планшетом или Гроссбухом без взмаха руки и без «кивка» предмета (`QuietUseMixin`, свой файл у
      каждой версии): ответ остаётся SUCCESS (Fabric шлёт пакет использования только при нём), а глушатся вызовы
      `swing` и `itemUsed` после `MultiPlayerGameMode.useItem` в `Minecraft.startUseItem` (срез `@Slice`, потому что
      NeoForge добавляет свои взмахи раньше, и номера вызовов у него другие).
    - Колокольчик в руке (`TabletBell`, все версии): маленькая 3D-фигурка из цветных коробок на цепочке, висит на
      ушке у края рамки (снизу справа, когда планшет читают набок; в руке стоя он под нижним краем). Это маятник:
      поза руки уже содержит поворот камеры (игра начинает её с поворота взгляда, в 26.2 и 26.3 одинаково), поэтому
      «вниз» в её осях это вниз мира. Считается в блоках от глаза, шагами по 1/240 с: тяжесть, затухание, ушко
      двигают ходьба (с долей 0,6), поворот головы и рука; сквозь доску не проходит (шар против коробки доски).
      Оповещение (`TabletInHand.ring`) толкает его вбок. Своё состояние у каждой руки; `TabletBell.tilt` для тестов,
      `TabletTest` проверяет, что он висит вниз в руке, с опущенным взглядом и на поднятом планшете, и раскачивается.
    - Экран модулей (`client/union/TabletModulesScreen`, клавиша U = `GhostKeys.Key.TABLET_MODULES`, её не съедает
      `GhostKeys.presses`; карандашная кнопка «Модули» на листе `UnionTabletScreen`). Своего меню (MenuType) нет: клик
      шлёт C2S `TabletFitPayload` (поставить из слота инвентаря / снять модуль), сервер (`content/TabletFitting`)
      проверяет планшет в руке, слот и модуль, вторая лампочка меняет первую, редстоун кормит лампу, зажим не
      снимается, пока бумаг больше, чем держится без него; инвентарь доходит до клиента обычной синхронизацией.
      Пока экран открыт, `HandAnimations.readsTablet` держит планшет поднятым (дальше, `TabletInHand.MODULES_AWAY`),
      пунктир от гнезда ведёт к точке рамки через `TabletInHand.rimOnScreen` (ставится в `TabletModulesScreen.spots`
      из `FairTradeClient`). Пока планшет поднимается (до 1,2 с), экран ничего не рисует и не ловит клики, потом
      панели за 0,18 с въезжают с краёв (`comingUp`, `APPEAR_MS`). Без поднятого планшета (третье лицо, 1.21.1) экран
      сразу рисует плоскую картинку. Тест: `TabletTest.modulesScreen`.
    - Свет: в руке к свету мира добавляется `TabletModules.light`, по листу он слабеет от лампочки (`SheetInk.Light`);
      на обычном экране лист темнеет (`TabletLight`). `rallies.tablet_needs_light` выключает темноту.
    - Лампочка горит (`TabletModules.burn`, раз в 5 секунд) только в руке, в темноте и не в творческом режиме. Запись
      меняет предмет, поэтому `TabletItem` отвечает Fabric и NeoForge, что заново брать его в руку не надо.
    - Колокольчик: раз в секунду `UnionTablet.ring` сравнивает настроение деревни с прежним. Компас: `UnionGlancePayload.compass`,
      стрелку рисует `SheetInk.needle`. Карта: `UnionTabletPayload.places` (рабочие места жителей; у жителя с
      профессией без места то, к которому он идёт, `UnionTablet.workstation`: житель в лодке до своего места не
      доходит, и без этого его лавки на карте не было), страница
      `UnionTabletScreen.mapPage`; перед открытием сервер шлёт `TabletMapPayload` (`union/TabletMap.of`: упакованные
      id `MapColor` верхнего блока с тенью по высоте, как у ванильной карты, радиус по дальней лавке 32..64, и слой
      лавок: `TabletMap.houses` заливает комнату вокруг рабочего места, все лавки разом по шагу от каждой, так что
      общее помещение делится по расстоянию; столбец берётся, если над полом лавки крыша в 2..12 блоках, а на высоте
      головы ничего твёрдого: стены, двери и окна заливку останавливают, иначе первая лавка забирала полкомнаты
      соседа под общей крышей; и ещё на этой высоте должно быть твёрдое хотя бы с трёх сторон из четырёх в пределах
      12 блоков (`HOUSE_WALLS`): так ларёк, открытый на улицу, остаётся домом, а навес перед ним и проход между
      ларьками под одной длинной крышей нет (без этого дом обегал ларёк кольцом); без крыши или если дом вышел меньше
      4 столбцов, квадрат 3 x 3; проверка в `TabletTest.houses`: комнаты с общей стеной и ларьки). Клиент
      (`client/union/TabletMapView.View`) режет из карты кусок под рамку страницы (масштаб 1 или 2, `MAP_ZOOM`,
      середину держит в пределах карты), рисует его `Chalk.image` отдельной меткой «под» (`ChalkSketch.Mark.under`: на
      поднятом планшете уходит в нижний слой `SheetInk`, значки сверху не мигают) и обводит жёлтым только дом лавки
      под мышью (`outline`, запекается в копию картинки) с подсказкой, кто там работает и как далеко (те же строки,
      что у значка, `MapDrawn.about`). Перетаскивание двигает карту, правый клик и колесо
      приближают в точке мыши. Закрыл планшет на странице карты: `TabletInHand.putDown` запоминает её, и в руке
      вместо взгляда рисуется карта вокруг игрока (в радиусе карты, перерисовка при сдвиге на пиксель).
      В 1.21.1 `MapColor` отдаёт ABGR, правило порта зовёт `swap`. Эндер-печать (`STAMP`): `Petitions.hand` кладёт
      петицию прямо на планшет, `Petitions.answer` берёт и незагруженную деревню (не чаще раза в секунду).
    - Антенна (`LINK`, флаг 8 после «горит»): `UnionTablet.bellFor` берёт колокол в 64 блоках и запоминает его в
      `CUSTOM_DATA` `fairtrade_linked_bell` (позиция и мир, `TabletModules.link`); дальше 64 блоков планшет с антенной
      читает запомненный (`rallies.tablet_link_range`, 0 = везде в этом мире). Так работают открытие, взгляд в руке,
      колокольчик и журнал. Взгляд и колокольчик (раз в секунду) не грузят чанк далёкого колокола: `Union.heard` и
      `VillageTrust.heard` читают то, что хранит уровень (профсоюз доводится до сегодня без записи, доверие как в
      `VillageTrust.known`); грузит его только открытие планшета, по ПКМ.
  - В 1.21.1 и без анимаций обычный экран: доска въезжает снизу за 0,3 с (`ChalkSchedule.slideOffset`, ease-out cubic),
    прежний лист складывается снизу вверх за зажим (`PaperBoard.fold`, 0,34 с). `TabletTest` снимает оба вида: этот с
    выключенными анимациями, живой как `fairtrade_live_*`.
  Страница рисуется за 1,5 с: каждая метка (штрих, слово, картинка, штриховка) получает долю времени по своей
  длине (`ChalkSchedule.progress`), слова пишутся по буквам. Время реальное (`System.nanoTime`), не тики. Штрихи по
  Брезенхему с отклонением руки (`ChalkMath.stroke`: сглаженный шум от фиксированного зерна, концы на месте), мел
  ложится неровно (`ChalkMath.alpha`, редкие пропуски), всё от зерна метки, поэтому картинка не дрожит; пиксели
  штрихов считаются один раз при раскладке страницы. Клик или клавиша (кроме Esc) показывают всё
  сразу; звук карандаша - тихий `UI_CARTOGRAPHY_TABLE_TAKE_RESULT`, не чаще раза в 420 мс. «Мои дела»: график
  недели (`TabletChart`: запас над линией митинга, числа на оси без наложений), красным пунктиром ропот и митинг, под
  графиком причины - картинки (замок, лодка, часы, крест, ребёнок, песочные часы) со штрихованными полосами, справа
  короткие строки. «Жители»: по двое в ряд голова с носом, профессия, усталость штрихованной полосой, красная решётка
  у запертого или сидящего в лодке, красный крест у больничного; колесо прокручивает. В выживании только слова, в
  творческом числа на осях, у полос и проценты усталости; подсказки при наведении называют причину и состояние.
  Новая страница рисуется заново, доска остаётся. Для тестов `freezeAt`, `skipAnimation`, `flip`;
  `TabletTest` снимает `fairtrade_tablet_drawing`, `fairtrade_tablet_affairs` и `fairtrade_tablet_villagers` в выживании
  и те же с `_creative`.
- Удар по жителю (`rallies.hit_points`, 1; 0 выключает): `Union.hit` раз в секунду в `Union.tick` жителя смотрит, кто его
  ударил (`getLastHurtByPlayer`, жители помнят это около 5 секунд), и записывает обиду этому игроку раз в день за жителя
  (несохраняемое вложение `HITS`, как `PRISONER_TRADES`). Причина `Cause.HIT`, для требований митинга это
  `Reason.KILLING`: исправить нельзя, только откуп; текст требования стал «ответить за избитых и убитых жителей». Без
  событий загрузчика: в 1.21.1 те же поля читает `LivingEntityAccessor`.
- Разрушенный дом (`rallies.homes`, `rallies.home_points` 2): `GameEvents.broken` (Fabric `PlayerBlockBreakEvents.AFTER`,
  NeoForge `BreakBlockEvent` на самом низком приоритете, то есть ещё до разрушения) зовёт `Union.onBlockBroken`. Кровать
  (любая половина, дом по голове кровати) или блок рабочего места: житель в 48 блоках, у которого память `HOME` или
  `JOB_SITE` указывает туда (она ещё на месте и после разрушения), и у него есть колокол. Раз в день за жителя
  (несохраняемое вложение `homes_wrecked`). Причина и требование `HOMES`, запись журнала `Kind.HOMES` («Разрушил дом
  библиотекаря»), значок кровати. Обида помнит, чей дом (`Grievance.wrecked`: житель и кровать или станция, до 16,
  сохраняется как `wrecked`); требование выполнено, когда у каждого из них снова есть кровать (или станция), которая
  на месте (`Union.housed`: память и POI в этой точке); житель вне загрузки не засчитывается, погибший уходит из
  списка. Пресеты: мягко 1, строго 3. Тесты: `UnionMathTest.aHomeWreckedIsRememberedTillPutRight`,
  `RallyTest.homesWrecked`.
- Журнал (`UnionJournal`, в `UnionState.journal` по игрокам, сохраняется как `journal` с `format`, старые сохранения без
  него грузятся): записи за последние 14 игровых дней, не больше 64 на игрока (старые уходят первыми). Запись: день и
  тик дня, вид (`Kind`: шесть проступков по причинам; спад; митинг начался, требования выполнены, освободили сами,
  откуп, игнор; обещание сдержано или нарушено; петиция вручена, подписана, отклонена; бойкот начался, кончился;
  прощение), кого касается (id профессии, `child` или пусто), количество, изменение очков и очки после. Одно и то же
  подряд в один день (вид и житель) склеивается: количество и изменение складываются. Пишет `UnionMath` в тех же
  переходах, что меняют обиду: `offend` (и `PROMISE_BROKEN`), `newDay` (спад по дню на каждый тихий день в окне,
  конец бойкота с прощением половины), `end` по исходу (вызов оператором не пишется; игнор, начавший бойкот, ещё и
  `BOYCOTT_STARTED`), `forgive` (`FORGIVEN` или `BOYCOTT_ENDED`), `handPetition`, `sign`, `refuse`, новый `start`. Старые
  подписи без тика остались (тик 0). `Union` передаёт тик дня и профессию (`Union.tick`, `Union.who`).
- Подробный режим планшета: меловая кнопка «Подробнее» под страницей (и «Назад» там же в подробном) растит доску почти
  на весь экран (до 560 на 340, за 0,3 с с замедлением, без повторного въезда) и рисует новую страницу мелом так же.
  Журнал приходит отдельным пакетом по нажатию: клиент шлёт `UnionJournalRequestPayload(bell)` (колокол есть теперь в
  `UnionTabletPayload`), сервер (`UnionTablet.sendJournal`, колокол не дальше 128 блоков) отвечает
  `UnionJournalPayload`: цифры записей и их строки, уже написанные (`JournalWords`: ключ по виду, житель в нужной форме,
  «с запертым библиотекарем» и «ударил библиотекаря»; у профессий vanilla обе формы в lang, у чужих модов имя профессии
  в скобках). Страница (`TabletDetail`): график «Отношение деревни» (`AttitudeChart`: отношение = порог митинга минус
  очки, ниже хуже; по оси X 14 дней с засечками; каждая запись точка, соединённая с предыдущей, отрезок вниз красным,
  вверх зелёным, ровно белым; линия от начала окна до сейчас), внизу красным пунктиром ропот и митинг, справа от
  последней точки стрелка тренда со словом (сравнение с тем, что было 3 дня назад). Наведение на точку: меловой пузырь
  с хвостиком (место считает `AttitudeChart.bubble`, доска под ним стирается) с тем, что было, и очками: в выживании
  палочки по пять с перечёркиванием (`ChalkTally`, минус красным), в творческом число; ось Y в выживании только с
  засечками, в творческом с цифрами (`AttitudeChart.ticks`). Под графиком журнал по дням, новые сверху
  (`JournalPage`), значок вида цветом изменения, прокрутка колесом; клик по строке (или по точке) обводит точку и
  показывает её пузырь. Метки и картинки мела вынесены в `ChalkSketch` и `ChalkPictures`. JUnit: `JournalTest`,
  `UnionMathTest` (запись, спад, исходы, кодек), `LangFilesTest` (у каждого вида строка). `TabletTest` бьёт
  библиотекаря (очко, второй удар в тот же день не считается, запись в журнале) и снимает `fairtrade_tablet_detail` и
  `fairtrade_tablet_bubble` (пузырь у удара) в выживании и с `_creative`.
- Видно: страница деревни в гроссбухе (`VillageInfo.union`, `Union.report`, там же строка о петиции, о сборе
  благодарности, о лучшем партнёре и перерыве), строка в `/fairtrade inspect` («бастует» / «деревня ропщет» /
  «собралась поблагодарить»), «Бастует» на доске (`MarketListing.striking`) и в Jade.
- `/fairtrade rally [<колокол>] [start <игрок> | petition <игрок> | thanks <игрок> | stop | forgive <игрок>]` для
  операторов (`petition`: митинг на завтра и петиция сразу в руки; `thanks`: сбор благодарности сразу, без условий и
  вне рабочих часов через `DEMOS`; `stop` распускает и его); без координат берётся
  ближайший колокол (POI `meeting`, 32 блока). `Union.report` объясняет, почему митинга нет: ждёт рабочих часов или
  виновника, перерыв после митинга, сколько игноров до бойкота, у колокола не осталось жителей (тогда профсоюз
  замирает: он обновляется только тиками своих жителей). `rally demo [force]` (`RallyDemo`): площадка 19×19 с
  колоколом в 6 блоках к северу от игрока, клетки со взрослым и ребёнком, 7 взрослых с заданными картинками
  (несохраняемое вложение `fairtrade:placard_picture`), 3 ребёнка; `Union.startDemo` даёт по очку каждой обиды и
  запускает митинг, который `DEMOS` (не сохраняется) держит и вне рабочих часов, до `stop` или конца дня.
- Пульт отладки `/fairtrade debug` (`DebugCommands`, экран `DebugPanelScreen`, пакет `DebugPanelPayload`). Кнопки
  шлют `debug run <команда>`: команда выполняется с `CommandSource`, который копирует её ответы, а следом в очередь
  ставится `debug panel refresh`, который отдаёт ответ пульту. В 26.x команда, вызванная из команды, встаёт в очередь
  и выполняется после неё, а не сразу. По той же причине `time` считает новое время сам, а не читает его после
  `time add`. Время двигается обычным `time add`, и всё, что живёт по часам (спад обид, начало митинга, усталость),
  видит пропуск как сон игроков. Особые заказы считают рабочие тики, поэтому их доделывает `order finish`
  (`Orders.finishNow`). `union points|threshold|ignored|boycott|golem|reset` правят состояние напрямую
  (`Union.debugOffend`, `debugEscalate`, `debugReset`). Сценарии `scene ...` делают настоящее действие с ближайшим
  жителем, а профсоюз засчитывает его своим обычным путём. Исключение: клетка и лодка сразу засчитываются как
  торговля с запертым. Тест `DebugPanelTest`.
- Назначенный митинг отменяется за ночь, только если обида спала до нуля, а не ниже порога. Иначе обида ровно на
  пороге за первую ночь падала на очко, и обещанный «завтра» митинг тихо пропадал.
- Тест `RallyTest`: обиды и их спад, митинг на завтра, пикет у клетки с табличками (скриншоты всех картинок спереди
  и сбоку), отказ всем, выпустили
  пленника — конец и gossip, убийство и откуп у колокола, три игнора — бойкот только виновнику, переработка — владельцу
  колокола; ребёнок бегает вокруг пикета с флажком (скриншот), родился в клетке — `birth_points` один раз, свободного
  посадили в клетку — `child_points`, митинг за детей пикетирует детскую клетку и кончается, когда их выпустили.
  Петиция: житель вручает её сам; командой, подпись мышкой на листе (вызовы `mouseClicked/mouseDragged` экрана),
  скриншоты листа, подписанного и отклонённого; выпустили пленника — `KEPT`; подписал и снова торговал с пленником —
  митинг сразу, откуп вдвое; отказ кнопками «Отказаться», «Да».

- После проверки 0.3.0 (AUDIT.md, раздел 0.3.0):
  - обида помнит пленников, с которыми торговал игрок (`Grievance.prisoners`, до 16, сохраняется); требования его
    митинга, пикет, строки петиции и снятие бойкота смотрят только их (каждого по UUID, где бы ни стоял); пленник вне
    загрузки считается не выпущенным; погибший или превращённый уходит из списка (`UnionMath.released`); обида без
    списка (из 0.2.x) смотрит всю деревню;
  - требования идущего митинга: то, за что его планировали, плюс сделанное виновником после (`UnionMath.demandsNow`):
    убийство во время митинга не прощается вместе с выпущенным пленником;
  - не начавшийся митинг снимается через `UnionMath.STALE_DAYS` дней после своего дня (виновник не приходил), не
    считаясь проигнорированным; бойкоты проверяются и при запланированном митинге;
  - выпущенный пленник погиб или побеги выключены посреди побега: побег сбрасывается, митинг идёт по требованиям;
    пикетчики ломают только мягкий блок, даже если выбрали его раньше;
  - пакеты от клиента не поднимают чанки: законы проверяют расстояние до колокола первым, петиция и журнал смотрят
    только загруженный колокол (`Union.atLoaded`), журнал не чаще раза в секунду;
  - пикетчик, которому нет пути к месту в кольце (ванильная память `CANT_REACH_WALK_TARGET_SINCE` старше 2 с),
    остаётся, где дошёл; выбирая место, он эту память стирает, иначе старая отметка (не дошёл до лавки или кровати)
    останавливала бы его на месте на весь митинг; место не меняется, пока пленник сдвинулся меньше чем на 2 блока;
  - `/fairtrade debug perf`: разделы `crafting` и `union`.

### Повторное лечение (0.6.0)

- `MobConversionMixin` перехватывает результат внутреннего `Mob.convertTo` ровно один раз. В 1.21.1 сигнатуру
  меняет `port.java.replace`. Сервер переносит `fairtrade:cures` между жителем и зомби-жителем. `Cures` хранит
  постоянный идентификатор жителя и по каждому лекарю день конца срока и признак повтора. UUID лекаря берётся из
  `ZombieVillager.conversionStarter`, даже если игрок уже вышел. У старых жителей история начинается с первого лечения
  после обновления. Срок считается по `Days.today`, в день окончания снова действуют обычные цены.
- `pricing.repeat_cure_days` задаёт окно повтора и длительность штрафа. При повторе `VanillaDiscounts` исключает из
  расчёта положительные сплетни лечения, сохраняя их на жителе. `TradeController` и `Orders` прибавляют долю
  `pricing.repeat_cure_markup` от базы до порога цены. Положительное поле `cured` в разборе означает наценку.
  Лекарь, хоть раз повторивший лечение, навсегда попадает в `greedy` истории жителя (необязательное поле, у старых
  записей пусто): из его малых положительных сплетен для цен считается не больше `pricing.repeat_cure_gratitude` (25,
  одно лечение), остальное `VanillaDiscounts.stacked` вычитает так же, без правки сплетен (`counted()` для заказов).
- Сразу после лечения у жителя ещё нет встречи в памяти. Для обиды ищем ближайший колокол в `laws.bell_search_radius`.
  `UnionState` формата 3 читает старые очки как обычные и начинает с пустого списка временных обид. В `Grievance.cures`
  отдельная запись на жителя с `rallies.repeat_cure_points` очками и днём окончания. Повтор обновляет её.
  Ежедневное прощение касается обычных очков, журнал и график видят общую сумму. Само лечение не создаёт требования митинга.
- `CureTest` проверяет превращения, загрузку зомби из сохранения, цены, другого игрока, продление и истечение срока.

### Привязанность жителя (0.5.0, шаги 1 и 2)

- Первый шаг 0.5.0 «Доверие деревни» (план целиком: `docs/design/0.5.0-trust.md`). У каждого жителя своё отношение к
  каждому игроку: вложение `fairtrade:affinity` на жителе, `Map<UUID, Bond>` (`AffinityMath.Bond`: `format`, очки от 0 до
  `affinity.cap`, день последнего прироста и сколько набрано в этот день). Старые сохранения читаются как «связей
  нет», миграция не нужна. Связь с нулём очков не хранится, игроков не больше 64 (уходит самая слабая). Умер житель
  или превратился (зомби, ведьма): привязанность пропадает вместе с ним. История лечения переносится отдельно.
- Чистая логика: `core/AffinityMath` (JUnit `AffinityMathTest`). Прирост: сделка `per_trade`, изумруд чаевых
  `per_tip`, выданный особый заказ `per_order`. Сделки и чаевые держит дневной потолок `daily_cap` (на жителя и
  игрока), заказ нет; общий потолок `cap`. Слова отношения (`Band`: stranger, known, friendly, friend, close) по
  порогам `friendly_at`, `friend_at`, `close_at`.
- Условия (`Affinity.conditions`): `MISTREATED`, прироста нет вообще, если житель заперт или в транспорте
  (`TraderState.CONFINED`, `IN_VEHICLE`), не отдохнувший (`Laws.level` не `RESTED`), перерабатывает
  (`Union.overworked`), его деревня бастует (`Union.striking`) или он нанят по договору. `OFF_SHOP` (нет лавки, не
  рабочее время, не на месте): прирост умножается на `off_shop_factor`. `DECENT`: полностью.
- Точки входа (`affinity/Affinity`): `TradeController.onTradeCompleted` (оценка берётся из открытой `TradeSession`,
  то есть та, с которой сделка открылась), `Tips.tip` после принятого изумруда, `Orders` после вручения заказа.
  Переход в следующее слово: звук согласия, сердечки и строка над хотбаром (`fairtrade.affinity.now.*`).
- Остывание (шаг 2): `AffinityMath.cooled(bond, today)`. После `cooling_after_days` дней без прироста связь теряет
  `cooling_per_day` в день. Считается при чтении (`Affinity.bond` всегда отдаёт остывшую связь), ничего не тикает и
  не сохраняется, пока нет нового прироста. В `Bond` для этого поля `last` (день, от которого считаются очки: день
  последнего прироста любого вида; `Bond.UNDATED`, если неизвестен, тогда связь не остывает) и `peak` (лучшее, что
  было). Пол остывания по `peak` (`AffinityMath.floor`): близкий друг остаётся другом (`friend_at`), друг приветливым
  (`friendly_at`), приветливый сохраняет половину `friendly_at`, «знает в лицо» остывает до нуля и связь удаляется.
  Связи, сохранённые до шага 2, читаются с `peak` = очкам и `last` = дню последнего прироста.
- Личная скидка (шаг 2): `Affinity.priceMultiplier` = 1 − `max_discount_percent` / 100 × очки / `cap`, один из
  множителей в `TradeController.wellbeingSession` рядом с `Tips.priceMultiplier`: внутри `min_multiplier` и
  `max_multiplier`, нижний предел цены (`PriceFloor`) действует после. Скидки нет при `MISTREATED`. Цена личная:
  сессия торговли строится на игрока. Игроку причину показывает значок над торговлей («По знакомству: -2.4%»):
  десятые доли процента едут в `TraderStatusPayload.calendar` с бита `BOND_SHIFT` (старый клиент читает только
  младшие биты). Клиенту без мода вместо значка строка над хотбаром (`fairtrade.affinity.price`).
- Из этих связей складывается доверие деревни (ниже).
- Jade: `Affinity.describe` кладёт в данные жителя слово, скидку (десятые доли процента, `Affinity.DISCOUNT`, строка
  дополняется «, цены -3%») и, только в творческом режиме, очки, и только для того
  игрока, который смотрит (`accessor.getPlayer()`: Jade запрашивает данные на каждого зрителя отдельно). Строка
  «Отношение к тебе: ...» в `JadeVillagerTooltip`, свой выключатель в настройках Jade (`fairtrade:villager_affinity`).
- `/fairtrade debug affinity [set <очки> | idle <дни>]`: связь ближайшего взрослого жителя с тобой, сколько набрано
  сегодня, в каких он сейчас условиях, скидка, лучшее значение и пол остывания. `idle` старит связь на столько дней
  (`Affinity.age`), чтобы проверить остывание без перемотки времени.
- Игровой тест `AffinityTest`: настоящая сделка, дневной потолок, чаевые, заказ сверх потолка, следующий день,
  житель в лодке, отдельная связь другого игрока, данные для Jade в выживании и творческом, выключатель; цена
  торговли с самой близкой связью и без неё, значок над торговлей, скидки нет у жителя в лодке, остывание и его пол.

### Доверие деревни (0.5.0, шаг 3)

- Одно мнение деревни о каждом игроке: вложение уровня `fairtrade:village_trusts` (позиция колокола в
  `TrustMath.Village`, как `fairtrade:unions` у профсоюза; данные тестовых сборок до dev4 с колокола, вложение
  `fairtrade:village_trust`, переезжают при первом обращении), `TrustMath.Village` (`format`, `seeded`, `adults`,
  `players`: строка UUID игрока в `Standing`, `gone_day`). `Standing`: имя, `deeds` (дела), `bonds`
  (сохранённое значение дружбы 0..100), `bonds_day`, `step` (ступень, которую игроку уже назвали), `last_visit_day`.
  Старые сохранения читаются как «деревня никого не знает». Чужой, о котором нечего помнить, не хранится; игроков
  не больше 128.
- Чистая логика: `core/TrustMath` (JUnit `TrustMathTest`). Число: `bond_weight × дружба + дела − grievance_weight ×
  обиды`. Дружба (`bonds`): среднее лучших связей игрока по `K` жителям, `K` = число взрослых жителей колокола в
  пределах `friends_min`..`friends_max`. Дела не выше `deeds_cap`, поэтому верхнюю ступень делами не купить.
  Обиды: текущие очки профсоюза против игрока (`UnionState.grievances`), они гаснут сами.
- Ступени (`TrustMath.Step`): OUTCAST, STRANGER, ACQUAINTANCE, REGULAR, ONE_OF_US, KEEPER по порогам `stranger_at`,
  `acquaintance_at`, `regular_at`, `one_of_us_at`, `keeper_at`. Ступень даётся на пороге, теряется только на
  `hysteresis` ниже. «Деревня не забывает лицо»: знакомый и выше, против которого нет обид и плохих дел, ниже
  знакомого не падает. Пока ступень ничего не открывает и не запрещает (изгой это только слово): права идут
  следующими шагами.
- Остывание: связи остывают на жителях (см. выше); дела (`TrustMath.faded`) идут к нулю на `deeds_cooling_per_day`
  за каждый день сверх `away_grace_days`, когда игрок не был в 128 блоках от колокола (`visited` при каждом пересчёте
  рядом). Считается при чтении.
- Колокол сломан или перенесён: память остаётся на месте. Житель, взявший другой колокол (`BellLink`), переносит её
  (`VillageTrust.carry`, до `Union.carry`, пока на старом месте ещё лежат постоянные покупатели профсоюза).
  `TrustMath.merge` складывает две памяти без суммирования: по каждому игроку лучшее из двух, но плохие дела
  побеждают хорошие. `forgetLostBells` (раз в 5 минут) отмечает `gone_day` там, где колокола больше нет, и через
  `rallies.lost_bell_days` дней удаляет.
- Все дни (остывание связей и дел, пересчёт дружбы) считает `calendar/Days`, свой счётчик мода из 0.4.3.
- `trust/VillageTrust`: связи лежат на жителях, а доверие в мире, поэтому значение дружбы пересчитывается из
  жителей в зоне видимости (`Union.villagersOf`) и сохраняется. Пересчёт (`refresh`): при любом изменении связи
  (`Affinity.save` зовёт `onBond`), при смерти или превращении жителя (`GameEvents.gone`, умерший не считается, а
  деревня сразу знает, что стала на одного меньше: `Village.lost`), раз в 10 секунд для игроков в 128 блоках от
  колокола (`tick` из `VillagerMixin`, так учитываются визит, обиды и остывание) и при чтении, если сегодня ещё не
  считали (`view`). Счёт взрослых может только расти, если у колокола (48 блоков) никого нет: часть деревни может
  быть не загружена, и короткий счёт не должен ронять ступень.
- Старт для старых миров: при первом обращении к колоколу каждый `Patron` профсоюза получает дела
  `min(patron_deeds_cap, сделки / patron_trades_per_deed)`.
- Что видит игрок: смена ступени (кивок ближайшего жителя, звук, строка над хотбаром `fairtrade.trust.up|down`, без
  слов жителей); Jade на колоколе (`JadeBellData` и `JadeBellTooltip`, свой выключатель `fairtrade:bell`): «Твоё
  положение: Свой» и полоска до следующей ступени, число только в творческом и только смотрящему; первая строка «Мои
  дела» в планшете профсоюза (`UnionTablet.standing`), у клиента без мода она же в чате.
- Страница «Деревни» в планшете (`UnionTabletPayload.Known`, `UnionTabletScreen.villagesPage`): третья короткая
  страница, кнопка листает «Мои дела» → «Жители» → «Деревни»; при выключенном доверии список пуст и страницы нет.
  Первой идёт деревня планшета (пересчитана сейчас), дальше все деревни со всех миров, где у игрока есть положение
  (`VillageTrust.known`), ближние первыми. Дальние не пересчитываются из жителей (чанки не грузятся): берётся
  сохранённое значение дружбы, дела остывают до сегодня, обиды читаются из памяти профсоюза. Пропавшие колокола
  (`gone_day`) не показываются. Числа доверия уходят клиенту только в творческом. Клиенту без мода строки в чат.
- `/fairtrade debug trust [deeds <число>]`: доверие, ступень и из чего оно сложено; `deeds` прибавляет или отнимает
  дела.
### Староста (0.5.0, шаг 4)

- `trust/Elders`: один староста на колокол, вложение уровня `fairtrade:elders` (позиция колокола в
  `ElderMath.Elder`: `format`, `id`, `name` (имя или ключ перевода профессии, пока житель не загружен), `since`,
  `seen`). Выбор `ElderMath.choose`: взрослые жители колокола с профессией (не безработный, не нитвит, не нанятый),
  самый высокий уровень, потом опыт, потом меньший UUID. Жители колокола раз в 5 секунд смотрят на старосту
  (`Elders.tick` из `VillagerMixin`, как `VillageTrust.tick`): виден и годен, день `seen` обновляется; загружен, но
  негоден (нанят, без работы, в другой деревне), или не виден `elder.absent_days` дней при других видимых, выбирается
  следующий. Смерть или превращение (`GameEvents.gone`) сбрасывает сразу. Новый староста: строка в чат игрокам в 48
  блоках от колокола. Колокол пропал: запись удаляется (`forgetLostBells`), жители выберут у нового.
- Видно: искорки `WAX_ON` над головой раз в 3 секунды (`elder.particles`), строка Jade «Староста деревни»
  (`Elders.JADE_ELDER`).
- Доска старосты (`trust/ElderSlate`, `ElderSlatePayload`, клиент `ElderSlateScreen`): присесть и нажать на старосту
  пустой рукой (`GameEvents.useEntity` после чаевых). Страница «Деревня»: кто хранит законы (в одиночке пусто),
  нехватка рынка (`Markets.viewAt`) и спрос (`Demand`) значками предметов. Страница «Ты»: ступень и полоска,
  друзья «N из K» (жители со связью от `friend_at`, K как в доверии), дела и обиды словами в выживании
  (`ElderSlate.deedsWord`, `grievanceWord`) и числами в творческом. Клиенту без мода строки в чат. Рамка и грифель
  доски вынесены из планшета в `client/union/ChalkBoard`.
- Тесты: JUnit `ElderMathTest`, игровой `ElderTest` (выбор, смерть, найм, Jade, друзья на доске, снимки двух страниц).

### Свидетели (0.5.0, шаг 7)

- `union/Witnesses`: только в момент проступка, без тиков. Жители колокола в `witness.radius` (16) от места, не
  спящие (кроме хозяина разорённой кровати), ближние первыми, не больше `max_checks` (6); первый с прямой видимостью
  на игрока (`hasLineOfSight`) свидетель. Свидетель смотрит на игрока, `VILLAGER_NO`, сердитая частица, его связь
  падает на `bond_loss` (10), игроку строка «Это видел: ...».
- Разорённый дом (`Union.onBlockBroken`) без свидетеля не засчитывается совсем. Убийство (`Union.gone`) замечают
  всегда: со свидетелем полные очки, без него доля `unseen_kill_share` (0.5), не меньше 1 (`Witnesses.killingPoints`).
  Удары и торговля с узником как раньше (свидетель сам пострадавший).
- Тесты: JUnit `WitnessesTest`, игровой `WitnessTest` (стена закрывает вид: дом не засчитан; стену убрали: засчитан;
  убийство без свидетеля: половина).

### Изгой и искупление (0.5.0, шаг 8)

- Изгой: ступень OUTCAST по доверию (ниже `trust.stranger_at`). `trust/Outcasts`: жители не торгуют
  (`Outcasts.refuses` в `TradeController`, `outcast.refuse_trade`), не берут чаевых (`Tips`), связь не растёт
  (`Affinity.gain`). Отворачиваются: `VILLAGER_NO`, дым.
- Искупление (`TrustMath.Penance` в `Village.penances`): при первом обращении до трёх товаров из нехватки рынка
  деревни, всего `outcast.penance_goods` (24), изумруды, если нехватки нет; при новом падении во время шрама в
  `repeat_factor` раз больше. Присесть и нажать на старосту с товаром в руке (`ElderSlate.onUseEntity`): берёт сколько
  нужно, на склад рынка (`Markets.deliver`), без оплаты. Список на странице «Ты» доски старосты.
- Приняли обратно: дела не ниже 0, обиды прощены (`Union.forgive`), ступень Чужой, шрам `Village.scars` на
  `scar_days` (20): цены x`scar_price` (1.5) без скидок дружбы и чаевых (`TradeController`), рост связи как вне лавки
  (`off_shop_factor`), ступень не выше `scar_step_cap` (Постоянный).
- Тесты: JUnit в `TrustMathTest` (список, выдача, шрам, слияние), игровой `OutcastTest`.

### Приветствия (0.5.1)

- `trust/Greetings`, из `VillagerMixin` каждый тик жителя. Раз в секунду (со сдвигом по id) свободный взрослый
  житель (не спит, не торгует, не едет, не паникует, не в рейде, не на митинге) ищет игрока ближе
  `greetings.radius` (6), которого видит и которого не приветствовал последние `greetings.cooldown_minutes` (20).
- Жест выбирает `core/GreetingMath.choose` по ступени деревни (`VillageTrust.view`) и дружбе этого жителя
  (`Affinity.band` не ниже FRIEND): изгою COLD (качает головой, `VILLAGER_NO`, отворачивается), со ступени
  `greetings.bow_from` (Свой) BOW, со ступени `greetings.nod_from` (Постоянный) или другу NOD, остальным ничего.
  Чужому по ступени никогда.
- Жест длится `Gesture.ticks()`; голову ведёт `LookControl` по `GreetingMath.look` (на игрока, вниз перед собой,
  прочь). Житель останавливается (`WALK_TARGET` стёрт), мозг потом сам отправляет его дальше.
- Звук слышат все, частицы только приветствованный игрок. Кто когда приветствован и текущий жест в памяти
  (`WeakHashMap` по жителю), в сохранения не пишутся: после перезапуска житель может поздороваться ещё раз.
- Тесты: JUnit `GreetingMathTest`, игровой `GreetingsTest` (Чужак, Постоянный, повтор, Свой, изгой, выключено).

### Праздники (0.6.0)

- Праздник описан файлом датапака `data/<ns>/fairtrade/holidays/<имя>.json` (`holiday/Holiday`, грузит
  `holiday/HolidayManager`, слушатель перезагрузки на всех трёх загрузчиках): `name` (ключ перевода), `from` и `to`
  ("12-20", "01-07"; `to` раньше `from` значит через Новый год), `discount` (0.1), `greetings` (сколько строк
  `<name>.greeting.N`), `fireworks`, `colors` ("#RRGGBB"). Мод несёт `fairtrade:new_year` (20.12 по 7.01, 10%, 8 строк).
- Дата настоящая, с часов сервера (`MonthDay.now()`, раз в секунду), не календарь деревни. `holiday/Holidays.active`:
  первый по id файл, чьи дни содержат дату (`core/HolidayMath`); `holidays.always` включает первый при любой дате;
  `holidays.enabled` выключает всё. `/fairtrade debug holiday date 12-24` подменяет дату (в памяти), `clear`
  возвращает, `noon` звонит в ближайший колокол сейчас, `lineup` ставит в 6 блоках перед игроком ряд жителей без ИИ
  (все профессии, все типы деревень, двое детей, тег `fairtrade_lineup`), чтобы осмотреть колпаки. Игровые тесты Fabric стартуют с
  `-Dfairtrade.holidayDate=06-15` (fabric.gradle): иначе в декабре праздник менял бы цены во всех тестах.
- Скидка: множитель `Holidays.priceMultiplier()` в `TradeController.wellbeingMultiplier` у каждого жителя (с законами
  и без), дальше общие пределы и порог цены. Значок над торговлей: бит `TraderStatusPayload.HOLIDAY` (8), строка
  «Праздник»; осмотр: строка `fairtrade.inspect.holiday`; Jade берёт тот же множитель.
- Поздравления: в `Greetings.choose` в праздник `GreetingMath.chooseOnHoliday` (изгою COLD, со ступени поклона BOW,
  остальным, и Чужаку, NOD); слова из строк праздника, с искрами фейерверка. Без слов только жест, как обычно.
- Полдень: `Holidays.tick` из `VillagerMixin`, раз в секунду; в час после 6000 тиков, если рядом с колоколом (48) есть
  игрок и сегодня (`Days.today`) ещё не звонили: звук колокола, строка над хотбаром, до 4 ракет в 4 блоках от колокола
  там, где над точкой нет преград (карта высот MOTION_BLOCKING; под крышей ракета взорвалась бы над головами). День
  хранится на колоколе, attachment `fairtrade:holiday_noon` (`format`, `day`), `Holidays.init()` в `FairTrade.init`.
- Вход игрока в праздник: строка в чат (`holidays.announce`), и, если подарок этого праздника ещё не получен, строка о
  нём.
- Подарки (`holiday/HolidayGifts`, `holidays.gifts`): поле `gifts` файла праздника, таблица добычи на ступень доверия
  (`acquaintance`, `regular`, `one_of_us`, `keeper`; ступень без своей берёт ближайшую ниже, `HolidayMath.gift`, изгою
  никогда). Вручается при тёплом праздничном приветствии (`Greetings.tick` после `start`): старейшиной, а в деревне без
  него любым жителем (`HolidayGifts.hands`); значит, с выключенными приветствиями подарков нет. Раз за праздник на
  игрока в каждой деревне: attachment `fairtrade:holiday_gifts` на верхнем мире (`format`, `villages`:
  `<UUID>@<мир>@<колокол long>` → `<id файла>@<год начала>`, `Window.season`; через Новый год один сезон; при записи
  прошлые сезоны выбрасываются; старое поле `players` из dev-сборок не читается), в следующем году снова. При входе
  строка про подарок, только если деревня из `VillageTrust.known` ещё не дарила (`HolidayGifts.waiting`). Свёрток как у `ThanksGift`: ванильный зелёный
  мешочек (`DYED_BUNDLE.green()`, в 1.21.1 `BUNDLE`), в `CUSTOM_DATA` таблица и seed; ПКМ (`GameEvents.useItem`)
  разворачивает: таблица бросается с этим seed (`LootContextParamSets.GIFT`), вещи в инвентарь. Работает без предметов
  мода. Таблицы Нового года лежат по версиям (`versions/<mc>/src/main/resources/data/fairtrade/loot_table/holiday/`):
  26.3 пишет модификаторы как `"modifier"`, 26.2 и 1.21.1 как `"functions"`, а чужое поле молча пропускается.
  `/fairtrade debug holiday gift_reset` забывает, кто получил. Тест `HolidayGiftTest`, JUnit `HolidayMathTest`.
- Ярмарка (`holiday/HolidayFair`, `holidays.fair`, `fair_traders`, `fair_from`, `fair_until`): поле `fair` файла
  праздника, список предложений (`item` и `count` или `loot`, таблица добычи для особой вещи вроде книги «Починка»;
  `price` в изумрудах, `uses` за ярмарку). Раз в день в часы ярмарки житель (тик из `VillagerMixin`, как полдень)
  открывает ярмарку своего колокола, если рядом игрок: день хранится на колоколе, attachment `fairtrade:holiday_fair`
  (`Holidays.Rung`). Приходят ванильные странствующие торговцы с тегом `fairtrade_fair`, без имени, с обычным набором
  странствующего торговца, где последний товар заменён редким предложением ярмарки (у двоих разные), без лам; `setWanderTarget` к колоколу, `setDespawnDelay` до
  часа ухода, так что уходят сами и после перезапуска. На голове колпак праздника (`HolidayFair.hat`, настоящий
  предмет в слоте головы, не выпадает; без предметов мода колпака нет). Обычных странствующих торговцев не трогает; пересчёт цен
  (`pricing.affect_wandering_trader`) ярмарочных пропускает. Таблица «Починки» по версиям, как у подарков.
  Тест `HolidayFairTest`.
- Товары праздника у странствующих торговцев (`holiday/HolidayWares`): поле `wares` файла праздника (`chance`,
  `count`, `offers` в том же виде, что у ярмарки). `WanderingTraderMixin` в конце `updateTrades` (1.21.1 без уровня в
  аргументах, правило порта): в праздник с шансом `chance` торговец кладёт до `count` разных предложений в начало
  списка. Ярмарочные тоже (их последний товар потом заменяет ярмарка). У Нового года это игрушки для ёлки.
  Тест `HolidayFairTest` (каждое предложение даёт сделку, из 40 торговцев часть с товарами праздника, они первые).
- Гирлянды (`holiday/HolidayGarlands`, `holidays.garlands`, у клиента `client.holiday_garlands`): поле `garland` файла
  праздника, предмет, которым гирлянда нарисована (`fairtrade:garland`, во вкладках его нет). В мире ничего не
  ставится. Житель с лавкой (тир 1 и выше, кэш `ShopRegistry`) раз в 2 с сообщает место (`at`). Есть вывеска лавки
  (ближайшая в `shops.sign_radius`, связанная с этим рабочим блоком) на стене: вдоль фасада (`face` по FACING вывески,
  база = блок стены за ней или сама вывеска в стене над дверью), по `holidays.garland_reach` блоков влево и вправо,
  пока у блока стены целая грань (`isFaceSturdy`) и перед ним пусто (обрыв у угла, окна, двери). Клиент рисует по куску
  на блок в половину размера, чуть перед гранью, у верха ряда вывески; вывеску в стене не закрывает. Иначе под крышей,
  если она в 2-5 блоках над рабочим блоком, вдоль x или z по месту блока, а если концы ушли бы в стену, поперёк или
  вокруг; без крыши вокруг верха рабочего блока. Не сообщал 200
  тиков, гирлянды нет. `serverTick` раз в 2 с шлёт игроку `GarlandsPayload` (до 64 мест в 64 блоках), только если у него
  что-то изменилось. Клиент: `Garlands.pieces` считает, где рисовать, `GarlandDrawing` рисует (26.x из `submitLevel`,
  у 1.21.1 свой, из `renderLevel`). Огоньки мигают анимацией текстуры, на 26.x светятся в темноте
  (`light_emission`). Тесты `HandAndHolidayModelsTest`, `HolidayFairTest`.
- Под колпаком убирается только то, что торчало бы из-под него: шляпа или капюшон на макушке. Текстуры типа и
  профессии взрослого жителя подменяются копией (`HolidayHats.festive`, `VillagerProfessionLayerMixin` на
  `renderColoredCutoutModel`; 26.x и 1.21.1 каждая свой). Что стереть, решает `core/HatTrim` (без Minecraft, JUnit
  `HatTrimTest`): на голове (коробка 0,0) и на шляпе (32,0) каждый кусок, пиксели которого касаются друг друга по макушке
  и бокам, взвешивается отдельно; закрывает больше половины макушки коробки, уходит целиком со всем, что с него свисает
  (шляпа фермера, рыбака, библиотекаря, капюшон лучника, пастуха, пустыни, болот, наушники снега). Уходит и кусок другой
  коробки, лежащий на месте ушедшего (бахрома повязки пустыни), и поля (30,47). Остальное остаётся: маска бронника,
  повязки мясника и саванны, очки, монокль, повязка оружейника, воротник священника, шарф тайги.
  Копия делается один раз на текстуру (`DynamicTexture` под `fairtrade:holiday/...`, для HD-текстур в масштабе) и
  отпускается со следующим `HolidayPayload`; нечего стирать, остаётся сама текстура. Кто в колпаке: `HolidayHats.wears`
  (тот же выбор, что `onHead`); 26.x: флаг в `VillagerRenderState` (`HolidayHatState`, ставит `VillagerRendererMixin`).
- Ребёнок 26.x (своя раскладка текстуры) копий не получает: `VillagerModelMixin` в конце `setupAnim` прячет его части
  `hat` и `hat_rim` (`HolidayHats.showOwnHat`), каждый раз, одна модель рисует всех. В 1.21.1 у ребёнка модель и
  текстуры взрослого. Без праздника или с `client.holiday_hats` выключенным всё как в ванили.
- Тесты: JUnit `HolidayMathTest`, `GreetingMathTest`; игровой `HolidayTest` (даты, 10%, Чужак получает кивок,
  ракеты в полдень, раз в день, под крышей нет, выключено; ряд жителей: фермер, рыбак, пастух, бронник, библиотекарь,
  лучник, оружейник, картограф, жители болот, пустыни, снежный и снежный ребёнок; копии по точкам: верх шляпы и
  капюшоны стёрты, очки библиотекаря и монокль картографа на месте, маска бронника и повязка мясника на месте, оружейник не тронут,
  бахрома и полоса пустыни, наушники снега, капюшон болот стёрты, воротник священника и шарф тайги на месте;
  у ребёнка шляпа спрятана, с выключенными колпаками всё видно; снимки `fairtrade_holiday_hats_row` и
  `fairtrade_holiday_hats_off`).
- Снежные приветствия: `snowy_greetings` в файле праздника, `Holiday.greetingLines(snowy, random)` берёт их только для
  жителей типа SNOW и TAIGA (`Greetings.snowy`), с долей по числу строк.
- Ёлки (`content/FirBlock`, четыре блока `small_fir`, `fir`, `big_fir`, `huge_fir` высотой 1, 2, 4 и 8, свойство
  `part` 0..7 как у двери; ломается любая часть, уходит вся). Огромную ломает только творческий режим (прочность -1,
  поэтому её не двигает и поршень), таблицы добычи у неё нет: она деревенская. Блок-сущности нет: игрушки это ванильные `ItemDisplay` вокруг ёлки с тегами
  `fairtrade_ornament_<foot.asLong>_<место>` (`content/Ornaments`: места кольцами по конусу и звезда сверху, `hang`,
  `takeOff`, `takeAll`). Так их видят все клиенты без своего рендера. В NeoForge сеттеры дисплея закрыты, поэтому
  `VersionBridge.dressOrnament` в каждой версии читает его из данных сохранения. Игрушки неподвижны (`billboard`
  fixed): шары и леденец своими объёмными моделями `item/ornament_*_hung` (26.x через `ITEM_MODEL`, 1.21.1 через
  `custom_model_data` 73102 и `overrides` в своих `models/item/ornament_*.json`), повёрнуты лицом от ствола; звезда
  это два дисплея крест-накрест. Свет: свойство `light` 0..15 у всех блоков ёлки (`lightLevel` берёт его),
  `FirBlock.light` ставит `holidays.fir_light`, пока на ёлке огоньки или звезда (`Ornaments.lightUp` после `hang` и
  `takeOff`; новое значение настройки доходит до ёлки со следующей игрушкой). Игрушки падают в
  `affectNeighborsAfterRemoval` (1.21.1: правило порта на `onRemove`). Экран: ПКМ (или Shift+ПКМ пустой рукой) шлёт
  S2C `FirPayload` (что где висит), `client/winter/FirScreen` шлёт C2S `FirHangPayload`, сервер (`content/Firs.hang`)
  проверяет 8 блоков, место (`Ornaments.fits`), игрушку в инвентаре (в творческом любая) и отвечает ёлкой заново.
  Добыча ёлки только с нижней части (таблицы своей версии: в 26.3 `condition`, раньше `conditions`).
- Деревенская ёлка (`holiday/VillageFir`): в праздник с `village_fir` (Новый год) богатая деревня (структура из тега
  `fairtrade:rich_villages`, `getStructureWithPieceAt` у колокола) ставит огромную ёлку. Проверяет житель у колокола из
  `VillagerMixin` раз в 100 тиков, если рядом есть игрок. Место (`place`): ближайшее к колоколу в
  `holidays.village_fir_radius` (12) на ровной твёрдой земле (не тропа, не пашня), с запасом 5 x 5 x 9 из воздуха или
  заменяемых блоков, без жидкостей, блок-сущностей и существ, перепад высоты до 4. Не нашлось: пробует снова на
  следующий игровой день. Ставит сразу наряженной (`putUp`: звезда, огоньки на чётных кольцах, мишура на нечётных,
  шары через место). Это игрушки деревни: тег `fairtrade_ornament_village`, их не снять (`Ornaments.locked`,
  `takeOff` даёт null, на экране подсказка и в `FirPayload` флаг `VILLAGE` 0x40) и не выпадают (`takeAll` их
  выбрасывает молча). Игрок может довесить свои на пустые места. Вложение колокола `holiday_fir` (`Stand`: где стоит,
  сезон `<праздник>@<год>`, день последней попытки): после праздника или со сменой сезона ёлку убирает `takeDown`
  (снимает нижнюю часть, остальное и игрушки игрока уходят как при поломке), на следующий Новый год она встаёт снова.
  Настройки `holidays.village_fir`, `holidays.village_fir_radius`.
- Места на ёлке по номеру: 0 звезда, дальше кольца мест по одной игрушке снизу вверх, после них место огоньков у
  каждого кольца (`spots(h).size() + кольцо`), затем место мишуры у каждого кольца (`spots + колец + кольцо`;
  `Ornaments.garlandKind`, `places`). Огоньки идут выше, к следующему кольцу (`LIGHTS_UP`), мишура ниже и чуть дальше
  от ствола (`TINSEL_UP`), провисают одинаково. Места мишуры добавлены в конец: старые номера целы, а мишура,
  повешенная до этого на место огоньков, так и висит и снимается. На экране с гирляндой в руке сначала ищется её
  кольцо (`FirScreen.ringUnder`, пустое место другой гирлянды не подсвечивается). Гирлянды (`Kind.LIGHTS` огоньки, `Kind.TINSEL` мишура, `garland()`) это 8 нитей вокруг яруса: `ItemDisplay`
  с предметом гирлянды и моделью нити (`item/fir_lights_strand`, `item/tinsel_strand`; 26.x через `ITEM_MODEL`,
  1.21.1 через `custom_model_data` 73101 и `overrides` в своих `models/item/fir_lights.json`, `tinsel.json`),
  повёрнутых и растянутых между точками кольца (`VersionBridge.dressStrand`, без поворота к глазу, огоньки
  светятся). Все нити гирлянды с тегом её места; `hung` и `takeAll` считают гирлянду один раз.
- Модель ели (`tools/FirModels.java`, текстура `block/fir.png` 64×64 с вырезанной хвоей): ярусы по 8 плоских веток и 8
  покороче между ними, ветки свисают на 30° (поворот по двум осям, `"rotation": {"x","y","origin"}`), под ними тёмная
  плотная сердцевина, ствол, горшок или крестовина. Контур кроны (`reach`, `bottom`, `top`) тот же, что в
  `Ornaments`: игрушки висят на кончиках веток. Поменял один, поменяй и другой. Высокая модель делится на блоки по
  высоте крепления ветки (`block`: каждая часть в окне -16..32 своего блока, модели `name`, `name_upper`, `name_<k>`).
  Длинная ветка не влезает в окно лёжа, поэтому строится «стоя» (`Part.standing`): плоская коробка вдоль y, повёрнутая
  на 90° плюс провис, верх это её северная грань. 26.x сам кладёт её в слой вырезки по прозрачности текстуры, 1.21.1 нужно сказать:
  Fabric `BlockRenderLayerMap`, NeoForge `ItemBlockRenderTypes.setRenderLayer` в `FMLClientSetupEvent`. Там же модели
  висящих игрушек (`ornaments()`: шар из пяти слоёв-восьмиугольников с бликом, колпачком и петлёй, полосатый леденец)
  и их цвета в палитре `block/garland.png`.
- Наряжание в 3D (`FirScreen`, `FirView`): камера летит от глаз и встаёт перед ёлкой (`FirView.camera` из
  `FirCameraMixin`: после `Camera.alignWithEntity`, в 1.21.1 правило порта на `setup`), смотрит в её середину;
  перетаскивание мышью обходит ёлку, колёсико приближает, у стены камера останавливается (луч от ёлки). Игрок стоит,
  его не видно; рука не рисуется (`FirHandMixin`), интерфейс спрятан (`TabletHudMixin`). Экран рисует места кольцами
  поверх мира: точку мира переводит в экран `FirView.project` по последнему положению камеры и полю зрения из
  настроек; места на дальней стороне ёлки не показываются (`FirView.facing`). Внизу полоса украшений: взять кликом
  или перетащить на место, ПКМ кладёт обратно.
- Носок (`content/StockingBlock`, на стене, `full`): помнит день мира, когда ему положен подарок
  (`StockingBlockEntity.readyDay`, сохраняется как `ready_day`; свой вариант под 1.21.1 в `versions/1.21.1`). Часы
  мира в днях (`getOverworldClockTime / 24000`), поэтому `/time add` и сон считаются. Случайный тик и ПКМ смотрят,
  не пришёл ли день (`settle`): `holidays.stocking_days` дней после последнего снятия; у носка без дня (только что
  повесили или из старого мира) он ставится при первой проверке. Модель ноги и ступни не пересекается (раньше их
  грани лежали в одной плоскости и мерцали). ПКМ катает таблицу
  `fairtrade:holiday/stocking` (своя на каждую версию). Игрушки также лежат в подарках старосты (`new_year/*.json`)
  и продаются у странствующих торговцев в праздник (`wares`).
- Тест: `WinterTest` (камера прилетает к ёлке, наряжание мышью в 3D, звезда светит, огоньки и мишура на одном ярусе, обход ёлки,
  снятие, камера возвращается, игрушки и гирлянды падают со сломанной ёлки, вид вблизи и ночью, носок даёт подарок,
  деревенская ёлка встаёт наряженной, её игрушки не снять, после праздника уходит и роняет только игрушку игрока;
  снимки `fairtrade_fir_*`, `fairtrade_stocking_*`). `RichVillageTest` проверяет, что богатую деревню узнают.

### Ремонт у мастеров (0.5.1)

- Пакет `repair`. `Repairs.onUseEntity` в `GameEvents.useEntity` сразу после заказов. Бронник, инструментальщик,
  оружейник (`Repairs.trade`: теги предметов `fairtrade:repair/armorer|toolsmith|weaponsmith`, медь с
  `required: false`). Присесть и нажать с поношенной вещью: проверки по порядку незерит (`RepairMath.material` по
  имени), не его ремесло, не поношена, уровень ниже `repair.min_level` (4), изгой (`Outcasts`), ступень ниже
  `repair.min_step`, нет лавки или взаперти или в лодке (`TraderInspector`), уже чинит или делает особый заказ.
- Первое нажатие называет цену и срок (`Quote` в памяти). С модом на клиенте (`canSend(RepairFormPayload)`) открывается
  бланк (`RepairFormScreen`, как у заказа, стадии и режимы из `OrderForm`), подпись шлёт `RepairAnswerPayload`
  (`HAND_OVER`), сервер проверяет подпись, расстояние (8 блоков), тот же житель и та же вещь в руке
  (`Repairs.handOver`). Без мода второе нажатие с той же вещью в течение `repair.confirm_seconds`. Дальше забирает
  вещь и изумруды (`Orders.takeEmeralds`, и в творческом), вещь в руке меняется на квитанцию (бумага,
  `custom_data.fairtrade_repair`: номер, житель, имена, id вещи, цена, часы, износ, стадия, подписи; модель квитанции
  заказа, после закрытия модель закрытого заказа).
- Цена `RepairMath.price`: износ × полная цена материала (`price_cheap` 3, `price_iron` 6, `price_diamond` 12) ×
  скидка дружбы × наценка шрама, вверх, не меньше 1. Срок `RepairMath.ticks`: износ × `max_hours` (6) рабочих часов
  по 1000 тиков, не меньше 200.
- `RepairState` (attachment `fairtrade:repair`, сохраняется, `format`, вещь через `ItemStack.CODEC`). `Repairs.tick`
  раз в секунду из `VillagerMixin`: +20 тиков, пока `Crafting.working`; тихий звук стола кузнеца; готово: частицы и
  сообщение хозяину в чат.
- Квитанция на мастера: готово, с модом бланк с подписью «Получил» (`RECEIVE`), без мода сразу; вещь без износа
  (чары, имя, стоимость в наковальне не трогаются), квитанция остаётся со штампом DONE. Не готово: сколько осталось и
  бланк с кнопкой «Отменить ремонт» (`CALL_OFF`); присесть: то же сразу. Отмена: вещь как была и изумруды назад,
  штамп CANCELLED. Закрытая квитанция для мастера просто бумага (торговля открывается). Квитанция в воздухе
  (`Repairs.onUseItem`): бланк, без мода строка над хотбаром. Мастер далеко: срок неизвестен. Квитанции до 0.5.1-dev7
  читаются (нет полей: стадия «в работе», картинки вещи нет). Мастер погиб (`GameEvents.gone`): вещь и изумруды на землю.
- Тесты (ремонт): JUnit `RepairMathTest`, игровой `RepairsTest` (цена, бланк и подпись, квитанция, работа у лавки, подпись
  «Получил», выдача с чарами и именем, штамп, незерит, чужое ремесло, уровень 3, отмена присев и кнопкой, кодек, гибель).

### Что даёт ступень (0.5.1)

- `trust/Perks`, конфиг `perks` (у каждого бонуса своя ступень). Ступень берётся по колоколу жителя
  (`Laws.bellOf`) или, для голема, по ближайшему к игроку колоколу (`Markets.nearestBell`, 64 блока). Изгою ничего.
- Особые заказы: `Orders.quote` умножает множитель цены на `Perks.orderPrice` (Постоянный, −10%: видно в строке
  наценки в разборе цены) и срок на `Perks.orderTime` (Свой, −25%). Цена и срок у каждого игрока свои.
- Голем: `Perks.tick` из `GameEvents.serverTick` раз в секунду для игроков в выживании. Монстры (`Enemy`, не крипер) в
  16 блоках, чья цель этот игрок; ближайший свободный голем в `golem_radius` (32): ближе 14 блоков `setTarget`, дальше
  идёт к монстру (дальше своей дальности слежения голем цель бросил бы).
- Подсказка: `Perks.onTradeStart` в `TradeController` после цены заказа. `tipFor`: ступень `tip_from` (Хранитель),
  пауза на пару игрок и житель (`tip_cooldown_minutes`). Ищет среди жителей того же колокола в `tip_radius` то же
  самое (предмет с компонентами, то же количество, тот же второй товар), что этот житель продаёт за изумруды, по
  базовой цене дешевле; самая большая разница одной строкой в чат.
- Тест: игровой `PerksTest` (Чужак ничего, Постоянный, Свой и голем с 24 блоков, Хранитель и повтор подсказки).
- Подсказка идёт репликой `SpeechLines.TIP` через `Speech.tellInChat`: всегда в чат (экран торговли открыт), словами
  или нейтральной строкой.

### Речь у каждого игрока своя (0.5.1)

- `Speech.immersive(ServerPlayer)`: выбор игрока (`Speech.CHOSEN`, из `VoicePayload`, клиент шлёт при входе и при
  смене), если `messages.players_choose_voice`; иначе `messages.speech_style`. `say` решает за каждого слушателя
  отдельно (звук один раз, если хоть кто-то без слов), `sayTo` за одного. Выбор не сохраняется на сервере: забывается
  при выходе (`GameEvents.playerLeft`), клиент шлёт заново.
- Клиент: `client.voice` и `client.ask_voice` (по умолчанию да: окно один раз после установки или обновления).
  `VoiceChoice.tick` ждёт, пока сервер примет `VoicePayload` (сервер без мода: ни окна, ни пакета), шлёт выбор или
  открывает `VoiceScreen`. Окно: два живых жителя (`InventoryScreen.extractEntityInInventoryFollowsMouse`, ассетов в
  моде нет), пузырь цветом `SpeechStyle.Look.SAY` и строка над нарисованным хотбаром; кнопки сохраняют настройки и шлют
  выбор. Настройки мода после «Готово» тоже шлют (`VoiceChoice.settingsSaved`). В игровых тестах и smoke окно не
  выскакивает сам (`-Dfairtrade.askVoice=false`).
- Реплики 0.5.1: семьи `SpeechLines.REPAIR_*` (ремонт, нейтральные строки `fairtrade.neutral.repair.*`),
  `GREET_BOW/NOD/COLD` (без нейтральной строки: без слов говорит жест), `TIP`.
- Тест: игровой `VoiceTest` (окно, скриншоты, «Словами» даёт пузырь отказа за незерит, запрет сервера, «Без слов»
  без пузыря; настройки возвращаются как у не выбравшего).

### Подарки старосте: чем зарабатывают дела (0.5.0)

- `trust/ElderGifts`: присесть и нажать на старосту с товаром из сегодняшних нужд рынка (`VillageMarket.needs`) в руке.
  Берётся ровно одна партия: сколько товара житель берёт за `gifts.parcel_trades` (1) сделок, не больше стопки. Партия
  идёт на склад (`Markets.deliver`) без оплаты, дела +`gifts.deeds_per_parcel` (1) через `VillageTrust.deed`. В день от
  игрока в деревне не больше `gifts.parcels_per_day` (3); с делами у потолка `trust.deeds_cap` не берёт. Меньше партии,
  лимит, потолок: предмет остаётся, строка над хотбаром. Не нужный товар: PASS (обычная игра). Изгой сдаёт искупление,
  а не подарки. Выключается `gifts.enabled`; без рынка не работает.
- Счёт по дням: `TrustMath.Village.gifts` (`Given{day, parcels}` по игроку, прошлые дни забываются, при переносе колокола
  берётся большее, не сумма). Поле необязательное, старые сохранения читаются как есть.
- Доска старосты: пока берёт, у каждой нужды стоит размер партии (`ElderSlatePayload.needs` несёт его числом в стопке)
  и сколько партий ещё примет (`gifts`, `NOT_TAKEN` / `FULL`).
- Это пока единственный источник дел в обычной игре (кроме старых сделок при обновлении). Без дел Хранитель (75) был
  недостижим: дружба даёт не больше 60.
- Тесты: JUnit в `TrustMathTest`, игровой `GiftTest`.

### Достижения 0.5.0 (шаг 9)

- `first_friend`, `close_friend` (`Affinity.gain`), `acquaintance`, `regular`, `one_of_us`, `keeper`, `two_villages`,
  `outcast` (`VillageTrust.awards` при смене ступени), `bell_given` (`LawActions.handOver`, только когда колокол
  передал староста), `redeemed` (`Outcasts.takeBack`). `outcast` и `redeemed` скрытые.

### Имена деревень (0.7.0, этап 1)

- `village/Villages` хранит записи `VillageNameMath.Village` вложением уровня `fairtrade:villages` (позиция колокола →
  `{format, id, name, named_by, named_day, gone_day}`), отдельно от доверия и профсоюза: их выключение имён не стирает.
  `id` случайный, по нему деревни отличаются друг от друга: у далёких имя может совпасть.
- Имя `{type, index, text}`: номер в списке (текст только в lang, `fairtrade.village.name.<type>.<index>`, каждый игрок
  читает на своём языке) и поверх него слова игрока. Номер под словами остаётся, к нему возвращает `reset`. Нет такой
  строки: «колокол на X, Z».
- `Villages.name(level, bell)` отдаёт имя и выдаёт его, если ещё нет. Без загруженных жителей имени нет: тип деревни это
  тип большинства жителей. `Villages.tick` (миксин жителя, после `BellLink.tick`, раз в 100 тиков) выдаёт имя сам.
  Номер случайный из тех, которых нет у деревень ближе `villages.unique_radius`.
- Сколько имён у типа: `village/VillageNameManager`, файлы `data/<ns>/fairtrade/village_names.json`. Слушатель
  перезагрузки подключён в трёх местах: Fabric, NeoForge и свой `FairTradeFabric` у 1.21.1.
- Бирка: `Villages.onUseBlock`, только на сервере, Shift+ПКМ подписанной биркой по колоколу. Права
  `VillageNameMath.RenameRight` (`villages.rename`), ожидание `villages.rename_days`, длина `villages.name_length`. Отказ
  бирку не тратит. Каждое переименование в логе сервера.
- Запрещённые слова: `villages.banned_words` (по умолчанию пусто), сравнение в `core/WordFilter` (регистр, похожие латинские
  и русские буквы, знаки и пробелы между буквами; слово ищется и внутри других). Действует и на команду. Уже данное имя с
  таким словом не стирается, но `Villages.text` показывает вместо него придуманное.
- Переезд: `BellLink` зовёт `Villages.carry` раньше доверия (сравнивает размеры деревень по `VillageTrust.adultsAt`).
  Правило слияния в `VillageNameMath.merge`: имя от игрока важнее придуманного, дальше имя большей деревни.
- Треснувший колокол помнит запись в `BellMemory` (ключ `village`). Поставили: `Villages.placed` переносит имя, если
  деревня с этим `id` не живёт уже у другого колокола.
- У 1.21.1 свой `fairtrade.mixins.json`: новый общий миксин вписывай и туда, иначе он там молча не работает
  (`MixinListsTest` следит).
- Тесты: `WordFilterTest`, `VillageNameMathTest` (и что у каждого номера есть имя в обоих языках), игровой `VillageNamesTest`.

### Имя деревни везде (0.7.0, этап 2)

- Для строки с именем есть два метода. `Villages.name` отвечает только у загруженного колокола и может выдать имя.
  `Villages.called` отвечает всегда: у незагруженного берёт запись (чанк не грузит), без имени говорит «колокол на X, Z».
- Вход в деревню: `village/Arrivals`, раз в секунду на сервере, ближайший колокол в `villages.title_radius` (64). Визит
  считает `core/Visits` (JUnit): заголовок раз за визит, визит окончен вдвое дальше радиуса или через
  `villages.title_minutes` (10) вне деревни. Визиты не сохраняются. Клиенту с модом `VillageTitlePayload`, без мода строка
  над хотбаром. Рисует `client/village/VillageTitle` (в `FairTradeClient.drawHud`, у 1.21.1 своя копия класса),
  выключатель игрока `client.village_titles`.
- Планшет: `UnionTabletPayload.village` и `Known.where` (имя), `Known.namedBy` (в подсказке строки деревни).
  `UnionGlancePayload.village`: имя над графиком на листе в руке, а вдали от колоколов деревня, на которую ведёт компас.
- `VillageInfo.name` (заголовок вкладки Гроссбуха, длинное имя переносится), `MarketBoardPayload.village` (заголовок доски),
  `ElderSlatePayload.where`, `JadeBellData.village` (первая строка подсказки на колоколе).
- Тест: игровой `ArrivalsTest`.

### Ранг деревни (0.7.0, этап 3)

- Ступени лежат в `data/<namespace>/fairtrade/village_ranks/<имя>.json` (`village/RankManager`, порядок по `order`): имя
  (ключ lang), что нужно (`adults`, `professions` с уровнем `profession_tier`, `required_professions`, `shops`, `laws`,
  `board`, `max_prisoners`, `quiet_days`), что даёт (`perks`) и достижения. Требования складываются: чтобы стать городом,
  надо пройти и всё, что просит село. Самую нижнюю ступень деревня имеет всегда.
- Правила чистые, в `core/RankMath` (JUnit `RankMathTest`, читает настоящие файлы рангов): `needs` (список для Гроссбуха),
  `reached` (до чего дорос), `counted` (смена ранга). Вверх сразу на заслуженную ступень, но не во время митинга или
  бойкота. Вниз после `ranks.fall_days` (3) дней подряд ниже порога, по одной ступени. Дни, когда рядом никого не было, не
  считаются. `quiet_days` нужны только для роста.
- Ранг хранится в записи деревни (`VillageNameMath.Village.rank`, необязательное поле, старые записи читаются): id
  ступени, день, сколько дней ниже, день подсчёта, день последнего митинга, откуда упала. Поэтому он переезжает на новый
  колокол и в треснувшем колоколе вместе с именем, а при слиянии деревень остаётся старший (`RankMath.merge`).
- Считает `village/Ranks`: раз в день от тика жителей, когда игрок не дальше 48 блоков от колокола, и при каждом открытии
  Гроссбуха и доски. Ранг меняется только днём (ночью клетка с кроватью похожа на спальню) и падает, только когда вся
  деревня на виду (`VillageTrust.wholeInSight`): выгруженная половина деревни ранг не роняет. Первый подсчёт ждёт 10
  секунд, пока загрузятся жители. Доску у колокола знает `BoardSignal.standsBy`, узников `Union.keptLocked`, митинг
  записывает `Union` через `Ranks.rallied`. Что на сервере выключено (законы, доска), того ранг не просит.
- Где виден: `Villages.title` («Город Старая Ольховка») на планшете, доске, у старосты; `VillageTitlePayload.rank`
  (заголовок при входе ждёт первого подсчёта до 20 секунд), Jade, Гроссбух (`VillageInfo.rank`, `ledger/RankView`: что
  есть и чего не хватает до следующей ступени).
- Команды: `/fairtrade village rank` (посчитать и показать), `... rank set <ранг>`, `/fairtrade village title`.
- Тесты: игровой `VillageRankTest` (деревня из `/fairtrade demo`), дымовой NeoForge (ранг хранится и едет с колоколом).

### Что даёт ранг (0.7.0, этап 4)

- Выгоды записаны в файле ранга (`perks`), каждый ранг перечисляет все свои, от нижнего ничего не наследуется. Берёт их
  `Ranks.perks` (при выключенных `ranks.perks` или рангах там `Perks.NONE`). Цены ранг не трогает.
- `trader_chance` и `trader_every`: `VillageDays.traderComes`, номер рыночного дня считает `VillageCalendar.marketNumber`.
  Правило мира `spawn_wandering_traders` главнее.
- `village_fir`: `VillageFir.tick` ставит ёлку богатой деревне или по рангу.
- `fair`: id файла `data/<namespace>/fairtrade/fairs/<имя>.json` (`holiday/Fair`, `FairManager`). `holiday/TownFairs`
  решает, есть ли ярмарка: последний день месяца (`VillageCalendar.lastOfMonth`), законы колокола ведут календарь, ранг
  её даёт, `ranks.fair` включена. Открывает `HolidayFair`: он теперь работает с `Fair`, а праздник превращается в него
  через `Fair.of`. Часы и отметка «сегодня уже была» общие, праздничная ярмарка в тот же день главнее. Полдень общий с
  праздничным (`Holidays.tick`), салют `holiday/Rockets`.
- День ярмарки виден на настенном календаре (шестое число в `CalendarPayload.settings`), в новостях доски и в Гроссбухе
  (`VillageNews`: сколько осталось, или что не хватает календаря).
- Смена ранга: `village/RankFeast`. Вверх: три удара колокола (только звук, очередь в `serverTick`), салют, искры над
  жителями, строка в чат и заголовок с новым рангом. Вниз: одна серая строка. Первый подсчёт и слияние деревень молчат.
- Достижения рангов называет файл ранга (`advancement`, `fall_advancement`). Их получают свои (`ONE_OF_US` и выше) не
  дальше 48 блоков от колокола при каждом дневном подсчёте, вместе с достижениями нижних рангов: город, в котором игрок
  стал своим позже, тоже его город.
- Команда `/fairtrade village fair` открывает ярмарку сейчас; `... rank set` празднует повышение, как настоящее.

### Имя деревни в сообщениях (0.7.0, этап 5)

- Сообщение о деревне берёт два аргумента: `Villages.whose` («Старая Ольховка», по-английски «of Old Alderbrook», без
  имени «у колокола») и `Villages.at` («120, -340»). Тексты построены так, что подходят оба случая: «Деревня %1$s (%2$s)
  вышла на митинг». Чанк колокола ради имени не грузится.
- Так говорят митинг, бойкот, побег, голем, благодарность, петиция, подарки, староста, передача законов, ступень доверия.
  Карта с доски называется «Карта деревни ...» (`fairtrade.map.name.of`).
- У петиции и подарка строка «от кого» записана в предмете, поэтому у новых свои ключи (`fairtrade.petition.of_village`,
  `fairtrade.gift.of_village`). Старые `fairtrade.petition.from` и `fairtrade.gift.from` остаются для бумаг и подарков из
  прежних миров: в них лежат два числа, удалять эти ключи нельзя.

### Поющая рыба (0.7.0)

- Блок `fairtrade:singing_fish` (`fish/SingingFishBlock`): висит на стене как носок, свойства `facing` и `kind`
  (`FishKind`: cod, salmon, tropical, pufferfish, golden). У вида свой голос (инструмент нотного блока) и точки
  шарнира челюсти, основания и середины для отрисовки. Вид задаёт рецепт (рыба в центре) или рыбак-мастер
  (`FishTrade`, из `VillagerMixin.updateTrades`, золотая с шансом `fish.golden_chance`).
- Песни: датапак `data/<ns>/fairtrade/fish_songs/*.json` (`FishSongs`, перезагружается с датапаками). Песня
  (`FishSong`): title, step (тиков на шаг), holiday (id праздника или ""), voice, parts (инструмент, ноты, громкость),
  chorus (диапазоны шагов), repeat. Ноты пишутся словами `FishScore`: 0..24 как у нотного блока, `.` пауза, `-`
  тянуть, `|` для глаз. Голос должен быть той же длины, что и партии. Праздничная песня поётся только в свой праздник
  и первой.
- Логика (`SingingFish`): нажатие, Shift+нажатие (следующая песня), редстоун-пыль (заряд), фронт сигнала редстоуна.
  Каждую ноту играет сервер (`tick` -> `play`), клиенту уходит только начало, шаг, голос и припев (update tag
  блок-сущности), и `FishScore` по ним считает поворот, рот, хвост и раздутие (`client/FishPose`). Пакетов с клиента
  нет: всё через обычное использование блока.
- Блок-сущность (`SingingFishBlockEntity`, `format` 1) хранит песню, заряд (-1 = полная), счётчики песен, владельца и
  имя. Имя и заряд уходят в предмет (`custom_name`, `custom_data` с ключом `fairtrade_fish_charge`) через таблицу
  добычи и `collectImplicitComponents`. В 1.21.1 своя копия файла (CompoundTag).
- Отрисовка (`client/SingingFishRenderer`, в 1.21.1 своя копия): табличка в модели блока, рыба по частям как модели
  предмета `singing_fish` с `custom_model_data` 1 тело, 2 голова, 3 челюсть, 4 хвост, 5 шапка (в праздник); в 1.21.1 их
  выбирает `ItemFrames`. Модели и текстуры генерирует `tools/FishModels.java` (`java tools/FishModels.java`), правь
  его, а не JSON и PNG.
- Жители (`listen`, раз в секунду, пока поёт): до `fish.listeners` взрослых в `fish.listen_radius` смотрят на рыбу,
  дальние идут к ней, ближние прыгают с нотами. Больше `fish.annoy_after` песен одной рыбы за день: ворчат
  (`SpeechLines.FISH_ANNOYED`). Кошки идут и смотрят. Ночью (`wake`) спящие в `fish.wake_radius` просыпаются, первый
  ворчит, и профсоюз пишет обиду `Cause.NOISE` (`Union.fishNoise`, как повторное лечение: очки на срок
  `fish.night_days`, новая ночь продлевает, а не складывает).
- Достижения `singing_fish` (первая песня) и `enough_already` (`fish.enough_songs` песен одной рыбы).
- Простая и люкс (свойство блока `fancy`, уходит в предмет через `copy_state`; `SingingFishItem` даёт люкс своё имя).
  Крафт даёт простую: она знает одну песню `fish.plain_song`, песня стоит `fish.plain_cost` заряда, Shift+нажатие
  только говорит её название. Люкс (`fancy` true) продаёт рыбак и только она бывает золотой; поёт все песни
  (`SingingFish.songs(state)`). Простую рисует `client/VanillaFish`: модели и текстуры рыб-мобов из самой игры игрока
  (`ModelLayers.COD` и т.д., в мод ничего Mojang не кладём), боком, голова влево; поза из того же `FishPose` (поворот,
  крен, голова трясётся по `jaw`, хвост бьёт), иглобрюх по раздутию меняет малую, среднюю и большую модель, тропическая
  берёт узор и цвета по месту блока. В 26.x части ставятся внутри `submitCustomGeometry` (отрисовка отложена, части
  общие), в 1.21.1 сразу. Предмет простой: табличка (`singing_fish_plaque`) плюс плоская иконка рыбы игры в
  `composite`, потому что одна модель берёт текстуры только из одного атласа.
- Свои песни `.nbs` (Note Block Studio): папка `config/fairtrade/fish_songs/` игры или сервера, читаются при загрузке
  датапаков (`FishSongs.files`, `core/NbsReader`, JUnit `NbsReaderTest`), id `fairtrade:nbs/<имя файла>`. Голос: самая
  высокая не ударная нота такта, остальное партии по инструменту (до 12), ноты вне двух октав сдвигаются октавами,
  свои инструменты файла пропускаются. Выключатель `fish.song_files`, пределы `fish.file_max_seconds` и
  `fish.file_max_kb`. Играет сервер, как и остальные песни, поэтому слышат все.
- Поза: тело прижато к табличке (поворот всего `FishPose.TURN_DEGREES` вокруг основания хвоста), отворачивается от
  доски и кивает только голова вокруг точки шеи (`FishKind.neck`, `FishPose.headDegrees`), хвост бьёт. У простой рыбы
  так же: малый крен, голова `VanillaFish.HEAD_OUT` наружу.
- Родина вида (`FishKind`: голос, низ, `band`): треска фаду (гитара), лосось Шотландия (флейта, диджериду), тропическая
  Карибы (ксилофоны, коровий колокольчик), фугу Япония (банджо как сямисэн, флейта, колокольчики), золотая Китай
  (колокол, арфа, флейта). При `fish.home_bands` настроенные партии чужих песен играет оркестр вида (`FishKind.band`);
  песни с `home` своего вида и файлы .nbs (`local` false) играют как написаны. У каждого вида своя песня родины (`home`
  в JSON): простая поёт её (`fish.plain_song` = "home"), у люкс она первая после праздничных.
- Кошки (`SingingFish.watch`, каждый тик песни): ближайшая рыба забирает кошку (`WATCHING`, протухает за 5 тиков),
  дальние идут к точке в 2 блоках перед рыбой (путь перезадаётся, если кошку увела `CatAvoidEntityGoal`), ближе
  `CAT_NEAR` садятся и смотрят; в конце песни встают (`standUp`). Ночью не танцуют: жители в `Activity.REST` не
  слушают, но разбуженные всё равно ворчат и пишут обиду.
- Митинг против рыбы (`fish/FishProtest`, без сохранения, кроме счётчиков в `Memory`): ночь, когда рыба разбудила
  жителей, считается раз (`wake_nights`, `last_wake`, кто нажал в `protest_culprit`); после `fish.protest_nights` ночей
  первый проснувшийся обещает митинг, и на следующий день (`protest_day`) до `fish.protesters` свободных жителей рядом
  выходят на `fish.protest_seconds` секунд. Это не митинг профсоюза: `Union.tick` берёт `FishProtest.rallying` только
  жителям без своего митинга, `Rallying` с `picket` вокруг рыбы и пустыми требованиями, картинка плаката `fish`
  (`Union.PLACARD_PICTURE`; в 1.21.1 номер 9 в `Compat.PLACARD_PICTURES`). Лозунги `SpeechLines.FISH_PROTEST`. Сняли
  рыбу во время митинга: жители ликуют. Владельцу достижение `music_critics`. Не дождались жителей за 2 дня: митинг
  отменяется.
- Хор (`SingingFish.choir`, при нажатии): рыбы в кубе `fish.choir_radius`, тихие, заряженные и знающие песню (до
  `fish.choir_size` всего), начинают ту же песню в тот же тик с тем же шагом. Они `follower`: поют только голос со
  сдвигом `HARMONY` (квинта, октава вниз, октава вверх, кварта вниз, терция) и не зовут жителей и кошек. Три и больше:
  достижение `fish_choir`.
- Любимая песня (`SingingFish.favorite`): по UUID жителя из своих песен мода (без праздничных и .nbs), не сохраняется.
  Раз за песню (`Show.pleased`) танцующий житель: своя любимая, `Affinity.onTip` нажавшему; исполненная просьба,
  `Affinity.onOrder`; иначе с шансом `fish.request_chance` просит свою (`REQUESTS`, в памяти, на сутки).
- Погода (`fish.weather`): дождь шаг +1 и тон x0.94 (как севшая батарейка, клиент видит через шаг), гроза
  `Show.sour`: нота с шансом `fish.thunder_sour` на полтона мимо (только сервер).
- Будильник: клик с часами (`Memory.alarm`), раз в секунду `wakeUp` по `getOverworldClockTime` в окне 30 секунд после
  `fish.alarm_time`, раз в сутки (`last_alarm`). Утренняя песня не будит и не пишет обиду (`morning` вместо `wake`):
  у жителей, чья это любимая, усталость минус `fish.alarm_rest`, один из остальных ворчит.
- Хрипота: `Memory.wear` (песни с последнего мёда) от `fish.hoarse_after`: голос плавает, иногда кашель вместо ноты.
  Бутылочка мёда (`SingingFish.honey`) обнуляет. `wear` и `alarm` уходят в предмет (`custom_data`).
- Ноты (`fish/SongSheet`, предмет `song_sheet`, песня в `custom_data` `fairtrade_song`): песни с `"sheet": true` люкс
  знает, только выучив (`Memory.learned`, сохраняется строкой через `;`, уходит в предмет); при `fish.sheets` выкл знает
  все. Клик нотами: `SingingFish.learn`. Продают рыбак-мастер (`FishTrade.sheet` из `FishTrade.add`) и странствующий
  торговец рынка (`VillageDays.wanderingTrader`), цена `fish.sheet_price`; случайная песня без гимна.
- Радио: клик громоотводом (любым медным) переключает `Memory.radio`. Рыбы отмечаются раз в секунду в `LOADED`
  (`GlobalPos` → тик, чистится при остановке сервера и на лету); станция при нажатии зовёт всех тихих заряженных в
  `fish.radio_radius` петь в унисон (`follow`, общий с хором; песню знать не нужно).
- Фанаты и ненавистники (`SingingFish.attitude`, по младшим битам UUID, доли `fish.fans`/`fish.haters`): фанаты приходят
  с `listen_radius * fan_reach`, танцуют и надоевшей рыбе, не идут на митинг; ненавистник не танцует, раз за песню ворчит
  (`FISH_HATER`, `Show.hated`) и на митинг идёт первым.
- Гимн: `Union.endThanks` с подарком зовёт `SingingFish.anthem` (ближайшая тихая рыба в `fish.anthem_radius` от колокола
  поёт `fish.anthem`, даже не зная, с хором и радио) и `anthemSheet` (ноты гимна, если их ещё нет).
- Тихие ночи: `VillageLaws.quiet` (`quiet_nights`, старые законы без него), переключатель на экране законов колокола
  (`LawsScreenPayload`/`SaveLawsPayload.quiet`). В `wake` обида умножается на `fish.quiet_times`, нажавший платит
  `fish.quiet_fine` изумрудов из инвентаря (`fine`).
- Тест-зона `/fairtrade demo fish [force]` (`command/FishDemo`): стена со всеми рыбами (простые, люкс, севшая, почти
  севшая, с именем, на рычаге) и слушатели, рыба, которая надоела (`playsToday` больше `annoy_after`), рыба с кошками и
  рыба с назначенным на сегодня митингом. Проверяет `SingingFishTest`.

- Слава и гастроли (`core/FishFame`, JUnit `FishFameTest`): `gain` (база + за танцора, множители хита и Дня рыбы),
  `rank` = min(4, floor(sqrt(fame / fame_step))), `reach`. В `Memory`: `fame`, `towns` (до 12 колоколов деревень, текст
  `asLong`), `lastFishDay`, `custom`. `SingingFish.finish` в конце песни у ведущей рыбы: слава, остановка тура (колокол в
  `fish.tour_radius`, бонус `tour_bonus`, один раз на деревню), повышение ранга; достижения `fish_tour`, `fish_star`.
  `listen` берёт радиус `listen_radius * reach(rank) * (хит ? hit_reach : 1)`.
- Хит недели (`core/FishCraze.hit`, JUnit `FishCrazeTest`): из песен мода (`pool`: свои, без праздничных и гимна) раунд за
  раундом шагом, взаимно простым с числом песен, так что подряд не повторяется. `fish.craze_days`.
- День рыбы (`FishCraze.fishDay`, `SingingFish.festival` раз в секунду): раз в `fish.fish_day_every` дней с
  `fish_day_hour` на `fish_day_length` тиков рыба, ещё не певшая в этот день, поёт хит; `follow` тоже пишет
  `lastFishDay`. Достижение `fish_day`.
- Настенная группа (`fish/BandMemberBlock`, `BandKind` CRAB/FROG/TURTLE, `BandMemberItem`): блок на стене, как рыба,
  свойства `facing`, `kind`, `pose` (0 покой, 1 и 2 такты), без блок-сущности. Модели и текстуру рисует
  `tools/BandModels.java`. `SingingFish.gatherBand` в начале песни ведущей рыбы собирает музыкантов в
  `fish.band_radius` (`Show.band`), `band` на каждом шаге играет партию (краб бас-бочка и малый барабан, лягушка бас под
  мелодией, черепаха тарелки) и меняет позу, `bandRest` в конце всех в покой. Достижение `fish_band`. 1.21.1: `models/item`
  от `band_crab` в `versions/1.21.1`.
- Композитор (`core/CustomSong`, JUnit `CustomSongTest`): песня одной строкой `шаг|голос|название` (голос: нота 0..24 или
  `.`, не длиннее `fish.compose_steps`). Чистый лист (`SongSheet.blank`, рецепт бумага + чёрный краситель + перо) по
  правому клику в воздухе (`GameEvents.useItem` -> `SongSheet.onUseItem`) шлёт `OpenComposerPayload`; клиент открывает
  `client/fish/ComposerScreen` (сетка нот), сохранение шлёт `SaveSongPayload`, сервер (`SongSheet.save`) всё проверяет заново
  (чистый лист в руке, длина, ноты, название) и пишет песню в `fairtrade_song_custom` листа. Рыба люкс учит такой лист
  (`SingingFish.learnWritten`, до `fish.compose_songs` своих песен в `Memory.custom`), в `songs()` они добавляются
  записями с id `fairtrade:custom/<хеш>`, не местные, без группы. Достижение `fish_composer`.
- Вобла Stalefish: шахматы в `core/ChessBoard` (позиция не меняется, `play` даёт новую; клетки 0..63 от a1, фигуры числами,
  белые плюс; ход это `from | to << 6 | promotion << 12`; рокировка, взятие на проходе, превращение, мат, пат, 50 ходов,
  нет материала; FEN; JUnit `ChessBoardTest` со стандартными perft-позициями) и `core/ChessEngine` (negamax с отсечением,
  дальше только взятия, материал и таблицы клеток; из ходов не хуже лучшего на `fish.chess_sloppiness` берёт случайный,
  мат не упускает; JUnit `ChessEngineTest`). `fish/Stalefish`: `dry` раз в секунду из `SingingFish.tick` (ранг от
  `fish.chess_rank`, горящий костёр до 3 блоков ниже с воздухом между, `Memory.dried` до `fish.chess_dry_seconds`, потом
  `turn` ставит `StalefishBlock` и даёт достижение `stalefish`). Партии только в памяти сервера, по игроку (`GAMES`,
  чистятся с остановкой сервера); игрок белые. `ChessPayload` (сервер -> клиент: FEN, последний ход, итог, реплика,
  оценка для белых) открывает или обновляет `client/fish/ChessScreen`; `ChessMovePayload` (ход, `RESIGN`, `NEW_GAME`)
  сервер проверяет: своя партия у этой рыбы, игрок не дальше `fish.chess_reach`, ход в `legalMoves`. Ответ рыбы считает
  сервер (`fish.chess_depth`), троекратное повторение по `ChessBoard.key`. Победа: достижение `stalefish_win`, жители
  рядом радуются. Фигуры на экране рисуются из масок 12x12 в коде. Модель `tools/StalefishModel.java`. Команда
  `/fairtrade fish stalefish` вялит ближайшую рыбу сразу; в тест-зоне вобла и треска над костром.
  Рыжий кот (`CatVariants.RED`, в 1.21.1 `CatVariant.RED` по правилу порта) не дальше `fish.chess_cat_reach` от воблы
  забирает партию: `Stalefish.serverTick` раз в полсекунды из `GameEvents.serverTick`, кот без имени получает имя
  Mewtens, стоит и смотрит на доску, ходит за белых раз в `fish.chess_cat_think_ticks` с глубиной `fish.chess_cat_depth`
  без небрежности. Ходы игрока сервер в это время не принимает. Победа с ходом кота даёт `stalefish_cat`, а не
  `stalefish_win`. Реплика кота идёт в `ChessPayload.cat` (пусто, когда кота нет). Кот садится на сторону белых у
  стола (`seat`), рыба в руке игрока рядом его уводит (`lured`).
  Шахматный стол `fish/ChessTableBlock` (белые с той стороны, куда смотрит блок) и `ChessTableBlockEntity` (FEN,
  последний ход и когда он сделан, поле `format`; копия для 1.21.1 на CompoundTag). Партия идёт только за столом не
  дальше `fish.chess_table_reach` от воблы (`Stalefish.table`, `openAtTable`), за одним столом одна партия. `send`
  кладёт позицию и в стол, клиенты получают её обновлением блока. `ChessTableRenderer` (копия для 1.21.1) рисует
  фигуры через общий `client/fish/ChessTable3D` (боксы вершинами, палитра `textures/block/chess_table.png`), фигура
  последнего хода едет `SLIDE_TICKS`. Модель и текстуры стола: `tools/ChessTableModel.java`. Рыба отвечает через
  `fish.chess_reply_ticks` (`replyAt`, в `serverTick`). На экране фигуры едут (`slide`), портреты рыбы и кота
  рисуются в коде (`client/fish/Portraits`) и говорят и моргают.
  Обновления партии идут на экран, только пока он открыт (`Game.watching`): закрытый экран шлёт
  `ChessMovePayload.CLOSED`, клиент не открывает экран заново на обновление, разминувшееся с закрытием
  (`ChessScreen.justClosed`). Отклонённый ход сервер всегда возвращает позицией, а экран сам откатывает ход без ответа
  через `WAIT_MS`. Ушёл игрок, и кот встаёт (`letCatGo`); сломали воблу, и партия `ChessPayload.GONE`. Стол держит
  только партия, где ходили за `fish.chess_table_hold_seconds`. Превращение пешки на выбор (выбор на экране),
  ничья по согласию (`OFFER_DRAW`, вобла согласна при отставании от `fish.chess_draw_accept`), проигравший кот
  сметает фигуры со стола (`sweep`, только короли, `fish.chess_cat_sweeps`).
- Команда `/fairtrade fish protest [stop]` (оператор): `FishProtest.start(..., always=true)` у ближайшей рыбы в 48 блоках.

### Колокол деревни нужно заслужить (0.5.0, шаг 5)

- Правило `core/OwnershipMath` (JUnit `OwnershipMathTest`): занять свободный колокол (сохранить законы, пока их никто
  не хранит) можно со ступени `ownership.claim_step` (Свой) и доверия `claim_trust_min` (60), и только если староста
  жив, не спит и стоит не дальше `elder_radius` (16) от колокола; нет старосты, ждать некого. Колокол без взрослых
  жителей ещё не деревня: его получает основатель сразу. «Жители колокола» здесь и те, кто к нему ходит, и все взрослые
  не дальше `founder_radius` (32): иначе сломал колокол деревни, поставил свой и забрал её. Одиночка
  (`Ownership.isSolo`): `ownership.solo` OFF как раньше, EASY ступень `solo_step` (Знакомый) без старосты, FULL как на
  сервере. Операторы проходят мимо правила только в общем мире (сервер или открытый по сети): в одиночке игрок с читами
  всё тот же игрок, выключатель там `ownership.solo` OFF.
- Команды `/fairtrade rally <bell> ...` и `laws release|clear <bell>`: если в названной точке колокола нет, берётся
  колокол в 2 блоках от неё (`FairTradeCommand.namedBell`): `~ ~ ~` стоящего на колоколе это блок над ним.
- Сервер (`Ownership.mayClaim`, `lockedReason`): проверка в `LawActions.saveBell` перед захватом, причина уходит на
  экран законов (`LawsScreenPayload.Rights.locked`, вместо «законы задаёт ...»). Удачный захват: староста смотрит и
  соглашается, колокол звенит, частицы, строка игрокам в 48 блоках (`handOver`).
- Ломание (`laws/BellLocks`, решение владельца 1 декабря): свободный колокол ломает любой (память деревни уходит в
  треснувший колокол, как раньше), охрана свободных колоколов деревень из первых сборок 0.5.0 убрана. Занятый колокол
  и блок, на котором он держится, чужому не поддаются: `DestroyProgressMixin` отдаёт прогресс ломания 0, удары идут
  бесконечно. Ломают хозяин, совет и операторы; колокол с идущим митингом только операторы. Прогресс считают обе
  стороны, поэтому в данных блока колокола клиенту уходит, кому он поддаётся (`BellLocks.KEY`: пусто всем, `*` только
  операторам, иначе UUID хранителей; `BellCrackMixin`, `KeptBell`). Изменения рассылаются из `Laws.setVillageLaws` и раз
  в секунду жителями (`BellLocks.tick`: начался или кончился митинг). `LawActions.canBreak` остаётся запасным запретом
  (творческий режим, клиент без мода). Уже занятые колокола остаются у хозяев. Роли и перевод совета в них перенесены
  в 0.5.1, до тех пор совет работает как раньше.
- Старые хозяева: когда память деревни заводится впервые (мир из прошлой версии), хозяин колокола получает «пол»
  доверия `Standing.floor` = порог ступени `ownership.owner_step` (Свой), совет порог `council_step` (Постоянный).
  Доверие считается не ниже пола (`TrustMath.trust(Standing, ...)`): заработанное сверх пола не складывается с ним,
  плохие дела и обиды из него вычитаются; пол выцветает вместе с хорошими делами, пока игрока нет, и пропадает после
  искупления изгоя. Чтобы пол не достался тому, кто занял колокол уже при новой системе, `Laws.setVillageLaws` перед
  любой сменой законов заводит память (`VillageTrust.settle`). Доска старосты пишет «деревня помнит твою службу».
- Кнопки на экране колокола (`ElderAskPayload`, `LawActions.elder`): «Староста» открывает доску, пока он загружен
  (`Rights.slate`); «Позвать» стоит вместо «Сохранить», когда игроку мешает только то, что старосты нет у колокола
  (`Rights.call`, `NEEDS_ELDER`). `trust/ElderCall` (не сохраняется): староста не дальше `elder_call_radius` (48), не
  спит и не в транспорте идёт к колоколу (`WALK_TARGET` раз в секунду из `Elders.tick`) не дольше
  `elder_call_seconds` (60); игрок должен оставаться не дальше того же радиуса. Дошёл: `LawActions.handBell` ещё раз
  проверяет правило и отдаёт колокол с теми же законами. Пока зов жив, другой игрок позвать не может. По дороге
  староста светится (`GLOWING` на 2 секунды, обновляется раз в секунду) и оставляет искорки `WAX_ON`; передав колокол,
  стоит у него лицом к игроку `ownership.ceremony_seconds` (5) секунд (`CEREMONIES`): ещё два удара колокола с
  интервалом в секунду, нотки, счастливые частицы. Слова старосты (`SpeechLines.HANDOVER`, три варианта) идут игроку из
  `LawActions.claimed`, когда колокол отдал староста: пузырём над головой при `speech_style` NORMAL, коротким нейтральным
  текстом над панелью в IMMERSIVE (`fairtrade.neutral.elder.handover`).
- Игровой тест `OwnershipTest` (правило сервера): чужой не сохраняет (и на новом колоколе в деревне), свободный
  колокол ломается, чужой занятый не поддаётся на сервере и клиенте; колокол без жителей вокруг сразу основателю, без
  старосты рядом нельзя, Свой с доверием 60 получает колокол; старый хозяин и совет начинают с пола,
  новый хозяин без него; позванный староста доходит и отдаёт колокол, снимки экрана с кнопками. `LawsTest` даёт игроку
  «Знакомого», `DedicatedServerTest` проверяет пакеты с выключенным правилом.

- Игровой тест `TrustTest`: деревня из трёх жителей, один друг, три друга, дела, обида, отдельное положение другого
  игрока, смерть друга, данные для Jade, выключатель.
- Ещё не сделано: страница планшета «Деревни» со списком всех деревень (придёт с планшетом-летописью), история на
  14 дней, источники дел (нужды деревни, казна, набег).

### Речь жителей: пузыри и выкрики

- Всё, что жители говорят, идёт через `speech.Speech`: `Line` (кто, слова, вид пузыря `SpeechStyle.Look` SAY / CHANT /
  CHEER, куда без пузыря: чат или над хотбаром, цвет слов для чата, примечание над хотбаром вроде цены, сколько тиков),
  `say` (всем игрокам в 16 блоках от говорящего), `sayTo` (одному игроку, ответ ему), `later` (через N тиков, если
  говорящий жив: голоса хора; очередь крутит `GameEvents.serverTick`). Игроку с модом уходит `SpeechPayload` (сущность,
  слова, строка целиком «[Библиотекарь] слова», примечание, вид и куда без пузыря одним числом, тики); клиент
  (`client.speech.SpeechBubbles`) по своей настройке `client.speech` (`SpeechMode`: пузыри, чат, оба) рисует пузырь,
  пишет строку в чат или над хотбаром, или и то и другое. Без мода строка приходит как раньше: в чат или над хотбаром.
  Имя в строке цветом профессии (`SpeechStyle.professionColor`, у чужих модов белое).
- Варианты: частые реплики по 3-5 вариантов (`SpeechLines.Family`: ключ до номера с точкой и сколько их),
  `Speech.pick` берёт случайный, но не тот же, что в прошлый раз (`LinePicker`). Переведены: отказы митинга и бойкота,
  ответ на отказ от петиции, речь благодарности, мастер стал мастером, занят заказом, перерыв и конец перерыва, «больше
  нет, сделаю ещё» и «ещё работаю», «занято, я тут работаю», объяснение цены при торговле (цена идёт примечанием).
  Ключи без номера убраны; `LangFilesTest.everyLineHasAllItsVariants` проверяет, что у каждой семьи есть все номера в обоих
  языках и не больше.
- Пузырь (`SpeechBubbles.submit` из `FairTradeClient.submitLevel`, тот же сбор, что у призрака чертежа): как ванильная
  табличка с именем: над головой (выше, если над жителем видна табличка), повёрнут к камере
  (`CameraRenderState.orientation`), масштаб 0,025 блока на пиксель, стены его закрывают, свет полный. Строки по 140
  пикселей, добиты пробелами до одной ширины, фон каждой строки цветом пузыря, под ними хвостик «▼» тем же цветом.
  Около 3 с (`BubbleMath.ticks`: 60-120 тиков по длине), появляется за 0,25 с и тает за 0,5 с (`BubbleMath.alpha`),
  дальше 16 блоков не виден. SAY: бумага и чернила; CHANT: красный, в 1,3 раза больше и дрожит (`BubbleMath.shake`);
  CHEER: зелёный, в 1,2 раза. Новый пузырь того же жителя заменяет старый.
- Выкрики митинга (`Union.chant`): не чаще раза в `rallies.chant_seconds` секунд (по умолчанию 6, не меньше 2;
  `ChantSchedule.due` по игровому времени, время назад начинает счёт заново). Тема: по требованию, после нарушенного
  обещания через раз «обещание»; в половине случаев, когда есть кого назвать, выкрик за конкретного жителя в дательном
  падеже: «Свободу библиотекарю!» (пленник митинга), «Верни кровать пекарю!» / «Верни мастерскую...» (`Grievance.wrecked`).
  Дательный: `JournalWords.Form.TO`, ключи `fairtrade.journal.who.<профессия>.to`; у жителя с именем имя как есть. Раз из
  четырёх (`ChantSchedule.voices`) хор: 2-4 митингующих один и тот же выкрик, каждый через 6-9 тиков после предыдущего.
  У каждого голоса ванильный крик жителя (`VILLAGER_NO`, у благодарности `VILLAGER_CELEBRATE`) громкостью 1,6 и высотой
  0,85-1,15, частицы злости (или радости) над головой. Благодарность кричит так же, зелёными пузырями.

### Достижения

- Вкладка «Bellringer» (`data/fairtrade/advancement`, корень с изумрудом, как был): 25 достижений, 21 новое.
  Выдаются из кода (`FairTradeAdvancements.award`, критерий `minecraft:impossible` с именем `fairtrade`), кроме корня
  (ещё и ванильный `villager_trade`) и планшета (ванильный `inventory_changed` с предметом). «Трижды поблагодарили»:
  три критерия, `awardNext` ставит следующий, экран показывает 1/3, 2/3.
- Где выдаются: ларёк, лавка, магазин (`FairTradeAdvancements.shopTier` при сделке у своей лавки, уровень и все ниже);
  трудовой договор (`Contracts`); особый заказ подписан и шедевр получен (`Orders`); митинг против тебя начался сам
  (не командой), обещание нарушено (митинг начался с нарушенным обещанием), исходы митинга в `Union.finish`: требования
  выполнены, обещание сдержано (`KEPT`), сами освободили, откуп (тому, кто платил), бойкот; удар голема
  (`GolemWarning.hit`); подарок благодарности (`Union.endThanks`); подробный режим планшета (`UnionTablet.sendJournal`);
  закон у колокола и игрок в совете (`LawActions`); постройка по чертежу (клиент, увидев, что все блоки призрака на
  месте, шлёт `GhostDonePayload`, сервер сам проверяет каждый блок, без учёта поворота состояний, и расстояние); неделя
  без жалоб.
- Неделя без жалоб: у покупателя деревни (`UnionState.Patron`) новый `since`, день, с которого против него ничего нет:
  первая сделка или последний проступок (`UnionMath.offend` сдвигает его), сохраняется, у старых сохранений -1 (счёт с
  первой сделки после обновления). Благодарность обнуляет только счёт сделок, `since` остаётся. После сделки
  `UnionMath.quietDays` не меньше 7 и обиды нет: достижение. Покупатели теперь считаются при любом включённом профсоюзе,
  не только при включённой благодарности.
- Иконки из предметов мода (вывеска, договор, квитанция, табличка, петиция, планшет, график, гроссбух; шедевр: квитанция
  с моделью «выполнено» через компонент `item_model`); у таких файлов условия загрузки на обоих загрузчиках
  (`fabric:load_conditions` и `neoforge:conditions` с `neoforge:item_exists`): при `register_content: false` они и всё
  под ними пропадают, остаются достижения с ванильными иконками. «Честный бизнес» теперь под «Лавкой».
- Скрытые: эксплуататор, нарушенное обещание, бойкот, урок голема. Испытания: трижды поблагодарили, неделя без жалоб.
  Опыт 5-100.
- Тесты: `AdvancementFilesTest` (у каждого id в коде есть файл и наоборот, родители есть, ключи названий и описаний в
  обоих языках, запасной текст равен английскому, у иконок мода условия на обоих загрузчиках, все критерии нужны,
  опыт до 100), `UnionMathTest.aQuietWeekCountsFromTheFirstTradeOrTheLastOffence`, `SpeechTest`. Игровые: проверки
  выдачи прямо в сценариях, где событие случается (`RallyTest`, `EscalationTest`, `OrdersTest`, `ContractTest`,
  `TradingScenariosTest`, `LawsTest`, `TabletTest`, `BlueprintsTest`), и `AdvancementsTest`: всё загрузилось, благодарность
  у колокола с пузырём речи (`fairtrade_speech_bubble`), выкрики митинга (`fairtrade_rally_chant`), неделя без жалоб,
  каждое выдаётся своим критерием, вкладка (`fairtrade_advancements`). Совет и шедевр в игре проверяются только выдачей
  по критерию: для совета нужен второй игрок, шедевр выпадает случайно.

### Меловые значки

- `union.ChalkIcons` (чистый): знаки ломаными на сетке 12×12 (точки 0..11, y вниз), 4-12 прямых штрихов каждый. По
  профессии vanilla: фермер колос с усиками (зёрна вдоль стебля были похожи на ёлку, шляпа на кораблик), рыбак рыба, пастух ножницы, лучник лук со стрелой, библиотекарь открытая книга,
  картограф карта со звездой, священник зелье, бронник нагрудник, оружейник меч, инструментальщик кирка, мясник окорок,
  кожевник сапог, каменщик кирпичная кладка, безработный вопрос, бездельник пустой круг; профессия другого мода тоже
  вопрос (`ChalkIcons.profession` по id, как его пишет журнал). Причины и строки журнала теперь тоже штрихи: замок,
  лодка, часы, крест, ребёнок, кулак, кровать, песочные часы («раньше»), луна, флажок, листок, перечёркнутый круг,
  сердце (`ChalkIcons.CAUSES`, `ChalkIcons.of(Kind)`). В `ChalkPictures` остались точечные: головы, точка, маркер,
  стрелки.
- Рисует `ChalkSketch.icon`: каждый штрих отдельной меткой ровной линией (`line`, как у рамок), по порядку, поэтому
  значок появляется штрих за штрихом той же анимацией мела. Размер любой (`ChalkIcons.scale`): у головы на странице
  «Жители» 12 пикселей (между головой и текстом, текст сдвинут на 14), у причин и в журнале 9. У ребёнка значка нет.
- Профессию жителя сервер передаёт в `UnionTabletPayload.Resident.profession` (`Union.who`: id профессии, "" или
  `child`). JUnit `ChalkIconsTest`: у каждой профессии vanilla свой значок, у остальных вопрос, все точки в сетке, 4-10
  штрихов, нет штрихов нулевой длины, у каждой причины и строки журнала значок. `TabletTest` проверяет, что на доске
  пять профессий (`fairtrade_tablet_villagers`: библиотекарь, бронник, оружейник, лучник, рыбак и ребёнок).

### Календарь деревни (0.4.0)

- **Математика** `core/VillageCalendar` (JUnit `VillageCalendarTest`): день = `LeisureMath.day(часы верхнего мира)`, с
  рассвета. Дата (день недели, число, месяц, год) и тип дня: каждый `market_every`-й день рынок, каждый
  `day_off_every`-й выходной (последний день периода), рынок важнее выходного; `next(day, type)`. Конфиг `calendar.*`.
- **Где живёт.** Флаг `calendar` в `VillageLaws` (codec: нет поля = false, так старые колокола остаются без
  календаря; новый захват колокола ставит его). Переключатель на экране законов колокола (`LawsScreenPayload.calendar`
  туда, `SaveLawsPayload.calendar` обратно, сервер проверяет права как для расписания).
- **Расписание.** `Laws.override`: слот WORK в выходной -> IDLE, в рыночный день -> MEET (мастер с особым заказом
  остаётся на WORK в лавке). `Laws.slot` (WORK в выходной -> IDLE) для перерыва заказа; `dayType`, `dayOff`,
  `marketHours` (рынок, слот WORK, нет заказа), `atMarket` (ещё и в `market_radius` от колокола), `nightShift`
  (`WorkSchedule.worksAtNight`: часть рабочих часов в 18:00-06:00). Усталость: выходной весь день как отдых
  (`condition`), рынок = MEET = бодрствование. Пропущенное время (`FatigueMath.skip`) календарь не учитывает.
- **Торговля.** `TradeController`: выходной -> отказ («сегодня выходной»); `calendarMultiplier` = `market_price` на
  рынке × `night_shift_price` в ночную смену, входит в `wellbeingMultiplier` (значит, в плашку, Jade и порог цены
  `PriceFloor` как остальные). `TraderInspector`: в часы рынка `workHours` = true, `atShop` и у колокола. `Crafting.working`
  ложно в часы рынка. Митинги идут по своему `Union.workHours` (сырое расписание): бывают и в выходной, и на рынке.
- **Мир.** `calendar/MarketBehavior` в пакете MEET (кольцо 6 блоков, `RallyBehavior.placeNear`), ванильные встречи
  обёрнуты `NotAtMarket` (в 1.21.1 правило порта убирает `getRequiredMemories`, как у `NotWhileRallying`).
  `calendar/VillageDays` (из `VillagerMixin`, раз в секунду): в начале рабочих часов рынка или выходного звук колокола
  (не настоящий удар: жители спрятались бы как от рейда), строка над хотбаром игрокам в 48 блоках, на рынке шанс
  странствующего торговца на полдня; день хранится на колоколе (`fairtrade:calendar_day`). Вывеска: свойство `day`
  (`ShopSignDay`: work, market = BUY, day_off = OFF; текстуры из `tools/GenerateTextures sign_days`). Доска:
  `MarketBoardPayload.news` (`VillageNews.line`), Гроссбух: `VillageInfo.calendar` (`VillageNews.ledger`; в 1.21.1
  свой `LedgerCatalog`), Jade: `fairtrade_day`. Отладка: `/fairtrade debug time market|day_off`.
- **Настенный календарь** `content/CalendarBlock` (на стене, без block entity): ПКМ -> `Calendars.open` ->
  `CalendarPayload` (день, настройки, флаги, отметки) -> `client/calendar/CalendarScreen` (месяц сеткой). Клик ->
  `CalendarMarkPayload`; сервер проверяет расстояние 8, блок и колокол рядом (`Markets.nearestBell`, радиус доски).
  Отметки на колоколе (`fairtrade:calendar_marks`, до 64, старше месяца отпадают), общие для деревни. Без мода
  на клиенте дата над хотбаром. Рецепт: бумага, палка, чёрный краситель.
- Тест `CalendarTest`: рабочий день, рынок (MEET, цена, без ремесла), выходной (IDLE, отказ), настенный календарь
  (открылся, отметка), колокол без календаря, ночная смена. `LawsTest` учитывает ночную смену своего закона.

### Известные ограничения

- «Держаться лавки» — страховка, а не главный механизм: на открытой площадке ванильный рабочий ИИ сам
  держит жителя у верстака (замер на кузнеце, 8 блоков от стола, 20 с: с поведением — вернулся за 80 тиков и был в радиусе 100% второй половины замера; без него — за 120 тиков, 70–100% в двух прогонах). Поведение
  срабатывает, когда житель всё же ушёл дальше `at_shop_radius`, и возвращает его, не отнимая работу.
- Фермеры в «держаться лавки» не участвуют (поля), поэтому во время сбора урожая могут быть «не на месте».
- Цена не может превысить 64 (ваниль), поэтому штраф на очень дорогие офферы «упирается в потолок».
- Кэш лавки живёт 30 с: если сломать колокол и сразу торговать, штраф появится после истечения кэша
  (или сразу после `/fairtrade inspect` / Гроссбуха, которые всегда пересчитывают).
- Вывеска раз в 1,5 с ищет хозяина рабочего места в радиусе 48 блоков — дёшево для десятков вывесок,
  но не для тысяч.
- Плашка и Гроссбух — только с модом на клиенте; блоки/предметы требуют мод на клиенте (или `register_content: false`).
- Доска видит только жителей в загруженных чанках; свечение видят все игроки (ванильный эффект).
- Цены на доске — базовые (со спросом, без репутации и без модификатора Fair Trade): реальная цена зависит от
  того, кто и где будет торговать.
- «Профсоюз одобряет» проверяется только у доски: доска должна видеть лавки 3-го уровня пяти профессий.
- Законы колокола видят только жители, у которых этот колокол — точка сбора (`MEETING_POINT`); колокол
  должен быть в загруженном чанке. Время берётся по часам верхнего мира.
- Усталость считается только у загруженных жителей: пока чанк не загружен, житель не устаёт и не отдыхает.
- Нанятый житель не переходит за нанимателем в другое измерение и ждёт на месте, пока тот офлайн или в другом
  мире. Что будет с договором, если житель сам зайдёт в портал, не проверялось.
