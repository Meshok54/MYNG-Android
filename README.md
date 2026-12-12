# MYNG для Android

Клиент каталога MYNG на Kotlin и Jetpack Compose. Для запуска откройте эту папку в Android Studio. Проект использует Android SDK 37 и поддерживает устройства с Android 8 (API 26) и выше.

## Локальный запуск

1. Запустите [Spring Boot-сервер MYNG](https://github.com/Meshok54/Platform_for_hosting_online_indie_games/tree/feature/mobile-api) с MySQL из каталога `myng` командой `mvnw.cmd spring-boot:run`.
2. Запустите конфигурацию `app` на эмуляторе. Отладочная сборка обращается к `http://10.0.2.2:8080/`.
3. Для другого адреса запишите `MYNG_API_URL=https://адрес-сервера/` в пользовательский `gradle.properties` или передайте `-PMYNG_API_URL=...` при сборке.

Выпускная сборка принимает HTTPS-адрес. Каталог и карточка используют публичные маршруты `GET /api/v1/games` и `GET /api/v1/games/{id}`.
