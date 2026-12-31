# Aurora Glass beta — что в этой ветке

Ветка `aurora` (база — релизный коммит `bfb7fe0`, тот самый, из которого собран APK 5.9.1).
Цель — новый вид ТВ-интерфейса, без изменений в том, как приложение работает.

## Что сделано

| Файл | Что |
|---|---|
| `ui/theme/Aurora.kt` (новый) | палитра, стекло (`Modifier.glass`), фон-сияние (`Modifier.auroraBackground`), длительности движения, `rememberReduceMotion()` |
| `ui/theme/TvTheme.kt` | тёмная схема на палитре Aurora; на ТВ корневой `Surface` прозрачный (сияние рисуется под экранами); состояния: подключено — мята `#4ADE80`, внимание — янтарь, медленный сервер — маджента |
| `ui/AuroraOrb.kt` (новый) | орб подключения (свет по состоянию, рябь при подключении, дыхание 2.4 с), `Sparkline`, `TvHintBar`, `GlassPill` |
| `ui/HomeScreen.kt` | ТВ-главный: марка + вордмарк + подпись, пилюли ключа, орб вместо кнопки, правая колонка (сервер / скорость со графиком за минуту / трафик / прокси-карточка), подвал с подсказками пульта; счётчики скорости снимаются из уже готовых `sessionUplink/Downlink` |
| `ui/AppNavigation.kt` | ТВ-ветка: граф под общим слоем сияния (экраны прозрачные, переход идёт поверх одного фона) |
| `res/values/colors.xml`, `strings.xml`, `values-ru/strings.xml` | цвет окна ТВ = база Aurora; три новые строки (`aurora_caption`, `aurora_speed_now`, `aurora_mbit`) |
| `app/build.gradle.kts` | флаги `-Pbeta` (своя личность приложения), `-PuiOnly` (сборка для скриншотов), `KEYSTORE_FILE` из `local.properties`, `buildFeatures.resValues` |

Что сохраняется намеренно: семантика TalkBack (`liveRegion` состояния, `onClick(label=…)` у орба, `paneTitle`
диалогов), логика фокуса (`openerFocus[7]`, `focusPlaced`, «после смены ключа фокус на орб»), `preferKeepClear`
на орбе, все строки берутся из ресурсов, телефонный интерфейс не тронут вообще.

## Сборка

```bash
source /workspace/tools/android-env.sh
./gradlew :app:assembleDebug -Pbeta=true          # бета: com.vpn4tv.hiddify.aurora, «VPN4TV Aurora»
./gradlew :app:assembleDebug -PuiOnly=true        # только для скриншотов: без нативных библиотек
```

`-Pbeta` даёт свой `applicationId` и свою подпись — бета ставится **рядом** с основным приложением и
не конфликтует с ним. Подпись — `local.properties`:

```
sdk.dir=/workspace/toolchain/android-sdk
KEYSTORE_FILE=/workspace/tmp/beta.jks
KEYSTORE_PASS=…  ALIAS_NAME=beta  ALIAS_PASS=…
```

Без флага `-Pbeta` сборка ведёт себя ровно как раньше.

## Две правки, нужные только из-за реконструированного AAR

`app/libs/libbox.aar` и `app/libs/trusttunnel-client.aar` в git не лежат (их собирает CI из
`sing-box-xhttp` и TrustTunnel). Для локальной сборки они собраны обратно **из релизного APK**:
`jni/*/lib*.so` — как есть, Java-классы (`io.nekohasekai.libbox.**`, `com.adguard.trusttunnel.**`, `go.**`)
— из его `classes.dex` через dex2jar. Проверки сборки (`checkLibboxAar`, `checkTrustTunnelAar`) проходят:
маркеры в `.so` на месте.

В релизе R8 заинлайнил две публичные обёртки библиотеки, поэтому в `TrustTunnelBridge.kt`:

1. `VpnClient.setSystemDnsServers` вызывается через маленький помощник: он находит либо публичный метод
   (настоящий AAR), либо оставленный R8 мостик `access$setSystemDnsServersNative` (наш AAR) — нативный
   вызов один и тот же.
2. `VpnState.getByCode(state)` заменён на `VpnState.values().firstOrNull { it.code == state }` — то же значение.

Обе правки безвредны и с настоящими AAR. **Release-сборка с этим AAR не проходит**: R8 видит ссылки на
переименованные им же классы (`e32`, `vx0`, `q23`…) и падает на missing classes. Поэтому бета собрана как
`debug`. Когда в `app/libs` появятся настоящие AAR — ветка соберётся и в `release` без изменений.

## Чего ждать от беты

* Это **debug**-сборка: крупнее, с логами; поведение туннеля то же.
* Свой `applicationId` (`.aurora`) — своя пустая база, ключ придётся добавить заново (бот или QR).
* Проверено на эмуляторе Android TV 36: сияние, орб, пилюли, подсказки, фокус пульта, переходы, настройки,
  отсутствие падений. Список серверов на эмуляторе пуст («Connect VPN first») — он приходит от ядра, а
  нативные библиотеки на x86-эмуляторе не запускаются (ARM-трансляция падает с SIGILL внутри libbox),
  поэтому экран серверов и подключение нужно смотреть на реальной приставке.
