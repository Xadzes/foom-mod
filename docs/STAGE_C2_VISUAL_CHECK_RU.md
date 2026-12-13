# FOOM 0.9.0 Stage C.2 — визуальная проверка

Запускайте команды по одной на свободном месте в тестовом мире. Они используют текущие имена NBT. `NoAI:1b` удерживает фуума рядом для осмотра. Для проверки движения включите ИИ и осмотрите фуума на повороте, на уклоне и во время действия способности.

## Стихийные органы

Команды с `Form:"LAND"` показывают орган в самостоятельном стихийном слоте. Последняя команда показывает врождённые крылья возвышенного Эфира. У естественного водного фенотипа `Form:"AQUATIC"` жабры и ласты по-прежнему присутствуют вместе.

```mcfunction
/summon foom:caterpillar ~ ~ ~ {NoAI:1b,Variant:"eclipse",VisualTraits:[],SegmentCount:3,MaxSegments:3,Genome:{Element:"FIRE",Form:"LAND",Mutations:{ELEMENTAL:"BOMBARDIER"}}}
/summon foom:caterpillar ~ ~ ~ {NoAI:1b,Variant:"turquoise",VisualTraits:[],SegmentCount:3,MaxSegments:3,Genome:{Element:"WATER",Form:"LAND",Mutations:{ELEMENTAL:"GILLS"}}}
/summon foom:caterpillar ~ ~ ~ {NoAI:1b,Variant:"forest",VisualTraits:[],SegmentCount:3,MaxSegments:3,Genome:{Element:"WATER",Form:"LAND",Mutations:{ELEMENTAL:"FINS"}}}
/summon foom:caterpillar ~ ~ ~ {NoAI:1b,Variant:"amethyst",VisualTraits:[],SegmentCount:3,MaxSegments:3,Genome:{Element:"EARTH",Form:"LAND",Mutations:{ELEMENTAL:"ARMOR"}}}
/summon foom:caterpillar ~ ~ ~ {NoAI:1b,Variant:"sand",VisualTraits:[],SegmentCount:3,MaxSegments:3,Genome:{Element:"EARTH",Form:"LAND",Mutations:{ELEMENTAL:"DIGGING_JAWS"}}}
/summon foom:caterpillar ~ ~ ~ {NoAI:1b,Variant:"azure",VisualTraits:[],SegmentCount:4,MaxSegments:4,Genome:{Element:"LIGHTNING",Form:"LAND",Mutations:{ELEMENTAL:"ELECTRIC_SPINES"}}}
/summon foom:caterpillar ~ ~ ~ {NoAI:1b,Variant:"twilight",VisualTraits:[],SegmentCount:4,MaxSegments:4,Genome:{Element:"DARKNESS",Form:"LAND",Mutations:{ELEMENTAL:"CAMOUFLAGE"}}}
/summon foom:caterpillar ~ ~ ~ {NoAI:1b,Variant:"obsidian",VisualTraits:[],Genome:{Element:"ETHER",Lineage:"ASCENDED_ETHER",Form:"FLYING"}}
```

## Нестихийные органы

По порядку идут лапы бегуна, прыгательный хвост, боевые передние лапки, сканер, светящиеся усики, кристалл и меховое ложе. У фуума со сканером длинные усики показывают, как сканер ставится на концы вместо обычных наконечников.

```mcfunction
/summon foom:caterpillar ~ ~ ~ {NoAI:1b,Variant:"forest",VisualTraits:[],SegmentCount:4,MaxSegments:4,Genome:{Form:"LAND",Mutations:{NON_ELEMENTAL:"RUNNER_LEGS"}}}
/summon foom:caterpillar ~ ~ ~ {NoAI:1b,Variant:"twilight",VisualTraits:[],SegmentCount:4,MaxSegments:4,Genome:{Form:"LAND",Mutations:{NON_ELEMENTAL:"SPRING_LEGS"}}}
/summon foom:caterpillar ~ ~ ~ {NoAI:1b,Variant:"sand",VisualTraits:[],SegmentCount:3,MaxSegments:3,Genome:{Form:"LAND",Mutations:{NON_ELEMENTAL:"FRONT_CLAWS"}}}
/summon foom:caterpillar ~ ~ ~ {NoAI:1b,Variant:"azure",VisualTraits:["long_antennae"],SegmentCount:3,MaxSegments:3,Genome:{Form:"LAND",Mutations:{NON_ELEMENTAL:"SCANNER"}}}
/summon foom:caterpillar ~ ~ ~ {NoAI:1b,Variant:"obsidian",VisualTraits:[],SegmentCount:3,MaxSegments:3,Genome:{Form:"LAND",GlowColor:"GREEN",Mutations:{NON_ELEMENTAL:"GLOW_TIPS"}}}
/summon foom:caterpillar ~ ~ ~ {NoAI:1b,Variant:"eclipse",VisualTraits:[],SegmentCount:4,MaxSegments:4,Genome:{Form:"LAND",Mutations:{NON_ELEMENTAL:"SYMBIONT"}}}
/summon foom:caterpillar ~ ~ ~ {NoAI:1b,Variant:"amethyst",VisualTraits:[],SegmentCount:4,MaxSegments:4,Genome:{Form:"LAND",Mutations:{NON_ELEMENTAL:"FUR_BED"}}}
```

