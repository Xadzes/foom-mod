# Как добавить фенотип фуума

Для фенотипа, который использует действующие модели и способности, нужны **два действия**. Пример `RIDGE_RUNNER` используется для иллюстрации и в тестовом определении.

1. Допишите запись в массив `forms` каталога. Используйте новый ID, чтобы существующие миры продолжали читать свои фенотипы по прежним именам. [Каталог фенотипов](../src/main/resources/data/foom/anatomy/components.json)
2. Добавьте `foom.anatomy.form.ridge_runner` и `foom.anatomy.form.ridge_runner.desc` в файлы нужных языков. [Русский](../src/main/resources/assets/foom/lang/ru_ru.json) · [Английский](../src/main/resources/assets/foom/lang/en_us.json)

```json
{
  "id": "RIDGE_RUNNER",
  "body": "NARROW",
  "segments": 2,
  "sprinter": true,
  "organs": ["GILLS", "FINS"],
  "excludes": ["SPRING_LEGS"]
}
```

Эта запись использует узкое тело, два сегмента, движение бегуна и существующие жабры и плавники. `organs` ссылается на ID органов, а `excludes` — на ID несовместимых способностей. Параметр `segments` со значением 0 оставляет механизм наследуемой и изменяемой длины. Если `body` пропущен, продолжает действовать выбор генетики.

Без `weight` фенотип доступен через сохранённый геном и команды. Положительный вес включает его в случайный выбор специализированных фенотипов. Настройка `phenotypes.ridge_runner` при этом появляется в конфиге FOOM. Вес нового фенотипа перераспределяет вероятности внутри уже существующей группы.

Соберите мод, запустите GameTests и в тестовом мире проверьте чтение и сохранение фуума. Для команды понадобится сборка, в которую вы добавили определение.

```mcfunction
/summon foom:caterpillar ~ ~ ~ {Genome:{Form:"RIDGE_RUNNER",Body:"NARROW",Scale:1.0f},SegmentCount:2,MaxSegments:2}
```

Новые пропорции глаз, использующие действующую геометрию, задаются одной записью в `CaterpillarEyeShape`. Палитра, ID, вес и старые алиасы окраса находятся в `CaterpillarVariant`. Детали с собственной геометрией подключаются отдельно от описания фенотипа. [Формы глаз](../src/main/java/com/foom/entity/CaterpillarEyeShape.java) · [Палитры](../src/main/java/com/foom/entity/CaterpillarVariant.java)
