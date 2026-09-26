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

15. **Git не установлен** (`git` нет в PATH и в стандартных путях). Коммит в конце фазы пока невозможен — см. конец документа.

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
│   └── ShopScoring.java                результаты условий + пороги → tier, очки, «чего не хватает»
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
│   ├── FairTradeCommand.java           [P1] /fairtrade inspect [цель], reload, debug village [радиус]
│   ├── InspectReport.java              [P1] строки отчёта inspect
│   └── VillageSurvey.java              [P1] замер: колокол и уровни по всем рабочим местам вокруг
├── mixin/
│   ├── AbstractVillagerMixin.java      [P1] поле сессии + конец торговли, см. §5
│   ├── VillagerMixin.java              [P1] начало торговли и пересчёт цен, см. §5
│   ├── WanderingTraderMixin.java       [P1] только ради affect_wandering_trader
│   └── VillagerGoalPackagesMixin.java  [P2] добавить поведение в рабочий пакет
├── network/TraderStatusPayload.java    [P2] S2C: состояние + tier + процент
├── ai/StayAtShopBehavior.java          [P2] «держаться лавки» в WORK
└── content/                            [P2/P3] только при register_content = true
    ├── FairTradeBlocks / FairTradeItems
    ├── ShopSignBlock (+ BlockEntity)   [P2]
    ├── LedgerItem                      [P2]
    ├── MarketBoardBlock (+ меню)       [P3]
    └── ContractItem                    [P3]

src/client/java/com/vvvlg/fairtrade/client/
├── FairTradeClient.java                [P0]
├── TradeStatusBadge.java               [P2] ScreenEvents на MerchantScreen
└── ...                                 [P2/P3] визуализация Гроссбуха, экран доски

src/main/resources/
├── fabric.mod.json, fairtrade.mixins.json
├── data/minecraft/fairtrade/shop_rules/<профессия>.json   [P1] дефолты ванильных профессий
├── data/fairtrade/fairtrade/shop_rules/_default.json      [P1]
└── assets/fairtrade/lang/{en_us,ru_ru}.json               [P1]

src/test/java/...                       [P1] JUnit: StateResolver, PriceMath, ShopScoring, переводы,
                                             разбор всех JSON-правил настоящим кодеком (Minecraft bootstrap)
src/gametest/java/...                   [P1] клиентские GameTest'ы (не входят в jar мода, `build` их не запускает):
    TradingScenariosTest                     реальная торговля: лавка ур. 1/3, не на месте, клетка 1×1,
                                             без колокола, ночь, лодка; сброс цен после закрытия; inspect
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

### `VillagerGoalPackagesMixin` (Фаза 2)

`getWorkPackage(Holder<VillagerProfession>, float)` на возврате (`@ModifyReturnValue`, MixinExtras) —
дописываем в список `Pair.of(priority, StayAtShopBehavior)`. Ванильные `WorkAtPoi`/пополнение товаров
не трогаем. `start()` этого поведения — естественный момент «житель перешёл в рабочую активность»
для ленивой переоценки лавки.

### `WanderingTraderMixin` (Фаза 1, опционально)

`mobInteract` перед `INVOKE WanderingTrader.setTradingPlayer(Player)` (cancellable) — оценка только
`IN_VEHICLE`/`CONFINED` и применение дельт; отказ → `SUCCESS_SERVER` без экрана. Сброс — общий, в
`AbstractVillagerMixin`. При выключенной опции сразу выходит.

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

Фаза 1 (создаётся при первом запуске; недостающие поля дописываются, значения вне диапазона зажимаются;
битый файл не перезаписывается — остаются прежние настройки и ошибка в логе):

```json
{
  "enabled": true,
  "debug_logging": false,
  "server_language": "en_us",
  "pricing": {
    "combine_mode": "MAX",
    "multiply_cap": 3.0,
    "in_vehicle_behavior": "REFUSE",
    "multipliers": { "in_vehicle": 3.0, "confined": 2.0, "no_shop": 1.5, "off_hours": 1.5, "away": 1.25 },
    "tier_bonus": { "tier1": 1.0, "tier2": 0.95, "tier3": 0.9 },
    "affect_wandering_trader": false
  },
  "detection": { "at_shop_radius": 4.0, "min_free_area": 6, "flood_fill_limit": 64, "cache_ttl_seconds": 30 },
  "commands": { "inspect_for_everyone": true }
}
```

Добавятся в своих фазах (старые файлы продолжат работать): `register_content`,
`features { shop_sign, ledger, market_board, contract, stay_at_shop }`, `market_board { radius, require_bell }`.

Mod Menu / Cloth Config — опционально в Фазе 2 (`modCompileOnly`-зависимость + entrypoint `modmenu`);
без них мод работает на одном JSON.

---

## 9. Тестирование

- **JUnit** (`./gradlew test`, входит в `build`; 31 тест): выбор состояния и порядок «от худшего», `MAX` / `MULTIPLY` + кап,
  отказ vs. штраф для `IN_VEHICLE`, округление `PriceMath` (база=1, скидки, большие базы, погрешность float),
  `ShopScoring` (required → tier 0, пороги, «чего не хватает»); одинаковые ключи и аргументы в `en_us`/`ru_ru`,
  все варианты сообщений, нет символов вне BMP; все JSON-правила разбираются настоящим кодеком после bootstrap
  Minecraft, у каждой ванильной профессии есть правило, все id блоков существуют, уровень 3 достижим.
- **Клиентские GameTest'ы** (`./gradlew runClientGameTest`, ~3 мин, открывает окно игры): `TradingScenariosTest` —
  лавка ур. 1 (×1.0), не на месте (×1.25), клетка 1×1 (×2.0), колокол убран (×1.5), ночь (×1.5), лодка (отказ,
  экран не открылся), лавка ур. 3 (×0.9); в каждом — цены, которые получил клиент, и `specialPriceDiff == 0`
  после закрытия; `/fairtrade inspect` от игрока по жителю и по кафедре. `VillageSurveyTest` — замер из §3 и §7.
  Скриншоты: `build/run/clientGameTest/screenshots/`.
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
- `./gradlew build` — BUILD SUCCESSFUL, 31 JUnit-тест; `./gradlew runClientGameTest` — все сценарии прошли.
- **Коммитов нет: Git не установлен в системе.**

### Известные ограничения Фазы 1

- `AWAY` при `at_shop_radius = 4` без поведения «держаться лавки» (Фаза 2) срабатывает чаще, чем после неё:
  ванильный рабочий AI отпускает жителя до ~9 блоков, фермер уходит на поля.
- Цена не может превысить 64 (ваниль), поэтому штраф на очень дорогие офферы «упирается в потолок».
- Кэш лавки живёт 30 с: если сломать колокол и сразу торговать, штраф появится после истечения кэша
  (или сразу после `/fairtrade inspect`, который всегда пересчитывает).
