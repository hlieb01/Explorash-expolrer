# Explorash 0.3.0-beta

В этой версии жёсткая нижняя панель заменена на горизонтальные рабочие вкладки со свайп-переключением. Кнопка `+` создаёт Storage, Console, FTP и Safe; Storage и Console можно открывать в нескольких независимых вкладках.

Добавлены действия долгого нажатия для открытия файла как текста/кода и внешним приложением, просмотр ZIP/RAR с безопасно ограниченным извлечением, а также SQL Client для чтения `.db`/`.sqlite`. Редактор получил базовую подсветку JSON, XML, Kotlin и HTML. PDF, DOCX, XLSX и PPTX передаются внешним приложениям, без встроенных движков.

Shizuku явно обозначен как ADB/shell backend, отдельный от Root через libsu. Для `com.termux.permission.RUN_COMMAND` добавлен runtime-запрос Android с переходом в настройки Explorash при отказе. Исправлен запуск FTP: временный файл пользователей создаётся до инициализации `PropertiesUserManager`.

## Сборка

- `applicationId`: `com.explorash.app`
- `versionCode`: `3`
- `versionName`: `0.3.0-beta`
- `compileSdk` / `targetSdk`: `35` / `35`; `minSdk`: `30`
- Вариант: **debug**, подписан Android debug-ключом

`assembleDebug` успешно завершилась; APK прошёл проверку целостности архива и package metadata (`com.explorash.app`, code 3, API 35). В манифесте APK присутствует `com.termux.permission.RUN_COMMAND`. SHA-256: `f2176f1f2f71793dd609a98d40e5f0bc2f4ddd687f0fded5ca93aeac6068f18c`. На физическом Android-устройстве приложение не тестировалось. Safe хранит файлы в приватном каталоге приложения без отдельного шифрования. FTP не шифрует трафик. Архивы с паролем не поддерживаются.
