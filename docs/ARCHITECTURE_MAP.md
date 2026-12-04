# FOOM · карта проекта

Активная рабочая папка — `G:\FOOM MOD`.
FOOM работает на Minecraft Java 1.21.1, NeoForge 21.1.266 и Java 21.
ID мода — `foom`. Основной Java-пакет — `com.foom`.

Для точечной задачи начните с нужной строки этой карты и её файлов.
Игровые цели, ограничения и история замысла описаны в [ROADMAP.md](ROADMAP.md).
Правила изменений и проверок находятся в [AGENTS.md](../AGENTS.md) и
[CODEX_BUDGET_RULES.md](../CODEX_BUDGET_RULES.md).

## Исходники и конфигурация

| Путь | Содержимое |
|---|---|
| `src/main/java/com/foom/` | Игровой код, регистрация, сеть и клиент |
| `src/main/templates/META-INF/` | Шаблон метаданных мода |
| `src/main/resources/assets/foom/` | Визуальные ресурсы, звук и локализация |
| `src/main/resources/data/foom/` | Рецепты, добыча, теги и данные мира |
| `src/generated/resources/` | Дополнительный вход для datagen и сборки |
| `src/gameTest/java/com/foom/` | Серверные проверки и диагностические прогоны |
| `src/gameTest/resources/data/foom/structure/` | Структуры для GameTests |
| `blockbench/` | Редактируемые модели, манифесты и инструменты |
| `build.gradle`, `gradle.properties` | Gradle-задачи, запуски, версии |

### Регистрация и загрузка

- `Foom` регистрирует основные сущности, предметы, меню и сетевые обработчики.
- `FoomEconomy` регистрирует предметы экономики, броню и рецептурные компоненты.
- `CrystalRegistry` регистрирует друзы, ядра, маяк и его block entity.
- `CrystalBuildingBlocks` регистрирует декоративные семейства эфира, огня и воды на ванильных классах блоков.
- `FoomSounds` регистрирует события звука. Их ресурсы описаны в `assets/foom/sounds.json`.
- `foom.mixins.json` перечисляет mixins. Проверяйте его при поиске использования кода.
- Проверяйте подписчиков NeoForge и JSON перед удалением методов, классов и ресурсов.

## Фуумы

| Подсистема | Начать здесь |
|---|---|
| Базовая сущность и связь систем | `entity/Caterpillar` |
| Сегменты и физические части | `CaterpillarBody`, `CaterpillarPart`, `CaterpillarSegmentPose` |
| История траектории и позы | `CaterpillarTrail`, `CaterpillarMotion` |
| Езда и синхронизация | `CaterpillarMovement`, `CaterpillarRidingInput`, `CaterpillarVehicleSync` |
| Лазание, полёт, плавание | `CaterpillarTraversalUpgrades`, `CaterpillarFlight`, `CaterpillarSwimming` |
| Приручение и разведение | `CaterpillarTaming`, `CaterpillarInheritance` |
| Сон на меховом ложе | `CaterpillarFurBed`, взаимодействие с последним сегментом в `CaterpillarPart` |
| Геном, фенотип, варианты | `CaterpillarGenome`, `CaterpillarDefinitions`, `CaterpillarVariant` |
| Поведение, настроение, выносливость | `CaterpillarHabits`, `CaterpillarMood`, `CaterpillarStamina` |
| Монтаж и взаимодействие | `CaterpillarMounting`, `CaterpillarInteractions` |
| Седло, груз и слоты | `CaterpillarEquipment`, `CaterpillarCargo`, `equipment/EquipmentLayout` |
| Сохранение и возврат предметов | `CaterpillarSaveData`, `CaterpillarEquipmentReturn` |
| Турели, выбор цели, геометрия | `CaterpillarWeaponController`, `CaterpillarTargets`, `TurretGeometryData`, `model/TurretRig` |
| Параметры вооружения и стихийные атаки | `equipment/TurretWeapon`, `ElementalTurretAttacks`, `BubbleLiftEffect` |
| Защита и костяные стражи | `CaterpillarDefense`, `BoneGuardianFoom` |
| Музыка и конга | `CaterpillarDanceParties`, `CaterpillarDance`, `CaterpillarDancePose` |
| Озвучка | `CaterpillarAudio`, `FoomSounds`, `client/TurretSoundManager` |
| Рендер, экипировка и косметика | `client/CaterpillarRenderer`, `CaterpillarEquipmentRenderer`, `CaterpillarDanceAccessories` |

