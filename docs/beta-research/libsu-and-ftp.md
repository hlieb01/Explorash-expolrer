# libsu та embedded FTP server для Beta

## libsu Root API

Рекомендована стабільна залежність — `com.github.topjohnwu.libsu:core:6.0.0`, доступна через JitPack. Офіційний репозиторій показує 6.0.0 як останній реліз і приклад Gradle dependency з `maven { url 'https://jitpack.io' }`. [1] [2]

libsu `core` створює Unix/root shell та надає `Shell.cmd(...).exec()`/`submit()` API. Root-доступ не гарантовано: Root має бути встановлений і виданий користувачем через його менеджер, тому до кожної функції потрібна перевірка результату та звичайний fallback. Команди й шляхи треба передавати без небезпечної конкатенації з неекранованим user input; не запускати привілейовані дії автоматично. libsu README описує окремі `service` та `nio` модулі для root services/remote filesystem, але вони не потрібні для мінімального root adapter. [2]

## FTP server

Apache MINA FTPServer надає embedded API з фабриками сервера/слухача та user manager; Apache документація показує налаштування FTPS через SSL configuration. Maven Central підтверджує `org.apache.ftpserver:ftpserver-core:1.2.1` як останню опубліковану версію (metadata timestamp 2025-02-01). Старий Apache landing page все ще посилається на 1.1.3, тому для версії використано Maven Central metadata, а не застарілу сторінку. [3] [4] [5]

Android-сумісність саме 1.2.1 не заявлена в переглянутій Apache документації; вважаємо її кандидатом, який треба підтвердити реальним Android Gradle build і пристроєвим тестом. Android 14+ вимагає відповідний foreground-service type та foreground-service permission для довгого фонового сервісу. Для постійного локального мережевого сервера найближчий тип — `connectedDevice`, але він потребує щонайменше одного документованого дозволу/умови; у проєкті слід використовувати user-started foreground service, оголосити `FOREGROUND_SERVICE_CONNECTED_DEVICE` і виконати prerequisite (наприклад, `CHANGE_WIFI_STATE`). Не покладатися на `dataSync` для постійного сервера: на Android 15+ він має загальний шестигодинний бюджет у фоні за 24 години. [6] [7]

Звичайний FTP не шифрує ні пароль, ні передані дані. Безпечні дефолти для локального MVP: вимкнений сервер до явного натискання «Старт»; унікальний випадковий пароль на кожен запуск; відсутність anonymous access; обмежений корінь `/storage/emulated/0`; зупинка через явний UI/notification action; попередження користувачу, що пароль і файли передаються відкритим текстом, і рекомендація запускати тільки в довіреній локальній мережі. Якщо TLS/FTPS не пройде сумісність із клієнтами або Android build, не маскувати plain FTP як зашифрований. Також відключити активні FTP data connections або обмежити їх для зменшення bounce-attack ризику. [5] [8]

## References

[1]: https://github.com/topjohnwu/libsu/releases "Офіційні релізи libsu"
[2]: https://github.com/topjohnwu/libsu "libsu README та root shell API"
[3]: https://repo.maven.apache.org/maven2/org/apache/ftpserver/ftpserver-core/maven-metadata.xml "Maven Central metadata для Apache FTPServer"
[4]: https://mina.apache.org/ftpserver-project/embedding_ftpserver.html "Apache FTPServer embedding та FTPS приклад"
[5]: https://mina.apache.org/ftpserver-project/downloads.html "Apache FTPServer release listing"
[6]: https://developer.android.com/develop/background-work/services/fgs/service-types "Android foreground service types"
[7]: https://developer.android.com/develop/background-work/services/fgs/timeout "Android 15 foreground-service timeout behavior"
[8]: https://www.rfc-editor.org/rfc/rfc2577 "RFC 2577 FTP security considerations"
