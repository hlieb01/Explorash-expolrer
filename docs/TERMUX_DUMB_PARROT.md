# Explorash Dumb Parrot — Termux Intent integration

Экран и одноразовый адаптер находятся в `app/src/main/java/com/explorash/app/feature/terminal/TermuxTerminalScreen.kt`.

Это «тупой попугай»: одна команда → один запуск в Termux → callback с результатом. При каждом открытии экрана Explorash автоматически отправляет диагностическую команду `ls /sdcard`; результат отображается как stdout/stderr. Затем пользователь может ввести следующую конечную команду. Explorash не реализует PTY, интерактивную shell-сессию, stdin после старта, историю команд или постоянное рабочее состояние. Старый вывод очищается при старте следующей команды, а строка пользовательского ввода очищается сразу после отправки.

## Важное ограничение официального API

`com.termux.RUN_COMMAND` — это Intent action, но официальный Termux принимает его через компонент `com.termux.app.RunCommandService`. Документация Termux не описывает альтернативный «обычный Activity Intent» для выполнения команд. Поэтому в коде `Intent` отправляется в этот endpoint с `startService()`; это **не собственный сервис Explorash и не постоянно работающий daemon**, а официальный вызов Termux на один конечный запрос.

Чтобы получить `stdout` и `stderr` раздельно, официальный API требует background/app-shell режим (`RUN_COMMAND_BACKGROUND=true`, legacy extra; в актуальной реализации Termux отмечен deprecated в пользу runner). Это режим выполнения одной команды до завершения, а не постоянный интерактивный процесс. Команда должна сама завершиться. Если запретить и этот режим, официальный callback не даёт два отдельных потока: foreground-вызов возвращает transcript сеанса, а не отдельные stdout/stderr.

Таким образом, требования «раздельные stdout и stderr», «без PTY» и «вообще не использовать сервисную точку Termux» несовместимы с документированным API. В коде выбран минимальный официальный one-shot service endpoint и background/app-shell выполнение; постоянного сервиса Explorash/Termux и интерактивной сессии нет.

## AndroidManifest.xml

Под корневым `<manifest>`:

```xml
<uses-permission android:name="com.termux.permission.RUN_COMMAND" />

<queries>
    <package android:name="com.termux" />
</queries>
```

Внутри `<application>`:

```xml
<receiver
    android:name="com.explorash.app.feature.terminal.TermuxResultReceiver"
    android:exported="false" />
```

Убедитесь, что полное имя класса совпадает с package исходника. `<queries>` нужен для проверки наличия Termux на Android 11+; permission нужно выдать Explorash в системном экране разрешений, одного объявления в Manifest недостаточно.

## Как встраивать

```kotlin
composable("terminal") {
    TermuxTerminalScreen()
}
```

Экран использует Compose Material 3. Добавьте зависимость `androidx.core:core-ktx`, если используемая версия кода проекта требует AndroidX Core APIs; конкретный файл использует `Uri.parse` из платформенного Android API.

## Что вводить и как устроен запрос

Команда запускается как один процесс Termux `sh -c <строка>`. Например, `ls -la`, `git clone ...`, `ffmpeg ...`, `unzip ...` или последовательность `cd ~/project && git status`. `cd ~/project` отдельной командой не меняет рабочую папку следующего запроса — каждый запуск начинается в `~/`.

Программа, которой нужен TTY или ввод пользователя, не подходит: `vim`, `nano`, интерактивный `top`/`htop`, подтверждения `[Y/n]` без опции non-interactive будут зависать или завершаться ошибкой. Используйте соответствующие автоматические флаги вроде `-y`, если они поддерживаются самой программой. API возвращает результат после завершения, не потоково; это не подходит для отображения live progress длинной команды.

## Настройка Termux и обработка проблем

Для первой работы пользователь должен:

1. Установить Termux из [F-Droid](https://f-droid.org/packages/com.termux/) или [официальных GitHub Releases](https://github.com/termux/termux-app/releases). Не смешивать APK из разных источников на одном устройстве: у них разные подписи.
2. В настройках Android у Explorash выдать дополнительное разрешение **Run commands in Termux environment**.
3. В Termux включить `allow-external-apps = true` в `~/.termux/termux.properties` и перезапустить Termux.

UI выводит понятный диалог для отсутствующего Termux, отсутствующего разрешения и ошибки `allow-external-apps`, а также ссылки F-Droid/GitHub. Настройку `termux.properties` нельзя надёжно проверить напрямую из Explorash; поэтому её состояние определяется по диагностике callback и подсказывается пользователю.

## Границы безопасности и будущий SSH-мост

Пользовательский текст интерпретируется Termux как shell-команда. Это намеренное выполнение кода с полномочиями пользователя Termux. Не вызывайте этот модуль автоматически для команд, полученных из файлов, сети, deep links или других приложений. Не запускайте вывод повторно как команду. Вывод ограничен в памяти экрана последними 60 000 символов на поток.

В этой версии нет SSHJ, локального SSH-сервера, порта 8022, PTY или фоновой задачи Explorash. Если позднее потребуется интерактивный терминал, это отдельный проектный этап с отдельным дизайном разрешений и жизненного цикла; его нельзя считать функцией этой обёртки.

## Официальная спецификация

- [Termux RUN_COMMAND Intent wiki](https://github.com/termux/termux-app/wiki/RUN_COMMAND-Intent): обязательные `RUN_COMMAND` permission и `allow-external-apps`, command/result extras, различие background и foreground outputs, пример `PendingIntent`.
- [TermuxConstants.java](https://raw.githubusercontent.com/termux/termux-app/master/termux-shared/src/main/java/com/termux/shared/termux/TermuxConstants.java): литеральные значения action и extras.
- [Termux RunCommandService source](https://github.com/termux/termux-app/blob/master/app/src/main/java/com/termux/app/RunCommandService.java): официальный service endpoint и получение PendingIntent.
- [Termux installation guidance](https://github.com/termux/termux-app): F-Droid/GitHub sources и несовместимость подписей между источниками.