Привязки экипировки и именованные детали модели участвуют в позиционировании
турели. При правке позиций проверяйте визуальную модель и координаты выстрела.
Тип турели определяется установленным предметом. Общий контроллер управляет
наведением, резервуаром, перезарядкой и синхронизацией. Запас заряда и настройки
сохраняются на предмете экипировки.
Базовая линия баланса природных стад — 2–4 фуума, один страж в охраняемом стаде,
целевая доля охраняемых стад 20 процентов.

## Контракты и кристальная сеть

- `contract/ContractManager` управляет приёмом, таймером, доставкой и выдачей наград.
- `ContractSavedData` хранит прогресс, `crystal/CrystalNetworkData` описывает данные сети. Контрактный груз связан
  с отдельным слотом в `CaterpillarCargo`.
- `contract/CrystalNetwork` выбирает доступные точки сети и маршруты.
- `crystal/CrystalBeaconBlock` занимает два блока. `CrystalBeacon` и адрес
  станции находятся в основании, а взаимодействие с вершиной перенаправляется к основанию.
- `client/CrystalArcRenderer` отображает клиентские дуги между тремя ближайшими
  активными станциями. `crystal/CrystalArcPath` задаёт общую траекторию луча
  и импульсов с вертикальными участками по 10 блоков. Общий вертикальный
  участок у каждого маяка рисуется один раз.
  `contract/CrystalNetworkVisualSyncEvents` передаёт только
  сохранённые позиции активных маяков и не загружает их чанки.
- `contract/CrystalStationAnnouncements` запрашивает ближайшую станцию через индекс
  в `CrystalNetworkData` и посылает игроку стандартный Minecraft Title.
- `menu/` содержит серверные меню. Экраны и элементы HUD находятся в `client/`.
- `data/foom/contract/` и `data/foom/worldgen/` содержат данные контрактов и мира.
- `economy/TradeCatalog` загружает предложения из `data/<namespace>/trade/master/` и
  `data/<namespace>/trade/market/`. Путь файла без расширения задаёт идентификатор предложения.
  Поля `category`, `price` и `result` задают категорию, цену в фумарах (FM) и стек предмета
  в формате Minecraft (`id`, `count`, `components`). `"enabled": false` отключает предложение
  при переопределении файла датапаком. `economy/TradePurchase` рассчитывает списание и выдачу
  в основном инвентаре игрока и применяет их только целиком.
- `menu/TradeMenu` связывает покупку с текущим меню, его торговой точкой и одноразовым
  номером запроса. `TradeNetwork` передаёт серверные предложения и результат покупки.
  `FoomMaster` открывает каталог мастера, а `CrystalTradeTerminalBlock` открывает маркет.
  Терминал занимает два блока с общим направлением. Обе половины открывают
  один маркет, а разрушение одной убирает вторую. `VillageStationPiece`
  размещает обе половины в свободной колонке на платформе станции.
  Экспорт модели и эмиссивной маски выполняет `node blockbench/tools/trade-terminal-export.mjs`.

## Физические дороги

- `road/RoadNetwork` хранит граф поселений, общие для них дорожные стоянки,
  контрольные точки, прогресс строительства и состояние участков в `foom_roads.dat`.
- `RoadConstruction` добавляет до трёх связей на поселение и дозирует поиск и
  укладку. `RoadSearch` учитывает ширину, рельеф, свободную высоту и воду.
  Поиск сохраняет изученные ветви и границу неизвестных участков в `foom_roads.dat`
  и продолжает работу по мере естественной загрузки чанков. В один тик выполняется
  один шаг поиска либо обрабатывается одна точка строительства.
  `maximumLinkDistance` в `foom-roads.toml` по умолчанию равен 3000 блокам.
