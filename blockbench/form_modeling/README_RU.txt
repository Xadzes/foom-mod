FOOM Opt B2.1 Curved Legs — corrected export

Распаковать в G:\FOOM MOD\blockbench\form_modeling
Из корня проекта выполнить:
node blockbench/form_modeling/foom_opt_b21_curvedlegs_export.mjs

Требуется ранее созданный build\foom-opt-b2-resourcepack. Не удалять его из build.
Результат: G:\FOOM MOD\build\foom-opt-b21-curvedlegs-resourcepack
В игре отключить B2 и включить B2.1. Java-патч B2 и фикс седла остаются.

foom_full_v2_opt_b21_curvedlegs.bbmodel — полная редактируемая модель B2.1.
foom_b21_body_bake.bbmodel — технический исходник для экспорта корпуса, не для общего превью.
Голова, хвост и соединение копируются из B2 без изменений. Лапы из leg_example адаптированы к высоте B1, UV переведены на существующий атлас. 36 треугольников на лапу, 228 на сегмент, 2280 в авторской модели.
Проверены замкнутость, направление граней, отсутствие вырожденных треугольников и синтаксис JS. Экспорт на локальном проекте и проверка анимации в Minecraft ещё необходимы.
