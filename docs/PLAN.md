# План разработки FLAC/CUE Splitter (MVP)

## Этап 1. Каркас проекта, Gradle wrapper, CI
- [ ] Создать ветку `feature/mvp`
- [ ] Создать `docs/PLAN.md` и `docs/DECISIONS.md`
- [ ] Настроить multi-module Gradle проект: `:app`, `:core-cue`, `:core-flac`
- [ ] Добавить Gradle Wrapper (`gradlew`, `gradlew.bat`, `gradle/wrapper/*`)
- [ ] Настроить `.gitignore`
- [ ] Настроить GitHub Actions workflow (`.github/workflows/ci.yml`: lint, test, assembleDebug, artifact APK)

## Этап 2. Парсер CUE (`:core-cue`)
- [ ] Модели данных: `CueSheet`, `CueFile`, `CueTrack`, `CueIndex`, `CueEncoding`, `CueIssue`, `TrackSplitSpec`
- [ ] Детектор и декодер кодировок: UTF-8 (с/без BOM), UTF-16 LE/BE, Windows-1251, Shift-JIS; автоопределение и ручной выбор
- [ ] Парсинг команд: `TITLE`, `PERFORMER`, `FILE` (несколько файлов), `INDEX 00`/`01`, `PREGAP`, `POSTGAP`, `ISRC`, `CATALOG`, `FLAGS`, `REM` (`GENRE`, `DATE`, `DISCID`, `COMMENT`, `DISCNUMBER`, `TOTALDISCS`, `COMPOSER` и прочие)
- [ ] Резолвинг `.wav` → одноимённый `.flac`, если `.flac` существует рядом
- [ ] Поддержка встроенного блока `CUESHEET` (конвертация в единую модель `CueSheet`)
- [ ] Расчёт границ треков в сэмплах: `sample = totalFrames * sampleRate / 75L` (`Long`)
- [ ] Настройка `INDEX 00`: добавлять к предыдущему треку (по умолчанию) или к текущему/пропускать
- [ ] HTOA (трек 00 при `INDEX 01 > 0` на первом треке)
- [ ] Шаблон имени файла `{track:02} - {title}.flac`, санитизация недопустимых символов, обработка конфликтов имён
- [ ] Набор юнит-тестов на все кодировки и крайние случаи

## Этап 3. Нарезка FLAC (`:core-flac`, libFLAC JNI)
- [ ] Зафиксировать и подключить `libFLAC` (`xiph/flac`) через NDK/CMake без FFmpegKit
- [ ] Настроить поддержку страниц памяти 16 КБ (`-Wl,-z,max-page-size=16384`, NDK r27/r28)
- [ ] Потоковый декодер/энкодер на чистом C (`flac_engine.c`) — формат аудио не меняется (bit depth, sample rate, channels)
- [ ] Поддержка сжатия 0–8 (по умолчанию 5)
- [ ] Запись во временный файл и атомарное переименование после успешного `finish()`
- [ ] Проверка битого FLAC, неверных INDEX, нехватки места, отмены операции
- [ ] JNI-мост (`flac_jni.c`) и Kotlin API (`FlacNative`, `FlacSplitter`)
- [ ] Чтение встроенного `CUESHEET` и `STREAMINFO` (sampleRate, bps, channels, totalSamples)
- [ ] Тест побитовой точности PCM на сгенерированных FLAC: 16/44.1, 24/96, 24/192 (склейка треков == оригинал)

## Этап 4. Метаданные и обложка
- [ ] Копирование/запись стандартных Vorbis Comments: `TITLE`, `ARTIST`, `ALBUM`, `ALBUMARTIST`, `TRACKNUMBER`, `TRACKTOTAL`, `DISCNUMBER`, `DISCTOTAL`, `DATE`, `GENRE`, `COMMENT`, `COMPOSER`, `ISRC`, `CATALOG`, `DISCID`
- [ ] Извлечение и перенос встроенной обложки `METADATA_BLOCK_PICTURE` из исходного FLAC
- [ ] Поддержка внешней обложки `cover.jpg` / `cover.png` / `folder.jpg` / `folder.png`
- [ ] Тест сохранения Vorbis Comments и обложки в выходных треках

## Этап 5. SAF, Foreground Service, прогресс, отмена
- [ ] Работа через Storage Access Framework (`ACTION_OPEN_DOCUMENT_TREE`), без `MANAGE_EXTERNAL_STORAGE`
- [ ] Безопасное чтение исходников (read-only), запись через временный файл и переименование
- [ ] Проверка свободного места (`StatFs`) перед стартом
- [ ] `SplitForegroundService` с уведомлением о прогрессе и кнопкой отмены
- [ ] Реактивный поток прогресса (`StateFlow`) и корректная остановка при отмене с очисткой временных файлов

## Этап 6. UI (Jetpack Compose, Material 3, MVVM)
- [ ] Экраны: выбор папки → предпросмотр (выбор треков, кодировки, редактирование тегов, шаблон имени, сжатие 0–8, INDEX 00, HTOA) → прогресс → результат
- [ ] Светлая и тёмная темы (Material 3)
- [ ] Локализация: русский (`values-ru`) и английский (`values`)
- [ ] Доступность и обработка ошибок в UI

## Этап 7. Пакетная обработка
- [ ] Поиск нескольких пар CUE/FLAC в выбранной папке (рекурсивно)
- [ ] Очередь задач, выбор альбомов, последовательная обработка в Foreground Service
- [ ] Сводный отчёт по каждому альбому (успех / ошибки / пропуски)

## Финализация
- [ ] `./gradlew lint test assembleDebug` проходит локально
- [ ] GitHub Actions CI зелёный, debug APK загружен как артефакт
- [ ] `README.md`, `docs/THIRD_PARTY_LICENSES.md`, `LICENSE`
- [ ] Финальный отчёт пользователю