- `RoadTerrain` разрешает укладку на подтверждённой естественной поверхности
  вне структур, деревень и зоны защиты спавна. Изменение блока в чанке отзывает
  разрешение для колонки. Допустимы естественные склоны, расчистка низкой листвы
  и настил над короткими мелководными участками. Подготовка безопасного прохода
  учитывается отдельно от укладки декоративного покрытия.
- Серверная настройка `automaticConstruction` в `foom-roads.toml` останавливает
  укладку покрытия. Расчёт маршрутов продолжается. Физические дороги хранятся
  отдельно от дуг и телепортации кристальной сети.
- `/foom status [страница]` показывает состояние дорог, караванов и патрулей,
  причины ожидания и количество торговых предложений.

## Торговые караваны

- `caravan/CaravanTravel` выбирает подтверждённые проходимые маршруты в Верхнем мире
  и точки появления рядом с игроками, включая участки между поселениями.
  Наличие декоративного покрытия не требуется. Система ведёт группу по
  контрольным точкам, ограничивает попытки обхода и переводит
  караван на обратный маршрут при угрозе. После стоянки у поселения он выбирает
  следующий маршрут, по возможности с другим пунктом назначения.
- `CaravanTrader` использует модель жителя. Интерфейс `entity/NpcFoomRider`
  передаёт фууму цель. Движение, коллизии и следование сегментов выполняет
  обычная система фуума. Управление игроком остаётся в обработчике ввода всадника.
- `CaravanData` хранит участников, маршрут, прогресс и состояние в
  `foom_caravans.dat`. При переходе в абстрактный режим `CaravanEntities`
  записывает NBT каждого живого участника со снаряжением и снимает сущности с
  мира. UUID и номер поколения записи отсекают старые экземпляры при загрузке.
  В абстрактном режиме караван движется по сохранённой дороге без загрузки чанков.
- `CaravanArrivalEvent` передаёт UUID каравана и поселения и сообщает, было
  ли прибытие абстрактным.
- `CaravanTrader` хранит конкретные стеки, цены и остатки в собственном NBT.
  `CaravanGoods` читает `data/foom/trade/caravan/settings.json`. Ассортимент
  обновляется после прибытия и задержки, записанной в `CaravanData`.
- `entity/BanditRaids` ограничивает число патрулей и сохраняет их сроки
  существования в `foom_bandits.dat`. Патрули выбирают точки из маршрутов
  около игрока или каравана вне буфера поселений. `BanditRider` передаёт цели движения
  через `NpcFoomRider`, а вооружение использует общий контроллер турелей.
  Настройки патрулей находятся в `foom-bandits.toml`.
- `CaravanAttackEvent` публикует факт урона от разбойников. `CaravanData`
  хранит последнее зарегистрированное нападение на активный караван.
- В разделе `[caravans]` файла `foom-roads.toml` настройка `maximumActive`
  задаёт лимит, а `smallWeight`, `mediumWeight` и `guardedWeight` задают
  относительные веса трёх составов. Караваны появляются по правилу
  `doMobSpawning`. Значение `maximumActive = 0` отключает их.

## Кристаллы, стихии и спавн

- `world/WildlifeConfig` задаёт настройки дикой природы.
- `entity/WildlifeReserveSpawner` отвечает за редкий поверхностный спавн.
- `CaterpillarNaturalHerd` размещает стадо и стража в доступных чанках.
- `Crystallix`, `FlyingCrystallix`, `CrystallixVariant` и `CrystallixShard`
  определяют наземные, летающие варианты и снаряд.
  Летающий кристалликс использует одиночный луч. `CrystalBeam` трассирует
  попадания для него и эфирной пушки, а `client/BeamRenderer` отрисовывает оба луча.
- `world/CrystalClusterWorldgen`, `ClusterWorldgenConfig` и
  `FireClusterPlacement` задают генерацию и размещение кристальных друз.
- `AscendedEtherClusterFeature` размещает возвышенную друзу на поверхности
  эндерняка. Тег биомов `foom:outer_end_islands` также задаёт место естественного
  спавна крылатых фуумов. `OuterEndHabitat` проверяет измерение отдельно от тега.

