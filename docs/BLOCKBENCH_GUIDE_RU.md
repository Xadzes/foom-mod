# FOOM в Blockbench

Для работы нужны Blockbench 5.x, JDK 21 и Node.js в PATH. Открывайте модели через **File → Open Model**. Сохраняйте структуру папок проекта, чтобы Blockbench находил связанные PNG.

## Каталог моделей

В столбце «В игре» указано, какой путь использует Minecraft после импорта. Основные пути также перечислены в [машиночитаемом каталоге](../blockbench/studio-catalog.json).

| Что редактировать | Исходник Blockbench | В игре |
| --- | --- | --- |
| Голова, оболочки головы и сегмента, нижняя часть, обычные лапы и усики, круглые глаза, рот, жвалы и их опорные точки | [foom_base.bbmodel](../blockbench/assemblies/foom_base.bbmodel) | `land.json`, исходник общего тела. Длина, число и масштаб сегментов определяются фенотипом |
| Узкие, овальные, прикрытые и асимметричные глаза | [alternate.bbmodel](../blockbench/cosmetics/eyes/alternate.bbmodel) | `face.json`, группы `NARROW`, `OVAL`, `HOODED`, `ASYMMETRIC`. Посадка берётся из общих глазниц базовой головы |
| Удлинённые передние и задние лапы бегуна | [runner.bbmodel](../blockbench/anatomy/legs/runner.bbmodel) | `foom.json`, четыре группы с голенью. Итоговая посадка берётся от креплений обычных лап |
| Горло, сопло, обод и светящийся элемент бомбардира | [bombardier_nozzle.bbmodel](../blockbench/phenotypes/bombardier_nozzle.bbmodel) | `face.json`, сопло встаёт на `mouth_anchor` |
| Длинные усики, боковые шипы, костяной визор, гребни и кристаллические рога | [Усики](../blockbench/cosmetics/antennae/long.bbmodel), [шипы](../blockbench/cosmetics/spikes/side.bbmodel), [визор](../blockbench/cosmetics/decorations/bone_visor.bbmodel), [гребни](../blockbench/cosmetics/decorations/crests.bbmodel), [рога](../blockbench/cosmetics/decorations/crystal_horns.bbmodel) | `traits.json`. Гребни сгруппированы по месту и сочетаниям с оборудованием |
| Светящиеся пятна, полосы, кольца, крапины и асимметричный рисунок | [markings.bbmodel](../blockbench/cosmetics/decorations/markings.bbmodel) | `markings.json`. В раскрывающемся дереве можно выбрать рисунок |
| Пластины брони, жабры, плавники, крылья и каркас крыльев | [Броня](../blockbench/phenotypes/armor.bbmodel), [жабры](../blockbench/phenotypes/gills.bbmodel), [плавники](../blockbench/phenotypes/fins.bbmodel), [крылья](../blockbench/phenotypes/wings.bbmodel) | `organs.json`, отдельные группы сторон |
| Клешни, антенны сканера и их светящиеся кончики, электрические шипы, прыжковый хвост, симбионт и поверхности камуфляжа | [Клешни](../blockbench/mutations/front_claws.bbmodel), [сканер](../blockbench/mutations/scanner.bbmodel), [шипы](../blockbench/mutations/electric_spines.bbmodel), [хвост](../blockbench/mutations/spring_tail.bbmodel), [симбионт](../blockbench/mutations/symbiont.bbmodel), [камуфляж](../blockbench/mutations/camouflage.bbmodel) | `organs.json`. Копательные жвалы используют группы общей головы и масштабирование вокруг рта |
| Костяной страж, его голова, орбиты, челюсть, ноги, панцирь, перья, сегмент и семь сочленений хвоста | [bone_guardian.bbmodel](../blockbench/creatures/bone_guardian.bbmodel) | `guardian.json`. Обе окраски используют общую геометрию |
| Наземный ближний, наземный дальний и летающий кристалликсы, ноги, челюсть, пластины и трещины, кристаллы и глаза | [crystallix.bbmodel](../blockbench/creatures/crystallix.bbmodel) | `crystallix.json`, группы `melee_crystal` и `ranged_crystals`. Летающий использует дальний набор |
| Седло с ремнями и пряжками. Основа, рама и крепления грузовых модулей | [Седло](../blockbench/equipment/saddles/foom_saddle.bbmodel), [грузовой модуль](../blockbench/equipment/cargo/module.bbmodel) | `foom.json`. Деревянный, железный и алмазный модули используют одну геометрию с тремя палитрами |
| Кристальная турель | [foom_turret.bbmodel](../blockbench/equipment/turret/foom_turret.bbmodel) | Действующий отдельный импорт `turret.json`. Источник включает платформу, голову, стволы, индикаторы и маркеры |
| Объёмный снаряд костяного стража | [guardian_shard.bbmodel](../blockbench/equipment/weapons/guardian_shard.bbmodel) | `guardian_shard.json`, сердечник и след |
| Пожиратель деревьев, водные и лавовые ходоки, перьевой планер, крылья Икара | [Пожиратель](../blockbench/equipment/upgrades/tree_eater.bbmodel), [водные](../blockbench/equipment/upgrades/water_walkers.bbmodel), [лавовые](../blockbench/equipment/upgrades/lava_walkers.bbmodel), [планер](../blockbench/equipment/upgrades/feather_glider.bbmodel), [крылья](../blockbench/equipment/upgrades/icarus_wings.bbmodel) | Проекты для покраски связанных PNG. Выдавливание силуэта выполняет Minecraft через `minecraft:item/generated` |
| Предметные визуалы снарядов | [Кристалл FOOM](../blockbench/equipment/weapons/foom_crystal.bbmodel), [малый кристалл](../blockbench/equipment/weapons/small_magic_crystal.bbmodel) | Проекты для покраски PNG. Предметная модель концентрированного кристалла наследует ванильный осколок эха |

