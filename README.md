# FLAC/CUE Splitter (Android)

Офлайн Android-приложение для разрезки FLAC по CUE на отдельные треки **без потери качества** (bit-exact lossless) на базе **libFLAC (xiph/flac 1.4.3)** через NDK/JNI. Без FFmpegKit, без рекламы, без `MANAGE_EXTERNAL_STORAGE`.

## Возможности
- **Точная нарезка без перекодирования формата**: sample rate, bit depth и channels сохраняются без изменений; границы считаются строго в `Long`: `sample = totalFrames * sampleRate / 75L`.
- **Потоковая обработка** за один проход через `libFLAC` (`xiph/flac 1.4.3`, поддержка страниц памяти 16 КБ).
- **Парсер CUE (`:core-cue`)**:
  - Кодировки: UTF-8 (с/без BOM), UTF-16 LE/BE (с/без BOM), Windows-1251, Shift-JIS (автоопределение + ручной выбор).
  - Команды: `TITLE`, `PERFORMER`, `SONGWRITER`, `FILE` (несколько файлов), `INDEX 00/01`, `PREGAP`, `POSTGAP`, `ISRC`, `CATALOG`, `FLAGS`, `REM`.
  - Автоподстановка одноимённого `.flac`, если в CUE указан `.wav`.
  - Поддержка встроенного блока `CUESHEET` внутри FLAC.
- **Паузы и скрытые треки**:
  - `INDEX 00` по умолчанию добавляется к предыдущему треку (доступны режимы: к предыдущему / к следующему / пропустить).
  - HTOA сохраняется как трек `00` (настраивается).
- **Метаданные и обложка**:
  - Vorbis Comments: `TITLE`, `ARTIST`, `ALBUM`, `ALBUMARTIST`, `TRACKNUMBER`, `TRACKTOTAL`, `DISCNUMBER`, `DISCTOTAL`, `DATE`, `GENRE`, `COMMENT`, `COMPOSER`, `ISRC`, `CATALOG`, `DISCID`.
  - Перенос встроенной обложки `METADATA_BLOCK_PICTURE` или внешней `cover.jpg` / `cover.png` / `folder.jpg` / `folder.png`.
- **Надёжность и SAF**:
  - Storage Access Framework (`ACTION_OPEN_DOCUMENT_TREE`), без `MANAGE_EXTERNAL_STORAGE`.
  - Исходники открываются строго read-only и никогда не изменяются.
  - Запись во временный файл с атомарным переименованием после успешной финализации.
  - Проверка свободного места (`StatFs`), разрешение конфликтов имён, санитизация недопустимых символов.
  - Foreground Service с уведомлением о прогрессе и кнопкой отмены.
- **UI**: Jetpack Compose, Material 3 (светлая и тёмная темы), русский и английский языки.
- **Пакетная обработка**: рекурсивный поиск нескольких альбомов в выбранной папке и последовательная обработка очереди.

## Структура модулей
- `:app` — Android UI (Jetpack Compose, Material 3, MVVM, Coroutines/Flow, SAF, Foreground Service).
- `:core-cue` — чистый Kotlin/JVM модуль: детектор кодировок, парсер CUE, планировщик границ треков, шаблоны имён.
- `:core-flac` — Android библиотека с CMake/NDK-обёрткой над `xiph/flac 1.4.3` (16 KB ELF alignment) и тестами побитовой точности PCM на host JVM.

## Сборка и тестирование
Требования: JDK 17+, Android SDK 35, Build-Tools 35.0.0, NDK `27.2.12479018`, CMake `3.22.1`.

```bash
./gradlew lint test assembleDebug
```

Debug APK появляется в `app/build/outputs/apk/debug/`.

## Документация и лицензии
- [docs/PLAN.md](docs/PLAN.md) — план-чеклист разработки.
- [docs/DECISIONS.md](docs/DECISIONS.md) — архитектурные решения.
- [docs/THIRD_PARTY_LICENSES.md](docs/THIRD_PARTY_LICENSES.md) — лицензии используемых библиотек.
- [LICENSE](LICENSE) — лицензия проекта (MIT).