Каменная друза (`foom:earth_cluster`) растёт на камне, мхе или глине в новых пещерах
Верхнего мира. `EarthClusterFeature` проверяет до восьми колонок внутри отобранного чанка.
Частота отбора задаётся параметром `earth.caveChancePerChunk` общей конфигурации друз.
Земляные кристаллы питают каменную пушку (`foom:earth_cannon`), которую также изготавливают
на кристальном верстаке. Контроллер резервирует один кристалл на три залпа. Каждый залп
трассирует пять осколков от `muzzle_center` и суммирует попадания по каждой цели.

Для будущих возвышенных стихийных ядер используйте рецепт обычного верстака
из трёх возвышенных кристаллов и одного обычного ядра той же стихии. Один
кристалл располагается над ядром, два по бокам.

Для новой стихии начните с регистрации блока, осколка и ядра в `CrystalRegistry`.
В `CrystalClusterEffects` задаются свет, звук и частицы. `ElementalClusterBlock`
передаёт эти настройки общему клиентскому `CrystalClusterVisuals`.
Отдельная реализация блока оправдана своей формой, ориентацией или размещением.
Игровые ресурсы добавляйте в соответствующие папки `assets/foom`, добычу и рецепт
в `data/foom/loot_table` и `data/foom/recipe`. Для новой генерации проверяйте
загруженность чанков и запускайте проверку с Sable 2.0.5.

Водяная друза (`foom:water_cluster`) сохраняет крепление и заполнение водой
как у аметистовой друзы. `WaterClusterFeature` после огненных и эфирных друз
пробует разместить водяную друзу в новом чанке Верхнего мира. На океанском
дне нужны два слоя воды. В пещере подходит затопленный пол или каменный берег
рядом с источником под естественным сводом. Чанки со структурами пропускаются.
Частоты, количество проб и диапазон высоты пещер заданы в секции `[water]`
серверного `foom-clusters.toml`.

Правьте [water_cluster.bbmodel](../blockbench/blocks/crystals/water/water_cluster.bbmodel)
и связанный атлас в Blockbench. Чтобы экспортировать правки, выполните из корня проекта:

```powershell
node blockbench/tools/crystal-block-export.mjs blockbench/blocks/crystals/water/water_cluster.bbmodel water_cluster src/main/resources/assets/foom --facing
```

Для пересоздания исходной модели из параметров `water_cluster.json` используйте
`crystal-generator.mjs` с `--no-previews`. Это заменяет ручные правки модели
при явном `--force`. Кристалл, ядро и шлем пока используют модели Minecraft.
Для проверки естественного ландшафта на выделенном сервере используйте
`runClusterSurvey -PclusterSurveyOrder=water` с новым тестовым миром.

Эфирные сапоги, огненная броня и водяной шлем надеваются на игрока. Смотрите `ElementalArmorItem`,
`ElementalArmorEffects` и `ElementalArmorDamageMixin`. Старые предметы в
`MountedEquipment` загружаются в `CaterpillarEquipment` и доступны для извлечения.
Сохраняйте IDs, NBT-ключи и доступ к таким предметам при рефакторинге.

## Ресурсы

| Путь относительно `src/main/resources` | Что искать |
|---|---|
| `assets/foom/anatomy/` | Запечённые детали и крепления существ и турели |
| `assets/foom/models/`, `blockstates/` | Модели и состояния предметов и блоков |
| `assets/foom/textures/` | Атласы существ, экипировки, брони, блоков, предметов |
| `assets/foom/sounds/`, `sounds.json` | Аудиофайлы и словарь событий |
| `assets/foom/lang/` | Русская и английская локализация |
| `data/foom/recipe/` | Рецепты |
| `data/foom/loot_table/` | Добыча блоков и сущностей |
| `data/foom/tags/`, `advancement/` | Теги и открытия рецептов |
| `data/foom/neoforge/`, `worldgen/` | Модификаторы биомов и записи генерации |

### Blockbench

- `blockbench/manifest.json` описывает общую голову, сегмент и связь с базовым атласом.
- `blockbench/studio-catalog.json` перечисляет раздельные модели, атласы и предметы.
- `blockbench/equipment/turret/` хранит модели базовой, огненной и водяной турелей
  и связанные PNG. `importTurretModel` обновляет игровую геометрию, `validateTurretModel`
  сверяет её с исходниками.
