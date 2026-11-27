# План: переработка UI редактора AuReCut + выбор языка интерфейса

Решения пользователя:
- «Играть» после паузы — продолжает с места паузы; «Reset» возвращает к началу выделения.
- Нормализацию при сохранении/воспроизведении удалить из кода полностью (экспорт и плейбэк всегда без изменения громкости).

## 1. Транспорт — три кнопки над графиком
- `ui/EditorScreen.kt`: Transport → отдельные кнопки Играть (`btn_play`), Пауза (`btn_pause`), Reset (`btn_reset`).
- `AppViewModel.kt`: `play()` (Idle → старт с selStart, Paused → resumePlay), `pause()` = pausePlay, resetPlay остаётся; удалить `playPauseOrReset`.
- Доступность: Играть — Idle|Paused и selEnd > selStart; Пауза — Playing; Reset — не Idle.
- Вёрстка: портрет — три кнопки weight(1f); ландшафт — weight(1f, fill = false), по центру.

## 2. Лишние контролы и мёртвый код
- Убрать DbField и EditorActions; правая панель в ландшафте исчезает. Единая раскладка: Транспорт → Волна+зум → Эффекты → Сохранить (внизу).
- Удалить: TimeField (Common.kt — файл удалить целиком), setStartSeconds/setEndSeconds/setLengthSeconds, changeNormalize.
- Удалить нормализацию при экспорте/воспроизведении: normalize/targetDb из EditorState и AppViewModel; normalizeToDb из RangePlayer; normalize/targetDb из ExportRequest, gainDb/silentNormalizeSkipped из ExportResult и логику усиления в Exporter; строки save_done_gain, save_done_silent. Normalizer остаётся (эффект «Нормализация»).

## 3. Диалог «Нормализация»
- Кнопка «Нормализация» → AlertDialog (локальное состояние экрана): заголовок — строка `normalize`, поле dBFS с дефолтом -1 (Normalizer.DEFAULT_TARGET_DB), KeyboardType.Decimal, парсинг parseDb.
- Валидация: OK активен только при значении в [-24; 0]. По OK → applyEffect(Effect.Normalize(значение)).

## 4. Баг «волна не обновляется» — зафиксировать
- Фикс уже в рабочем дереве (AppViewModel.state публикуется отдельно) — проверить сборкой и вручную.
- canUndo/canRedo — отдельные compose-состояния в AppViewModel (обновлять в adopt), кнопки Вперёд/Назад читают их.
- Новый тест EditorDocTest: apply → past, undo/redo, лимит истории 20.
- Busy-лейбл эффектов: новый ключ effect_progress («Обработка…»).

## 5. Кнопка «Язык» на стартовом экране
- Зависимость androidx.appcompat:appcompat:1.7.0; MainActivity → AppCompatActivity; тема → Theme.AppCompat.DayNight.NoActionBar.
- Манифест: AppLocalesMetadataHolderService + autoStoreLocales (персист на API 29–32; на 33+ хранит система, locales_config.xml уже есть).
- StartScreen: иконка языка справа вверху + DropdownMenu: English, Русский, Deutsch, Español, Français, Português (Brasil), 日本語, 简体中文; отметка текущего.
- Выбор → AppCompatDelegate.setApplicationLocales(...). Новый ключ `language`.

## 6. Аудит строк (все 8 файлов)
- Удалить: label_start, label_end, label_length, btn_stop_play, save_done_gain, save_done_silent.
- Добавить в 7 локалей (отсутствуют): btn_play, btn_pause, btn_reset, btn_resume, action_undo, action_redo, effect_trim, effect_normalize.
- Новые: language, effect_progress. Переводы для ru, de, es, fr, pt-BR, ja, zh-CN.

## 7. Верификация
- ./gradlew testDebugUnitTest lintDebug assembleDebug.
- Ручной чек-лист: обе ориентации (транспорт, зум, Save внизу), эффекты+undo/redo обновляют волну, диалог с -1, язык сохраняется после перезапуска, запись/открытие файла не сломаны.