Папка `blockbench/previews` содержит производные сборки. Открывайте их, чтобы посмотреть полный силуэт. Правки вносите в исходники из таблицы. Старые проекты турели в `blockbench/assemblies` и старый проект кристалликса в `src/main/resources/assets/foom/textures/entity` оставлены как архивные материалы. Сборка игры использует только указанные в таблице источники и созданные из них игровые ресурсы.

### Сборки в нейтральной позе

- [Наземный](../blockbench/previews/phenotypes/land.bbmodel), [бегун](../blockbench/previews/phenotypes/sprinter.bbmodel), [водный](../blockbench/previews/phenotypes/aquatic.bbmodel), [летающий](../blockbench/previews/phenotypes/flying.bbmodel), [бронированный](../blockbench/previews/phenotypes/armored.bbmodel) и [бомбардир](../blockbench/previews/phenotypes/bombardier.bbmodel). Стандартная лесная окраска, без дополнительных мутаций и экипировки, с количеством сегментов выбранного фенотипа.
- [Костяной страж Ash](../blockbench/previews/creatures/bone_guardian_ash.bbmodel) и [Slate](../blockbench/previews/creatures/bone_guardian_slate.bbmodel). В сборке хвост разложен в исходной игровой позе.
- Кристалликсы [ближний](../blockbench/previews/creatures/crystallix_melee.bbmodel), [дальний](../blockbench/previews/creatures/crystallix_ranged.bbmodel) и [летающий](../blockbench/previews/creatures/crystallix_flying.bbmodel).

Предпросмотры собраны из кадров игровых рендереров. В них сохранены исходные UV, порядок граней и нейтральная окраска. Время суток, свет мира и анимация остаются частью игрового просмотра.

## Как править

1. Для общей головы откройте `foom_base.bbmodel` и раскройте `root → head`. Для оболочки сегмента раскройте `root → segment → segment_shell`. Обычные лапы находятся в `left_feet` и `right_feet`, у каждой есть группы `front` и `rear`. Для круглого глаза сохраняйте путь `ROUND → left/right → socket → lens`.
2. Для другого глаза откройте `alternate.bbmodel`. Включите показ нужной группы. Редактируйте геометрию и вложенные pivots глазницы и линзы. Для вращения всего глаза используется крепление общей головы. Для новой позы стопы бегуна редактируйте базовые крепления лап, а форма удлинённой лапы и голени находится в отдельном исходнике.
3. Для органа, украшения или модуля меняйте кубы внутри существующей именованной группы. Сохраняйте имена, иерархию, пустые маркеры и размеры атласа. Кнопка видимости в Outliner помогает переключать варианты. У костяного стража положение звеньев хвоста задаёт процедурная цепочка. Откройте его сборку из `previews` для оценки результата.
4. Для покраски откройте вкладку **Paint** и сохраните связанный PNG из панели **Textures**. Для базы это `blockbench/textures/bodies/caterpillar.png`. Остальные источники используют PNG, на который ссылается модель. Несколько деталей могут пользоваться одним участком атласа.
5. Выберите команду импорта по типу правки и после неё пересоберите предпросмотр.