- `blockbench/blocks/crystals/` хранит исходные проекты друз и их материалы.
- `blockbench/tools/*.mjs` импортируют, проверяют и собирают игровые ресурсы.
- `blockbench/tools/java/` содержит ModelTools для захвата поз и геометрии.
- Обычная сборка использует готовые игровые ресурсы. Явный импорт — `importFoomArt`.
- Готовые предпросмотры находятся в `blockbench/previews/`.
  Для обновления используйте команды из руководства Blockbench.
- Маркеры и художественный workflow описаны в [руководстве Blockbench](BLOCKBENCH_GUIDE_RU.md).

## Сборка и проверки

Команды выполняются из корня проекта в PowerShell.

```powershell
.\gradlew.bat build
.\gradlew.bat compileGameTestJava
.\gradlew.bat runGameTestServer
.\gradlew.bat checkFoomModelImport
.\gradlew.bat validateFoomModels
.\gradlew.bat previewFoomStudio checkFoomStudioPreviews
.\gradlew.bat validateTurretModel
.\gradlew.bat runClient
```

- `build/libs/foom-<версия>.jar` содержит основной мод.
- `runGameTestServer` запускает все обязательные проверки FOOM. Для турели
  смотрите `CaterpillarEquipmentChecks` и `ElementalTurretChecks`, для танцев — `CaterpillarDanceChecks`,
  для дикой природы и генерации — классы проверок в `entity/` и `world/`.
- Для прогона с Sable 2.0.5 положите его JAR в `build/dev-runs/game-test/mods/`.
  `GameTestPlayers` настраивает каналы мок-клиента до входа игрока в мир, чтобы
  обработчики синхронизации датапаков могли отправить свои пакеты уже при входе.
- `compileGameTestJava` проверяет компиляцию тестов. Результат поведения даёт серверный прогон.
- `RoadNetworkChecks` проверяет дальность, граф, сохранения, мелководье и защиту
  поверхности. `RoadEcologyChecks` проверяет продолжение поиска после загрузки
  чанков, укладку на сгенерированной земле и появление обоих видов встреч на
  рассчитанном маршруте до укладки. `CrystalArcChecks` проверяет стыки, длину
  вертикальных участков, положение импульсов и границы отсечения.
  `CaravanChecks` проверяет поездку, прибытие, смену маршрута, абстрактное
  движение и восстановление снаряжения после выгрузки.
- `runModelProbe` запускает отдельную клиентскую проверку геометрии и анимаций.
- `-PfoomLogLevel=DEBUG -PfoomLogMarkers=REGISTRIES` включает подробную диагностику.
- `-PfoomIdeaDocumentation=true` включает загрузку sources и javadoc при IDEA sync.

## Каталоги запусков и ограничения

- `run/` — постоянная рабочая среда. Используйте её повторно для обычной разработки.
- `build/dev-runs/` — GameTests, пробы и стандартный каталог survey.
  `-PclusterSurveyDir=dev-runs/<имя>` задаёт изолированный каталог относительно `build/`.
- `build/blockbench/` — промежуточные стадии импорта и специальные художественные клиенты.
- `build/diagnostics/` — сохранённые отчёты, эталонные артефакты и замеры.
  Перенесите нужные материалы за пределы `build/` перед полным Gradle `clean`.
- `tools/cleanup-dev.ps1` сначала показывает размер и разрешённые пути.
  Используйте `-Apply` после проверки списка и завершения Minecraft.
  `-Legacy` включает разрешённые исторические артефакты.
  `-ManifestPath build/diagnostics/cleanup.csv` сохраняет список удалённых файлов.
- Диагностика спавна зависит от seed, конфигурации и набора модов.
  GameTests проверяют сервер. Плавность, свет, звук и композицию проверяют в клиенте.
- При правке движения сохраняйте частоту обновления сегментов и сверяйте коллизии.
  Сервер управляет состоянием экипировки, учётом груза, боем и наградами.
