# План разработки FLAC/CUE Splitter (MVP)

## Этап 1. Каркас проекта, Gradle wrapper, CI
- [x] Создать ветку `feature/mvp`
- [x] Создать `docs/PLAN.md` и `docs/DECISIONS.md`
- [x] Настроить multi-module Gradle проект: `:app`, `:core-cue`, `:core-flac`
- [x] Добавить Gradle Wrapper (`gradlew`, `gradlew.bat`, `gradle/wrapper/*`)
- [x] Настроить `.gitignore`
- [x] Настроить GitHub Actions workflow (`.github/workflows/ci.yml`: lint, test, assembleDebug, artifact APK)

## Этап 2. Парсер CUE (`:core-cue`)
- [x] Модели данных: `CueSheet`, `CueFile`, `CueTrack`, `CueIndex`, `CueEncoding`, `CueIssue`, `TrackSplitSpec`
- [x] Детектор и декодер кодировок: UTF-8 (с/без BOM), UTF-16 LE/BE, Windows-1251, Shift-JIS; автоопределение и ручной выбор
- [x] Парсинг команд: `TITLE`, `PERFORMER`, `FILE` (несколько файлов), `INDEX 00`/`01`, `PREGAP`, `POSTGAP`, `ISRC`, `CATALOG`, `FLAGS`, `REM` (`GENRE`, `DATE`, `DISCID`, `COMMENT`, `DISCNUMBER`, `TOTALDISCS`, `COMPOSER` и прочие)
- [x] Резолвинг `.wav` → одноимённый `.flac`, если `.flac` существует рядом
- [x] Поддержка встроенного блока `CUESHEET` (конвертация в единую модель `CueSheet`)
- [x] Расчёт границ треков в сэмплах: `sample = totalFrames * sampleRate / 75L` (`Long`)
- [x] Настройка `INDEX 00`: добавлять к предыдущему треку (по умолчанию) или к текущему/пропускать
- [x] HTOA (трек 00 при `INDEX 01 > 0` на первом треке)
- [x] Шаблон имени файла `{track:02} - {title}.flac`, санитизация недопустимых символов, обработка конфликтов имён
- [x] Набор юнит-тестов на все кодировки и крайние случаи

## Этап 3. Нарезка FLAC (`:core-flac`, libFLAC JNI)
- [x] Зафиксировать и подключить `libFLAC` (`xiph/flac`) через NDK/CMake без FFmpegKit
- [x] Настроить поддержку страниц памяти 16 КБ (`-Wl,-z,max-page-size=16384`, NDK r27/r28)
- [x] Потоковый декодер/энкодер на чистом C (`flac_engine.c`) — формат аудио не меняется (bit depth, sample rate, channels)
- [x] Поддержка сжатия 0–8 (по умолчанию 5)
- [x] Запись во временный файл и атомарное переименование после успешного `finish()`
- [x] Проверка битого FLAC, неверных INDEX, нехватки места, отмены операции
- [x] JNI-мост (`flac_jni.c`) и Kotlin API (`FlacNative`, `FlacSplitter`)
- [x] Чтение встроенного `CUESHEET` и `STREAMINFO` (sampleRate, bps, channels, totalSamples)
- [x] Тест побитовой точности PCM на сгенерированных FLAC: 16/44.1, 24/96, 24/192 (склейка треков == оригинал)

## Этап 4. Метаданные и обложка
- [x] Копирование/запись стандартных Vorbis Comments: `TITLE`, `ARTIST`, `ALBUM`, `ALBUMARTIST`, `TRACKNUMBER`, `TRACKTOTAL`, `DISCNUMBER`, `DISCTOTAL`, `DATE`, `GENRE`, `COMMENT`, `COMPOSER`, `ISRC`, `CATALOG`, `DISCID`
- [x] Извлечение и перенос встроенной обложки `METADATA_BLOCK_PICTURE` из исходного FLAC
- [x] Поддержка внешней обложки `cover.jpg` / `cover.png` / `folder.jpg` / `folder.png`
- [x] Тест сохранения Vorbis Comments и обложки в выходных треках

## Этап 5. SAF, Foreground Service, прогресс, отмена
- [x] Работа через Storage Access Framework (`ACTION_OPEN_DOCUMENT_TREE`), без `MANAGE_EXTERNAL_STORAGE`
- [x] Безопасное чтение исходников (read-only), запись через временный файл и переименование
- [x] Проверка свободного места (`StatFs`) перед стартом
- [x] `SplitForegroundService` с уведомлением о прогрессе и кнопкой отмены
- [x] Реактивный поток прогресса (`StateFlow`) и корректная остановка при отмене с очисткой временных файлов

## Этап 6. UI (Jetpack Compose, Material 3, MVVM)
- [x] Экраны: выбор папки → предпросмотр (выбор треков, кодировки, редактирование тегов, шаблон имени, сжатие 0–8, INDEX 00, HTOA) → прогресс → результат
- [x] Светлая и тёмная темы (Material 3)
- [x] Локализация: русский (`values-ru`) и английский (`values`)
- [x] Доступность и обработка ошибок в UI

## Этап 7. Пакетная обработка
- [x] Поиск нескольких пар CUE/FLAC в выбранной папке (рекурсивно)
- [x] Очередь задач, выбор альбомов, последовательная обработка в Foreground Service
- [x] Сводный отчёт по каждому альбому (успех / ошибки / пропуски)

## Финализация
- [x] `./gradlew lint test assembleDebug` проходит локально
- [x] GitHub Actions CI зелёный, debug APK загружен как артефакт
- [x] `README.md`, `docs/THIRD_PARTY_LICENSES.md`, `LICENSE`
- [x] Финальный отчёт пользователю
