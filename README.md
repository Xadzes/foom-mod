# FOOM

![Семь стихийных фуумов • Seven elemental fooms](blockbench/elemental_b21_v4/FOOM_V4.png)

**0.9.5** · Minecraft Java 1.21.1 · NeoForge 21.1.266 · Java 21 · Pre-1.0

[Русский](#ru) · [English](#en) · [Галерея / Gallery](#gallery) · [Установка / Installation](#install) · [Roadmap](#roadmap)

<a id="ru"></a>
## Живой караван

Магическая катастрофа разорвала связи между деревнями. Кристальные маяки помогают найти поселения, но каждый запечатанный груз всё ещё нужно довезти. Твой первый караван состоит из тебя и одного фуума. На его спине хватит места для груза, если правильно распределить снаряжение по сегментам.

### Что нового в 0.9.5

- **Спутники.** Девять новых реакций со звуками. Покажи фууму живую листву или бутон жизни, вернись после разлуки или понаблюдай за парой во время привала. Характер влияет на выбор реакции, а у каждого фуума свой голос.
- **Торговый двор.** Обычный фуум стоит **50 FM**, редкий **150 FM**, мегаредкий **300 FM**. Нажми ПКМ по фууму в стойле, затем в течение 30 секунд нажми ПКМ по его торговцу. После оплаты спутник уже приручён.
- **В пути.** Новые знаки отмечают отправителя и получателя, компас помогает держать курс. У караванщиков, разбойников, Зодчего, костяных стражей и трёх видов кристалликсов появились отдельные звуки.
- **Строительство и защита.** Заказывай дорогу через отдельный терминал, наблюдай за летающим Зодчим и выбирай из 21 орудия. Для базы доступны кристаллические блоки, кирпичи и стихийные лампы.

[История изменений](CHANGELOG.md) · [Инженерные работы и ограничения](docs/CIVIL_ENGINEERING_RU.md)

### Первая доставка

1. Открой путеводитель правой кнопкой мыши и получи стартовый комплект. В нём шесть малых магических кристаллов, седло и грузовой модуль.
2. Приручи фуума подходящим кристаллом. Установи седло и модуль. Оставь свободным слот для контрактного груза.
3. Найди деревню через книгу. У жителя нажми **J**, возьми контракт и загрузи груз через меню модуля. Таймер идёт с принятия заказа.
4. Следуй указателю и сдай груз в поселении назначения. За фумары **FM** покупай снаряжение у мастера, книги и припасы в терминале или товары у караванщиков.

Путеводитель объединяет 11 глав. Стрелки переключают страницы, колесо мыши прокручивает текст и рецепты. Наведи курсор на ингредиент, чтобы увидеть его название. **H** открывает список фуумов, **F8** переключает интерфейс доставки. Клавиши можно переназначить.

### Выбери спутника

Эфир, Огонь, Вода, Земля, Лёд, Молния и Тьма различаются строением тела и врождёнными способностями. Фенотип определяет пропорции и встроенные органы. У фуума есть два слота дополнительных мутаций, стихийный и функциональный. Окрас, рисунок, форма глаз и характер наследуются отдельно. Для разведения двух приручённых взрослых фуумов понадобятся жизненные бутоны.

![Строение головы и шеи • Head and throat anatomy](blockbench/elemental_b21_v4/Throats.png)

Друзы встречаются в разных условиях, от затопленных пещер до открытых высот. Из кристаллов изготавливают ядра и боеприпасы. Грузовые модули вмещают 10, 16 или 32 ячейки. Распредели по сегментам груз, улучшения и стойки с подходящими гнёздами. В арсенале 21 орудие семи стихий.

### От тропы к торговой дороге

Открой **дорожный терминал** во дворе мастерской. В старых поселениях его можно скрафтить и поставить в пределах 160 блоков от центра. Найди зарегистрированного соседа по имени или координатам и начни бесплатную разведку. Сервер делит время между заказами. Разведку можно приостановить вручную. После расчёта вноси булыжник, землю, брёвна и FM частями. Взносы общие для обоих концов маршрута.

После оплаты нажми **Начать строительство**. Летающий Зодчий отправится к началу трассы. Он расчищает лес, делает выемки и насыпи, прокладывает освещённые тоннели и возводит мосты с опорами. Перед открытием проверяет всю трассу. Для работ нужны `paidConstruction=true` и `mobGriefing=true`. Если стройка остановилась, проверь причину в дорожном терминале или через `/foom status`. Регулярные караваны появляются на завершённых дорогах. Разбойники могут нападать на путешественников и торговцев. Личные контракты доступны до открытия дороги.

> **Инженерный проект.** После обновления выберите маршрут заново, если раньше он был недоступен. Подробности отказа прокручиваются колёсиком над правой панелью. В смете видны длина трассы, мосты, тоннели, объём выемки и насыпи. По умолчанию доступны деревни в радиусе 3000 блоков. Генерация чанков увеличивает время разведки. Защищённые зоны и сложные подходы могут исключить маршрут. [Настройки, замеры и ограничения](docs/CIVIL_ENGINEERING_RU.md)

<a id="en"></a>
## A living caravan

A magical catastrophe severed the links between settlements. Crystal beacons help you find villages, but someone still has to carry every sealed shipment. Your first caravan is just you and one foom. How much you can carry depends on how you equip its segments.

### What's new in 0.9.5

- **Companions.** Nine new reactions have their own sounds. Hold living foliage or a life bud, return after a trip, or watch two fooms meet at a rest stop. Temperament influences behaviour, and voices vary by individual.
- **Village stables.** A common foom costs **50 FM**, a rare one **150 FM**, and a mega-rare one **300 FM**. Right-click a foom in its stall, then right-click its merchant within 30 seconds. Your new companion comes tamed.
- **On the road.** New markers identify senders and recipients, and a compass guides deliveries. Caravan traders, bandits, the Builder, bone guardians and three Crystallix variants have distinct sounds.
- **Construction and defence.** Commission roads at a dedicated terminal, watch the flying Builder at work and choose from 21 weapons. Decorate your base with crystal blocks, bricks and elemental lamps.

### Your first delivery

1. Right-click the field guide to claim six small magic crystals, a saddle and a cargo module.
2. Tame a foom with a suitable crystal. Equip the saddle and cargo module, keeping the contract slot free.
3. Find a village through the guide. Press **J** at a villager to accept a contract, then load the shipment through the module menu. The timer starts on acceptance.
4. Follow the marker and deliver the cargo. Spend **FM** on gear at the Foom Master, supplies and books at the terminal, or goods from travelling merchants.

The field guide has 11 chapters. Turn pages with the arrow keys, scroll text and recipes with the wheel and hover over ingredients for tooltips. **H** lists your fooms. **F8** toggles the delivery display. Controls can be rebound.

### Choose a companion

Ether, Fire, Water, Earth, Ice, Lightning and Darkness have distinct anatomy and innate powers. Phenotype shapes body proportions and built-in organs. The two extra slots hold elemental and functional mutations. Colour, markings, eye shape and temperament are inherited separately. Use life buds to breed two adult fooms you own.

Look for crystal clusters from flooded caves to exposed peaks. Use crystals to craft cores and ammunition. Cargo modules provide 10, 16 or 32 storage slots. Balance freight, upgrades and weapon racks across body segments. Choose from 21 weapons across seven elements.

### Build a trade route

Use the **Road Terminal** in the workshop courtyard. In existing villages, craft one and place it within 160 blocks of the settlement centre. Find a registered neighbour by name or coordinates and start a free survey. Surveys share a server budget and can be paused individually. Once a quote is ready, contribute cobblestone, dirt, logs and FM in batches. Both settlements share the project.

Start construction to dispatch the flying Builder. It clears vegetation, grades the road, bores lit tunnels and builds supported bridges. The route opens after a physical inspection. Work requires `paidConstruction=true` and `mobGriefing=true`. Check the road terminal or `/foom status` for stoppages. Regular caravans use completed roads. Mounted bandits can attack traders and travellers. Personal contracts are available before a road opens.

> **Engineering survey.** Select previously rejected routes again after upgrading. Scroll over the right panel to read the full survey report. The quote shows route length, bridges, tunnels, excavation and fill. The default range is 3,000 blocks. Chunk generation takes extra time. Protected areas and difficult approaches can prevent a route. [Configuration and benchmarks in Russian](docs/CIVIL_ENGINEERING_RU.md)

<a id="gallery"></a>
## Галерея / Gallery

Архивные кадры ROADFIX показывают прежнего наземного Зодчего. В 0.9.5 он летает. / These ROADFIX screenshots show the earlier ground-based Builder. The Builder flies in 0.9.5.

| Торговля / Trading | Зодчий / Builder |
| --- | --- |
| ![Master](docs/gallery/roadfix-master.png) | ![Builder](docs/gallery/roadfix-builder.png) |
| **Дорога / Road** | **Караван / Caravan** |
| ![Road](docs/gallery/roadfix-road.png) | ![Caravan](docs/gallery/roadfix-caravan.png) |

<a id="install"></a>
## Установка и сборка / Installation and build

Установи Java 21 и NeoForge 21.1.266 для Minecraft 1.21.1. Помести `foom-0.9.5.jar` в папку `mods`, убрав предыдущую версию FOOM. Для сетевой игры используй одинаковую сборку на сервере и клиенте. До версии 1.0 совместимость сохранений не гарантируется. Сделай резервную копию мира.

Install Java 21 and NeoForge 21.1.266 for Minecraft 1.21.1. Replace the previous FOOM JAR in `mods` with `foom-0.9.5.jar`. Use matching builds on client and server. Back up worlds before upgrading. Pre-1.0 saves may be incompatible.

[Релизы / Releases](https://github.com/Xadzes/foom-mod/releases) · [Исходники / Source](https://github.com/Xadzes/foom-mod)

Из корня проекта / From the repository root

| Платформа / Platform | Сборка / Build | Результат / Output |
| --- | --- | --- |
| Windows PowerShell | `.\gradlew.bat build` | `build/libs/` |
| Linux / macOS | `./gradlew build` | `build/libs/` |

## Roadmap

**Реализовано / Playable** — торговый двор, контракты, платные дороги, караваны и 21 орудие. / Village stables, contracts, funded roads, caravans and 21 weapons.

**Открытая задача / Known issue** — надёжность разведки на длинных маршрутах. / Long-distance survey reliability.

**Идеи без даты / Undated concepts** — найм караванщиков, походы с несколькими фуумами и передвижная база. Эти идеи пока не входят в игру. / Recruiting caravan crew, travelling with several fooms and a moving base are concepts outside the current build.

[План проекта / Roadmap](docs/ROADMAP.md) · [Архитектура / Architecture](docs/ARCHITECTURE_MAP.md) · [Генетика / Genetics](docs/GENETICS_INTERFACE_455_RU.md) · [Мутации и статус реализации / Mutation status](docs/MUTATIONS_V5_RU.md) · [Модели / Models](blockbench/elemental_b21_v4/README_RU.md)

## Лицензия / License

**All Rights Reserved.** Открытый доступ к исходникам не даёт разрешения на распространение мода или его ресурсов. Public source access does not grant redistribution rights for the mod or its assets. [Лицензия шаблона / Template license](TEMPLATE_LICENSE.txt)
