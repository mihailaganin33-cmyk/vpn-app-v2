# TunnedVPN — Android-клиент подписок Tunned VPN (v2.0)

## Получить APK
**Без Android Studio:** залей папку в GitHub-репозиторий → Actions → "Build APK" → Run workflow → скачай артефакт `Tunned-apk`
(ядро libv2ray.aar workflow скачивает сам).
**Android Studio:** открыть папку, положить `libv2ray.aar` (github.com/2dust/AndroidLibXrayLite/releases) в `app/libs/`, Build → Build APK.

## Только подписки Tunned VPN
Клиент отклоняет любые другие подписки и одиночные vless:// ссылки. Проверка в `data/Models.kt → TunnedPolicy`:
- `ALLOWED_HOSTS` пуст (по умолчанию): подписка принимается, если название профиля (profile-title) содержит "tunned". Это мягкая проверка.
- Впиши домен панели в `ALLOWED_HOSTS` (например `listOf("sub.example.com")`) — тогда принимаются только подписки с этого домена (строгая проверка).

## Не проверено (код не компилировался и не запускался)
Ошибки сборки возможны. Присылай лог — поправлю.

## v2.0.1
Настройки провайдера и пинга (протокол TCP/ICMP/HTTP, отображение, тестовый URL, таймаут), реальный пинг через туннель,
этапы подключения, проверка туннеля после запуска ядра.
