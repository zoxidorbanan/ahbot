AH Bot, Fabric, Minecraft 26.3

СБОРКА (на GitHub, бесплатно)
1. Создайте репозиторий на github.com и загрузите ВСЁ содержимое этой папки.
   Если папка .github не загрузилась: Add file -> Create new file,
   имя .github/workflows/build.yml, вставьте текст файла.
2. Вкладка Actions -> build -> дождитесь галочки -> Artifacts -> ahbot-jar.
Или на ПК с JDK 25 и Gradle 9.6: gradle build, jar будет в build/libs.

УСТАНОВКА
Положите jar (без -sources) и Fabric API для 26.3 в папку mods.

МЕНЮ: клавиша K (меняется в настройках управления). +add / delete.

КОМАНДЫ
/ahbot dump   - записать содержимое /ah в config/ahbot_dump.txt
/ahbot start  - запуск
/ahbot start sellinv - запуск и продажа целевых вещей, уже лежащих в инвентаре
/ahbot stop   - стоп

НАСТРОЙКА: config/ahbot.json (появится после первой команды)
targets: itemId и/или nameContains, sellPrice за 1 штуку.
  Элитры: minecraft:elytra
  Цветной шалкер: minecraft:red_shulker_box и т.п.
  Вещи сервера: nameContains, например "скитальца"
dryRun: сначала true. Когда найденные цены верные, поставьте false.
После правки: /ahbot stop, затем /ahbot start.

АФК: нажмите F3+P, чтобы игра не открывала паузу при сворачивании.

ОГРАНИЧЕНИЯ
Смотрит только первую страницу /ah.
Непроданные и вернувшиеся с аукциона вещи не забирает.
После перезахода на сервер нужно запустить заново.
