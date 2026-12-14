# FOOM

![Семь стихийных фуумов • Seven elemental fooms](blockbench/elemental_b21_v4/FOOM_V4.png)

**0.9.477-CODEX** · Minecraft Java 1.21.1 · NeoForge 21.1.266 · Java 21 · Pre-1.0

[Русский](#ru) · [English](#en) · [Галерея / Gallery](#gallery) · [Установка / Installation](#install) · [Roadmap](#roadmap)

<a id="ru"></a>
## Живой караван

Магическая катастрофа разорвала связи между деревнями. Кристальные маяки помогают найти поселения, но каждый запечатанный груз всё ещё нужно довезти. Твой первый караван состоит из тебя и одного фуума. На его спине хватит места для груза, если правильно распределить снаряжение по сегментам.

### Первая доставка

1. Открой путеводитель правой кнопкой мыши и получи стартовый комплект. В нём шесть малых магических кристаллов, седло и грузовой модуль.
2. Приручи фуума подходящим кристаллом. Установи седло и модуль. Оставь свободным слот для контрактного груза.
3. Найди деревню через книгу. У жителя нажми **J**, возьми контракт и загрузи груз через меню модуля. Таймер идёт с принятия заказа.
4. Следуй указателю и сдай груз в поселении назначения. За фумары **FM** покупай снаряжение у мастера, книги и припасы в терминале или товары у караванщиков.

**В выпуске CODEX** путеводитель объединяет 11 глав. Стрелки переключают страницы, колесо мыши прокручивает текст и рецепты. Наведи курсор на ингредиент, чтобы увидеть его название. **H** открывает список фуумов, **F8** переключает интерфейс доставки. Клавиши можно переназначить.

### Выбери спутника

Эфир, Огонь, Вода, Земля, Лёд, Молния и Тьма различаются строением тела и врождёнными способностями. Фенотип определяет пропорции и встроенные органы. У фуума есть два слота дополнительных мутаций, стихийный и функциональный. Окрас, рисунок, форма глаз и характер наследуются отдельно. Для разведения двух приручённых взрослых фуумов понадобятся жизненные бутоны.

![Строение головы и шеи • Head and throat anatomy](blockbench/elemental_b21_v4/Throats.png)

Друзы встречаются в разных условиях, от затопленных пещер до открытых высот. Кристаллы нужны для изготовления ядер и питания турелей. Грузовые модули вмещают 10, 16 или 32 ячейки. Распредели по сегментам груз, улучшения и стойки с подходящими гнёздами. В игре есть кристальная, огненная и водяная турели и каменная пушка.

### От тропы к торговой дороге

У мастера открой **Строительство**. Найди зарегистрированного соседа по имени или координатам и начни бесплатную разведку. Другой заказ приостановит предыдущий поиск. После расчёта вноси булыжник, землю, брёвна и FM частями. Взносы общие для обоих концов маршрута.

После оплаты нажми **Начать строительство**. Зодчий выходит от мастерской или с ближайшей подходящей стоянки. Он физически укладывает дорогу и деревянные переходы. Для работ нужны `paidConstruction=true` и `mobGriefing=true`. Если стройка остановилась, проверь причину у мастера или через `/foom status`. Регулярные караваны появляются на завершённых дорогах. Разбойники могут нападать на путешественников и торговцев. Личные контракты доступны до открытия дороги.

> **Ограничение разведки.** Радиус выбора по умолчанию составляет 3000 блоков. В холмистой саванне поиск для расстояний 584, 1084 и 2084 блока не завершился за 90 секунд на направление. Это длительность замера. Получение сметы на сложном рельефе не гарантировано. [Результаты ROADFIX](docs/ROADFIX.md)

<a id="en"></a>
## A living caravan

A magical catastrophe severed the links between settlements. Crystal beacons help you find villages, but someone still has to carry every sealed shipment. Your first caravan is just you and one foom. How much you can carry depends on how you equip its segments.

### Your first delivery

1. Right-click the field guide to claim six small magic crystals, a saddle and a cargo module.
2. Tame a foom with a suitable crystal. Equip the saddle and cargo module, keeping the contract slot free.
3. Find a village through the guide. Press **J** at a villager to accept a contract, then load the shipment through the module menu. The timer starts on acceptance.
4. Follow the marker and deliver the cargo. Spend **FM** on gear at the Foom Master, supplies and books at the terminal, or goods from travelling merchants.

**CODEX** brings 11 chapters to the guide. Turn pages with the arrow keys, scroll text and recipes with the wheel and hover over ingredients for tooltips. **H** lists your fooms. **F8** toggles the delivery display. Controls can be rebound.

### Choose a companion

Ether, Fire, Water, Earth, Ice, Lightning and Darkness have distinct anatomy and innate powers. Phenotype shapes body proportions and built-in organs. The two extra slots hold elemental and functional mutations. Colour, markings, eye shape and temperament are inherited separately. Use life buds to breed two adult fooms you own.

Look for crystal clusters from flooded caves to exposed peaks. Craft cores and power turrets with crystals. Cargo modules provide 10, 16 or 32 storage slots. Balance freight, upgrades and weapon racks across body segments. Match sockets to crystal, fire and water turrets or the earth cannon.

### Build a trade route

Open **Construction** at the master. Find a registered neighbour by name or coordinates and start a free survey. Starting a new survey pauses your previous search. Once a quote is ready, contribute cobblestone, dirt, logs and FM in batches. Both settlements share the project.

Start construction to dispatch the giant earth foom. The Builder sets out from the workshop or a suitable stop, laying pavement and wooden crossings as it travels. Work requires `paidConstruction=true` and `mobGriefing=true`. Check the master or `/foom status` for stoppages. Regular caravans use completed roads. Mounted bandits can attack traders and travellers. Personal contracts are available before a road opens.

> **Survey limitation.** The default selection radius is 3,000 blocks. In a hilly savanna, surveys spanning 584, 1,084 and 2,084 blocks were still running after 90 seconds each. This was the observation window. A viable route is not guaranteed. [ROADFIX test notes in Russian](docs/ROADFIX.md)

<a id="gallery"></a>
## Галерея / Gallery

Игровые кадры из ROADFIX · In-game captures from ROADFIX

| Торговля / Trading | Зодчий / Builder |
| --- | --- |
| ![Master](docs/gallery/roadfix-master.png) | ![Builder](docs/gallery/roadfix-builder.png) |
| **Дорога / Road** | **Караван / Caravan** |
| ![Road](docs/gallery/roadfix-road.png) | ![Caravan](docs/gallery/roadfix-caravan.png) |

<a id="install"></a>
## Установка и сборка / Installation and build

Установи Java 21 и NeoForge 21.1.266 для Minecraft 1.21.1. Помести `foom-0.9.477-CODEX.jar` в папку `mods`, убрав предыдущую версию FOOM. Для сетевой игры используй одинаковую сборку на сервере и клиенте. До версии 1.0 совместимость сохранений не гарантируется. Сделай резервную копию мира.

Install Java 21 and NeoForge 21.1.266 for Minecraft 1.21.1. Replace the previous FOOM JAR in `mods` with `foom-0.9.477-CODEX.jar`. Use matching builds on client and server. Back up worlds before upgrading. Pre-1.0 saves may be incompatible.

[Релизы / Releases](https://github.com/Xadzes/foom-mod/releases) · [Исходники / Source](https://github.com/Xadzes/foom-mod)

Из корня проекта / From the repository root

| Платформа / Platform | Сборка / Build | Результат / Output |
| --- | --- | --- |
| Windows PowerShell | `.\gradlew.bat build` | `build/libs/` |
| Linux / macOS | `./gradlew build` | `build/libs/` |

## Roadmap

**Реализовано / Playable** — описанные выше системы, включая платное строительство и книгу CODEX. / The systems above, including funded roads and the CODEX guide.

**Открытая задача / Known issue** — надёжность разведки на длинных маршрутах. / Long-distance survey reliability.

**Идеи без даты / Undated concepts** — найм караванщиков, походы с несколькими фуумами и передвижная база. Эти идеи пока не входят в игру. / Recruiting caravan crew, travelling with several fooms and a moving base are concepts outside the current build.

[План проекта / Roadmap](docs/ROADMAP.md) · [Архитектура / Architecture](docs/ARCHITECTURE_MAP.md) · [Генетика / Genetics](docs/GENETICS_INTERFACE_455_RU.md) · [Мутации и статус реализации / Mutation status](docs/MUTATIONS_V5_RU.md) · [Модели / Models](blockbench/elemental_b21_v4/README_RU.md)

## Лицензия / License

**All Rights Reserved.** Открытый доступ к исходникам не даёт разрешения на распространение мода или его ресурсов. Public source access does not grant redistribution rights for the mod or its assets. [Лицензия шаблона / Template license](TEMPLATE_LICENSE.txt)