```powershell
# Общая база
.\gradlew.bat importFoomModels validateFoomModels

# Модели из studio-catalog.json, кроме itemProjects
.\gradlew.bat bakeFoomStudio validateFoomStudioBake

# Кристальная турель
.\gradlew.bat importTurretModel

# Изменили силуэт PNG улучшения или предметного снаряда
.\gradlew.bat previewFoomStudioItems checkFoomStudioItems

# Пересобрать фигуры и открыть игровую проверку
.\gradlew.bat previewFoomStudio checkFoomStudioPreviews
.\gradlew.bat build runGameTestServer
.\gradlew.bat runClient
```

Сопоставьте сборку с движущимся фуумом в тестовом мире. В первую очередь проверьте шов между сегментами на повороте, суставы лап, наложение боевых деталей на панцирь и размещение оборудования. Сравните длину и размеры взрослого фуума и детёныша. Математические проверки сравнения с 0.7.7c запускаются командами `checkFoomGeometryParity` и `checkFoomStudioParity`. После намеренной художественной правки отличия от исходного эталона ожидаемы. Для сверки соответствия текущему исходнику используйте `validateFoomModels` или `validateFoomStudioBake`.

## Границы текущего импорта

- Сборочный импорт читает вложенные группы, pivots, повороты групп и кубы с полным per-face UV без поворота граней. Сетки, Box UV, поворот отдельного куба, масштабирование групп, произвольные способы наложения UV и дополнительные атласы на одном компоненте требуют отдельной поддержки. Текущие модели не упрощались для обхода этих ограничений. Для турели остаётся её существующий Box UV-путь.
- Поддерживаются прежние эмиссивные и прозрачные слои через существующие каналы отрисовки. Новая произвольная emissive-маска и импорт анимационных клипов пока недоступны. Игровые палитры материалов, прозрачность, свечение, луч турели, частицы и процедурные анимации остаются в действующих рендерах. На этапе D переносилась их опорная геометрия.
- Перемещение узла, чей transform вычисляется процедурно, требует учесть крепление. Это касается внешнего pivot альтернативного глаза, корня лапы бегуна, хвоста стража и размещения оборудования. В массивных кристаллах ближнего кристалликса прежний постоянный масштаб зафиксирован в координатах самих кубов вокруг того же pivot.
- У улучшений и малых предметных снарядов итоговая форма зависит от прозрачности PNG. Изменение кубов или сетки в таком проекте пока не влияет на геометрию в игре. У предметов, наследующих ванильное седло, бочку, металлический или алмазный блок и осколок эха, инвентарная геометрия остаётся у родительских моделей Minecraft. Установленное оборудование из таблицы использует собственную геометрию FOOM.
- Проверка турели остаётся проверкой её действующего импорта. Она не проверяет совпадение визуальных точек стволов с координатами серверного луча. Унификация этих преобразований и расширение импортёра относятся к этапу E.

## Проверки переноса

Эталон игровой геометрии снят с версии 0.7.7c. Сравнение исходников и игровой отрисовки подтвердило совпадение 20 664 перенесённых вершин, включая UV, нормали, положение после поворотов и порядок обхода граней. В общей базе отдельно совпали 4560 вершин. В автоматической клиентской пробе один куб головы и один куб седла смещены на 0,25 модельного пикселя во временном ресурс-паке. Клиент применил и затем откатил изменения всех 48 затронутых вершин. Сборка прошла, GameTests прошли 128 из 128. Ручного осмотра в Blockbench и в игровом мире эта проверка не включает. Локальный журнал прогона хранится в `build/architecture-stage-d/05-final.log`.
