# FOOM

**A living caravan in a world recovering from a magical apocalypse.**

**Живой караван в мире, пережившем магический апокалипсис.**

![FOOM B2.1 V4 — elemental creature model previews](blockbench/elemental_b21_v4/FOOM_V4.png)

[Русский](#о-проекте) · [English](#about) · [Установка / Installation](#installation) · [Roadmap](#roadmap)

| Minecraft Java | NeoForge | Java | Development version |
| --- | --- | --- | --- |
| 1.21.1 | 21.1.266 | 21 | 0.9.476-ROADFIX |

> Work in progress / Активная разработка. The current version is a pre-1.0 development build, not a finished release.

## 0.9.476-ROADFIX · Разведка и строительство

Исправлены загрузка предложений мастера и терминала при создании мира и проверка mixin при сборке JAR. Команда `/foom status` показывает очередь разведки, состояние дорог, торговлю и последние попытки появления NPC.

**Ограничение длинных маршрутов.** Радиус выбора 3000 блоков не гарантирует проходимый путь. В холмистой саванне для связей 584, 1084 и 2084 блока расчёт не завершился за 90 секунд на каждую. Разведка бесплатна, смета появляется только после найденного пути. [Замеры и условия проверки](docs/ROADFIX.md).

Откройте **Строительство** у мастера фуумов рядом с поселением. В списке доступны все зарегистрированные соседи в радиусе `maximumLinkDistance` (по умолчанию 3000 блоков). Ближайшие идут первыми. Прокручивайте список колесом, ищите по имени или координатам X Z. Выберите деревню и нажмите **Начать разведку**. Она бесплатна. Новый заказ ставит вашу предыдущую разведку на паузу. Её можно продолжить или отменить до получения сметы. Если безопасного пути нет, мастер покажет причину.

После разведки откроется смета. Выберите проект и нажимайте строки материалов. Каждый взнос забирает из основного инвентаря не больше остатка по смете. Подходят булыжник, земля, брёвна и FM. Смета общая для обеих деревень.

Когда заказ оплачен, нажмите **Начать строительство**. Зодчий выходит рядом с мастерской. Если свободного ровного подхода нет, он начинает со стоянки на окраине. Координаты появятся в чате. Пока в Верхнем мире есть игрок, разведчик и Зодчий временно загружают только участки рядом с работами. Сопровождение не требуется. Если работа остановилась, причина и координаты видны в меню и через `/foom status`. После устранения препятствия работа продолжится автоматически. Укладка требует `paidConstruction=true` и `mobGriefing=true`. Регулярные караваны доступны после проверки пути. Обычные контракты можно выполнять и до открытия дороги.

**Roadbuilders.** At a settlement's Foom Master, choose Construction, scroll or search for a registered neighbour, request a free survey and contribute cobblestone, dirt, logs and FM in batches. Start the funded project to dispatch the giant earth foom. Survey and construction use temporary chunk tickets and pause when the Overworld is empty. Unsafe terrain stops work. Only finished, checked routes admit regular caravans.

## О проекте

**FOOM** — приключенческий техномагический мод о путешествиях, живом транспорте, торговле, генетике и выживании.

Когда маги нарушили целостность мира, магия вырвалась наружу. Катастрофу удалось остановить ценой огромных жертв, а магическая энергия оказалась заключена в кристаллах. Теперь поселения выживают среди опасной природы, а их связывают курьеры и караваны верхом на огромных существах — фуумах.

Фуум — не машина. Это живой спутник со своим внешним видом, характером, наследственными признаками, возможностями и ограничениями. Его можно приручить, оснастить грузовыми модулями и вооружением, выращивать потомство и подбирать под собственный стиль путешествий.

Главная идея проекта — свобода, любопытство, привязанность к своему спутнику и удовольствие от постепенного развития. Доставки дают повод отправиться в путь, но путешествие само по себе должно быть увлекательным.

### Что уже есть в игре

- **Живой транспорт:** сегментированные фуумы, приручение, верховая езда, выносливость и специализированные формы передвижения.
- **Генетика и индивидуальность:** наследование признаков, разведение, мутации, окрасы, темперамент и различия в анатомии.
- **Модульное оборудование:** грузовые отсеки, оружие и улучшения передвижения.
- **Контракты и торговля:** доставки между деревнями, навигация, награды в фумарах, Мастер фуумов и торговые терминалы.
- **Кристальная сеть:** станции поселений, маяки и перемещение между подходящими активными станциями.
- **Живой мир:** NPC-караваны, дороги, бандиты, костяные стражи, наземные и летающие кристалликсы.
- **Техномагия:** природные кристаллические друзы, ядра, кристальный верстак, строительные материалы и стихийное вооружение.

### Семь стихий

| Стихия | Художественная идентичность |
| --- | --- |
| 🔮 Эфир | Пространство, парящие кристаллы и невесомость |
| 🔥 Огонь | Вулканический панцирь и магматические органы |
| 💧 Вода | Жабры, плавные формы и водная адаптация |
| 🪨 Земля | Слоистая порода и каменные мандибулы |
| ❄️ Лёд | Ледяные пластины и широкие ласты |
| ⚡ Молния | Биоэлектрические органы и ломаные энергетические линии |
| 🌑 Тьма | Маскировочные ткани и теневые структуры |

Семь стихийных моделей B2.1 V4 работают в клиенте. В [каталоге V5](docs/MUTATIONS_V5_CATALOG_RU.md) 61 позиция, включая художественные проекты. Клиент загружает 15 модулей, в том числе врождённые дуги Молнии и бомбардира. [Галерея](blockbench/mutations_v5/index.html) · [Проверки и ограничения](docs/MUTATIONS_V5_RU.md).

![Throat anatomy of elemental fooms](blockbench/elemental_b21_v4/Throats.png)

[Галерея моделей и техническое описание V4](blockbench/elemental_b21_v4/README_RU.md) · [Сравнение итераций](blockbench/elemental_b21_v4/Comparison.png) · [Дополнительные ракурсы](blockbench/elemental_b21_v4/Views.png)

### Как начать

Откройте внутриигровой путеводитель FOOM, получите стартовый комплект, найдите дикого фуума и приручите его подходящим магическим кристаллом. Установите седло и грузовой модуль, найдите деревню и возьмите первый контракт. Добывайте ресурсы, улучшайте своего спутника и отправляйтесь дальше.

---

## About

**FOOM** is a technomagical adventure mod about exploration, companionship, logistics, breeding and combat in a world recovering from a magical catastrophe.

Magic has crystallized into the matter of the world. Settlements rely on couriers and caravans riding giant caterpillar-like creatures called **fooms**. Every foom is a living companion as well as a modular vehicle, with inherited traits, individual appearance and specialized capabilities.

The central loop is simple: prepare a foom, explore, deliver cargo, trade, discover resources and improve your equipment. Contracts are a reason to travel, not the only reason to play.

### Current gameplay

- Taming, riding, stamina, specialized movement, breeding and inherited traits.
- Segment-mounted cargo, weapons and traversal upgrades.
- Village contracts, delivery navigation, fumars, trade and the Crystal Network.
- NPC caravans, physical roads, mounted bandits, Bone Guardians and Crystallixes.
- Crystal deposits, crafting, elemental cores, decorative blocks and mounted weapons.

### Elemental art direction

All seven elemental B2.1 V4 bodies render in the client. The V5 catalogue includes 61 entries at different stages of development. The client loads 15 modules including the innate lightning arcs and the bombardier.

The current registered natural cluster families include Ether, Fire, Water, Earth, Ice, Lightning, Darkness and the special Ascended Ether. The mounted weapon system includes the Crystal Turret, fire, water and earth weapons.

## Roadmap

Historical milestones and development plans. The current build is 0.9.476-ROADFIX.

| Milestone | Scope |
| --- | --- |
| 0.9.100-REMODEL | Seven elemental creature model packages and visual redesign work |
| 0.9.200-CRYSTALS | Redesign existing crystal deposits; complete the seven elemental crystal families |
| 0.9.300-ARMAMENT | Redesign existing turrets, expand elemental weapons and improve their interfaces |
| 0.9.400-CIVILIZATION | Resource delivery contracts, player-driven road construction and giant builder fooms |
| Beyond | Caravan development, laboratories, deeper settlement systems, major encounters and balancing |

The long-term vision is a world that visibly recovers through the player's journeys and contributions. The project is inspired by the freedom of road adventures and the pleasure of discovering a world at your own pace.

## Installation

**Requirements:** Minecraft Java Edition 1.21.1, NeoForge 21.1.266 and Java 21.

If a compatible JAR is available, place it in the Minecraft instance's `mods` directory. For multiplayer, use the same compatible mod build on the client and server.

[GitHub releases](https://github.com/Xadzes/foom-mod/releases) · [Latest source](https://github.com/Xadzes/foom-mod/tree/main)

If no downloadable JAR is published, build from source:

```bash
git clone https://github.com/Xadzes/foom-mod.git
cd foom-mod
./gradlew build
```

On Windows use `gradlew.bat build`. The built mod is in `build/libs/`.

Back up existing worlds before updating. Pre-1.0 builds may introduce incompatible changes.

## Development

Java 21 · NeoForge ModDevGradle · Blockbench · custom geometry and asset tools.

| Command (Windows) | Purpose |
| --- | --- |
| `gradlew.bat build` | Compile and package |
| `gradlew.bat runClient` | Launch a development client |
| `gradlew.bat runServer` | Launch a development server |
| `gradlew.bat runGameTestServer` | Run automated Minecraft GameTests |

On Linux/macOS, replace `gradlew.bat` with `./gradlew`.

| Directory | Contents |
| --- | --- |
| [src/main](src/main) | Gameplay code and runtime resources |
| [src/gameTest](src/gameTest) | Automated gameplay tests |
| [blockbench](blockbench) | Editable models, textures and asset tooling |
| [docs](docs) | Design and technical documentation |

See [Architecture map](docs/ARCHITECTURE_MAP.md), [Blockbench guide](docs/BLOCKBENCH_GUIDE_RU.md), [Crystal effects](docs/ELEMENTAL_CRYSTAL_EFFECTS.md) and [Project vision](docs/ROADMAP.md). Some design documents describe historical versions; use the current source for implementation status.

## Feedback & license

FOOM is developed by [Xadzes](https://github.com/Xadzes). Bug reports and feedback are welcome in [Issues](https://github.com/Xadzes/foom-mod/issues). Include the mod version, Minecraft/NeoForge version, reproduction steps and relevant logs when reporting a bug.

The mod declares **All Rights Reserved** in its metadata. Public source visibility does not grant permission to redistribute the mod or its assets. The template's own license is preserved in [TEMPLATE_LICENSE.txt](TEMPLATE_LICENSE.txt).

*It's a dream.*
