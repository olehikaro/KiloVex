<p align="center">
  <img src="docs/icon.png" width="120" alt="KiloVex icon" />
</p>

<h1 align="center">KiloVex</h1>

<p align="center">
  Offline-first Android-дневник силовых тренировок с интерактивной <strong>3D-моделью мышц</strong> (WebGL2 + шейдер мышечных волокон) и встроенным ИИ-тренером на базе Google Gemini API (BYOK).
</p>

<p align="center">
  <img src="docs/screenshots/home_3d_front.png" width="230" alt="3D Muscle Heatmap Front" />
  <img src="docs/screenshots/home_3d_selected.png" width="230" alt="3D Muscle Isolate Mode" />
  <img src="docs/screenshots/home_3d_back.png" width="230" alt="3D Muscle Heatmap Back" />
</p>

## Возможности

- **Интерактивная 3D-модель мышц на главном экране (100% офлайн):**
  - Анатомически точная модель (79 658 вершин, 149 030 треугольников, 109 мышечных головок) с кастомным GLSL-шейдером продольных мышечных волокон (`_FIBER`) и сухожилий (`_TENDON`).
  - Вращение на 360°, зум щипком, кнопки поворота «Перед/Спина», режим **изоляции** выбранной мышцы, сброс камеры.
  - Точный raycast по клику: подсветка волокон, название на русском и латыни, эффективные подходы за неделю / крайнюю тренировку и переход к списку упражнений в один тап.
- **Активная тренировка:** прошлые веса/повторения серым шрифтом, типы подходов (`W` / `N` / `D` / `F`), суперсеты, RIR, закреплённые заметки к упражнениям, авто-детектор личных рекордов (PR).
- **Таймер отдыха в фоне:** Foreground Service с уведомлением, кнопками `+15 сек` / `Пропустить`, вибрацией и звуком.
- **Атлас упражнений:** 40+ базовых упражнений, интерактивный фильтр по карте мышц и оборудованию, свои упражнения, советы по технике, встроенный YouTube-плеер.
- **Прогресс и аналитика:** расчёт 1ПМ (Эпли / Бжицки), тоннаж, календарь тренировок, стрик, графики прогресса (`1М / 3М / 1Г / Всё`), замеры тела с фото.
- **ИИ-тренер (Gemini API BYOK):** ключ шифруется локально через Android Keystore; автоматический компактный контекст (`Zero Screenshots`), автоподбор актуальных моделей Gemini 3.x / 4.x с тихим переключением при лимитах, стриминг ответов, прикрепление фото, Function Calling (`Применить план`).
- **Напоминания и приватность:** WorkManager (расписание и умные напоминания), экспорт/импорт всей базы в JSON и тренировок в CSV. 100% локальное хранение.

## Стек

- Kotlin, Jetpack Compose, Material Design 3 (AMOLED Black)
- Three.js r170 (bundled offline) + WebGL2 custom GLSL shader + `WebViewAssetLoader`
- Room (SQLite), Coroutines / Flow, WorkManager, Coil, OkHttp
- AGP 9.0.1, Gradle 9.1.0, KSP 2.3.6, Min SDK 26, Compile/Target SDK 36

## Сборка

```bash
./gradlew testDebugUnitTest assembleDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`.

## Лицензия и атрибуция 3D-модели

- 3D-модель мышц адаптирована из **[Heatsy Body Model](https://github.com/heatsy-app/heatsy-body-model)** (© 2026 DDDEV LTD), основанной на **Z-Anatomy** (Gauthier Kervyn & Marcin Zielinski) и **BodyParts3D** (© The Database Center for Life Science).
- Распространяется по лицензии **Creative Commons Attribution-ShareAlike 4.0 International (CC BY-SA 4.0)** — см. `third_party/heatsy-body-model/LICENSE` и `NOTICE.md`.
- Внесённые изменения (`tools/prepare_body_glb.py`): деквантизация `POSITION` в `FLOAT32`, центрирование по осям X/Z и выравнивание стоп по `Y=0`, удаление скелета/скиннинга для статического raycasting, генерация русской локализации `muscles_ru.json`.