## Сочетания и пропорции

В этих примерах видны два функциональных слота, независимые палитры и длины корпуса от одного до шести сегментов. Оба последних фуума сохраняют встроенное жерло бомбардирского фенотипа и дополнительно показывают сканер или прыгательный хвост.

```mcfunction
/summon foom:caterpillar ~ ~ ~ {NoAI:1b,Variant:"sand",VisualTraits:[],SegmentCount:1,MaxSegments:1,Genome:{Element:"LIGHT",Form:"AQUATIC",Pattern:"RINGS",GlowColor:"BLUE",Mutations:{ELEMENTAL:"ELECTRIC_SPINES",NON_ELEMENTAL:"SYMBIONT"}}}
/summon foom:caterpillar ~ ~ ~ {NoAI:1b,Variant:"forest",VisualTraits:["long_antennae","crystal_horns"],SegmentCount:3,MaxSegments:3,Genome:{Element:"NEUTRAL",Form:"BOMBARDIER",Body:"NARROW",Scale:0.85f,EyeColor:"AMBER",Mutations:{NON_ELEMENTAL:"SCANNER"}}}
/summon foom:caterpillar ~ ~ ~ {NoAI:1b,Variant:"azure",VisualTraits:["side_spikes","fluffy_crest"],SegmentCount:6,MaxSegments:6,Genome:{Element:"WATER",Form:"BOMBARDIER",Body:"LARGE",Scale:1.15f,Pattern:"RINGS",GlowColor:"PINK",Mutations:{ELEMENTAL:"ELECTRIC_SPINES",NON_ELEMENTAL:"SPRING_LEGS"}}}
```

## Косметика, глаза и рисунки

Первая команда создаёт фуума со всей косметикой. Остальные меняют ближайший образец с меткой `stage_c2`, сохраняя его палитру. Кольца и продольные полосы лучше всего показывают переход рисунка через скосы. Чтобы осмотреть отдельную косметическую деталь, оставьте нужную строку в `VisualTraits`.

```mcfunction
/summon foom:caterpillar ~ ~ ~ {NoAI:1b,Tags:["stage_c2"],Variant:"twilight",EyeShape:"round",VisualTraits:["long_antennae","side_spikes","bone_visor","fluffy_crest","crystal_horns"],SegmentCount:4,MaxSegments:4,Genome:{Form:"LAND",Pattern:"RINGS",EyeColor:"WHITE",GlowColor:"TURQUOISE",Mutations:{NON_ELEMENTAL:"GLOW_TIPS"}}}
/data merge entity @e[type=foom:caterpillar,tag=stage_c2,sort=nearest,limit=1] {EyeShape:"round",Genome:{Pattern:"NONE"}}
/data merge entity @e[type=foom:caterpillar,tag=stage_c2,sort=nearest,limit=1] {EyeShape:"narrow",Genome:{Pattern:"SPOTS"}}
/data merge entity @e[type=foom:caterpillar,tag=stage_c2,sort=nearest,limit=1] {EyeShape:"oval",Genome:{Pattern:"LENGTHWISE"}}
/data merge entity @e[type=foom:caterpillar,tag=stage_c2,sort=nearest,limit=1] {EyeShape:"hooded",Genome:{Pattern:"CROSSBANDS"}}
/data merge entity @e[type=foom:caterpillar,tag=stage_c2,sort=nearest,limit=1] {EyeShape:"asymmetric",Genome:{Pattern:"RINGS"}}
/data merge entity @e[type=foom:caterpillar,tag=stage_c2,sort=nearest,limit=1] {Genome:{Pattern:"SPECKLES"}}
/data merge entity @e[type=foom:caterpillar,tag=stage_c2,sort=nearest,limit=1] {Genome:{Pattern:"ASYMMETRIC"}}
/data merge entity @e[type=foom:caterpillar,tag=stage_c2,sort=nearest,limit=1] {NoAI:0b}
```
