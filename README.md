<div align="center">

# ⚔️ Silentium

**Клиентский мод для Fabric (Minecraft 1.21.4)**

![Minecraft](https://img.shields.io/badge/Minecraft-1.21.4-62B47A?logo=minecraft&logoColor=white)
![Fabric](https://img.shields.io/badge/Fabric-Loader%200.16.10-DBB69B?logo=fabric&logoColor=white)
![License](https://img.shields.io/badge/License-MIT-yellow)

</div>

---

## О проекте

**Silentium** — клиентский мод на базе [Fabric](https://fabricmc.net/), включающий собственную
коллекцию кастомных предметов, шрифтов и клиентских улучшений.

## Технологии

- **Minecraft** `1.21.4`
- **Fabric Loader** `0.16.10`
- **Fabric API** `0.119.4+1.21.4`
- **Yarn Mappings** `1.21.4+build.8`
- **Fabric Loom** `1.16.2`

## Сборка проекта

```bash
./gradlew build
```

Собранный `.jar` появится в `build/libs/`.

## Запуск клиента для разработки

```bash
./gradlew runClient
```

## Структура проекта

```
src/
├── main/      # общая логика (клиент + сервер)
└── client/    # клиентская часть мода: рендер, ассеты, кастомные предметы
```

## Лицензия

Проект распространяется под лицензией [MIT](LICENSE) — код можно свободно
скачивать, изменять и распространять, в том числе в собственных сборках.
