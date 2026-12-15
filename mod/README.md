<p align="center">
  <img src="src/main/resources/assets/starfall/icon.png" width="96" alt="Starfall">
</p>

<h1 align="center">✦ Starfall Client</h1>

<p align="center">
  Клиент для Minecraft: Java Edition в духе Lunar и LabyMod.<br>
  Меню с модулями, настраиваемый HUD, темы, косметика, друзья, мини-игры и свой лаунчер.
</p>

<p align="center">
  <b>1.21.11</b> · <b>1.16.5</b> · <b>1.8.9</b> &nbsp;|&nbsp; Fabric / Legacy Fabric &nbsp;|&nbsp; RU / EN
</p>

---

## Быстрый старт

1. Скачайте `StarfallSetup-x.y.z.exe` со страницы [Releases](../../releases/latest) и запустите его — установщик поставит лаунчер и все версии Starfall, создаст ярлыки.
2. Откройте **Starfall Launcher** (ярлык на рабочем столе или в меню «Пуск»).
3. Войдите через **Microsoft** или добавьте **офлайн-ник** (слева внизу).
4. **Сборки → + Новая сборка → Starfall Client**, выберите версию.
5. **Играть.** Лаунчер сам скачает Minecraft, Java и загрузчик. Первый запуск займёт ~500 МБ.

В игре меню открывается на **Right Shift**.

---

## Версии

| Minecraft | Загрузчик | Что внутри | Файл |
|---|---|---|---|
| **1.21.11** | Fabric + Fabric API | Полный клиент | `starfall-client-X.Y.Z.jar` |
| **1.16.5** | Fabric | Ядро: HUD, зум, фулбрайт, авто-бег, меню | `starfall-client-X.Y.Z-mc1.16.5.jar` |
| **1.8.9** | Legacy Fabric | Ядро: HUD, зум, фулбрайт, авто-бег, меню | `starfall-client-X.Y.Z-mc1.8.9.jar` |

Версии для 1.16.5 и 1.8.9 — облегчённое ядро клиента. Темы, косметика, друзья, мини-игры и replay пока есть только на 1.21.11.

---

## Возможности (1.21.11)

### Меню и оформление
- Плавное меню с модулями и их настройками, открывается на **Right Shift**.
- Темы, включая **жидкое стекло**, и переключение **пиксельного / гладкого** стиля: в гладком тексте используется сглаженный шрифт.
- Анимированные обои в меню, свой титульный экран, оформленный инвентарь с логотипом.
- Нижняя панель (хотбар, сердца, голод) и HUD подстраиваются под выбранную тему.
- Русский и английский языки.

### HUD
FPS · CPS · пинг · часы · скорость · координаты · броня · эффекты зелий · клавиши (WASD, мышь, пробел) · насыщение.
Каждый элемент можно перетащить и настроить.

### Бой
- **Target HUD** — карточка цели при ударе по игроку или мобу.
- **Хитмаркеры**, **числа урона**, **цвет удара** (hit color).
- **Эффекты удара и убийства** — частицы и анимации на выбор.
- Свой **хитбокс**.

### Камера и вид
- **Зум** (C) с плавным приближением, **свободный обзор** (Left Alt).
- **Фулбрайт**, **прицел** на любой вкус, **обводка блоков**.
- **Руки** — положение, размер и стиль взмаха.
- **Анимированное небо** на шейдерах, **цветокоррекция и насыщенность**.
- **Тряска камеры** при ходьбе и уроне (настраивается или отключается).

### Друзья и общение
- Заявки в друзья по нику: принять или отклонить.
- Переписка с друзьями внутри игры.
- **Метки** (колёсико мыши), которые видят только друзья.
- **Морской бой** с другом.
- Значок ✦ у ников игроков со Starfall, скрытие ников (в том числе своего).
- Оформление для **Simple Voice Chat**, если он установлен (сам мод не входит в комплект).

> Друзья, метки и косметика передаются через обычные личные сообщения сервера.
> Поэтому они работают, когда вы с другом на одном сервере и оба используете Starfall.

### Косметика
Пиксельные **шляпы** (цилиндр, корона, нимб, кошачьи ушки, ведьмина шляпа, рожки), **крылья** (ангельские, демонические, бабочка, драконьи, ледяные, огненные) и **ауры** из частиц.
Видны вам и друзьям со Starfall.

### Ещё
- **Мини-игры** в стиле Minecraft: сапёр, змейка, 2048, тетрис-подобная, полёт и другие.
- **Replay** — запись и просмотр последних моментов.
- **Горячие клавиши** на свои действия.
- **Оптимизация**: настройки для высокого FPS, хорошо работает вместе с Sodium.

---

## Лаунчер

Отдельная программа для Windows, оформленная как сам клиент. Prism и другие лаунчеры не нужны.

- **Играть** — анимированный фон (космос, закат, сияние, звездопад, туманность), большая кнопка запуска, выбор сборки и версии Starfall.
- **Сборки** — два вида: *Starfall Client* (1.21.11 / 1.16.5 / 1.8.9) и *Ванилла* (любая версия с Vanilla, Fabric, Quilt или Legacy Fabric).
- **Встроенный каталог Modrinth и CurseForge** — моды, ресурспаки, шейдеры и модпаки ставятся в один клик, зависимости подтягиваются сами. Есть импорт `.mrpack`.
- **Друзья** — список друзей, заявки и история переписки из клиента.
- **Настройки** — гладкий или пиксельный стиль, темы, свой цвет акцента, прозрачность, скругление, скорость анимаций, ОЗУ, Java.
- **Аккаунты** — вход через Microsoft или офлайн-ник. Пароль вводится на сайте Microsoft, лаунчер его не видит. Токены шифруются средствами Windows.
- **Автообновление** — новые версии клиента и лаунчера приходят из Releases этого репозитория.

### Требования
- Windows 10 или 11, 64 бит. Больше ничего ставить не нужно: .NET входит в установщик, а Microsoft WebView2 установщик поставит сам, если его нет.
- Удалить: «Параметры → Приложения → Starfall Launcher → Удалить». Сборки и миры по желанию остаются.

### Где что лежит
| Что | Путь |
|---|---|
| Настройки и аккаунты | `%APPDATA%\StarfallLauncher` |
| Minecraft, библиотеки, Java | `%APPDATA%\StarfallLauncher\game` |
| Сборки | `%APPDATA%\StarfallLauncher\instances` (или папка Prism, если она есть) |
| Лаунчер и файлы Starfall | `%LOCALAPPDATA%\Programs\Starfall Launcher` (моды — в подпапке `starfall`) |
| Лог запуска игры | `<сборка>\minecraft\logs\starfall-launcher.log` |

---

## Установка без лаунчера

1. Поставьте [Fabric](https://fabricmc.net/use/) (для 1.8.9 — [Legacy Fabric](https://legacyfabric.net/)).
2. Для 1.21.11 добавьте [Fabric API](https://modrinth.com/mod/fabric-api).
3. Положите jar Starfall для своей версии в папку `mods`.

---

## Управление по умолчанию

| Действие | Клавиша |
|---|---|
| Меню Starfall | Right Shift |
| Зум | C |
| Свободный обзор | Left Alt (1.21.11) |
| Поставить метку | Колёсико мыши (1.21.11) |

Клавиши можно переназначить в настройках управления Minecraft.

---

## Частые вопросы

**Windows пишет «Защитник Windows предотвратил запуск».**
Установщик и лаунчер не подписаны сертификатом. Нажмите «Подробнее» → «Выполнить в любом случае».

**Поиск CurseForge не работает.**
CurseForge требует ключ API. Получите бесплатный ключ на [console.curseforge.com](https://console.curseforge.com/) и вставьте его в *Настройки → CurseForge*. Modrinth работает без ключа.

**Можно играть без лицензии?**
Офлайн-ник работает в одиночной игре и на серверах без проверки лицензии. Для лицензионных серверов нужен вход через Microsoft.

**Игра закрылась с ошибкой.**
В уведомлении нажмите «Открыть логи» и приложите `starfall-launcher.log` к issue.

---

## Сборка из исходников

Нужен JDK 21.

```bash
# клиент 1.21.11
./gradlew build                       # → build/libs/starfall-client-X.Y.Z.jar

# ядро для 1.16.5 и 1.8.9 — проект starfall-legacy (общий код в common/java)
cd starfall-legacy/mc1.16.5 && ./gradlew build
cd starfall-legacy/mc1.8.9  && ./gradlew build
```

Лаунчер (C#, .NET 6, WinForms + WebView2):

```bash
dotnet publish -c Release -r win-x64 --self-contained false -o publish
```

---

## Благодарности и лицензии

- [Fabric](https://fabricmc.net/) и [Legacy Fabric](https://legacyfabric.net/) — загрузчики модов.
- Шрифты [Inter](https://rsms.me/inter/) и [Pixelify Sans](https://fonts.google.com/specimen/Pixelify+Sans) — SIL Open Font License.
- [Modrinth](https://modrinth.com/) и [CurseForge](https://www.curseforge.com/) — каталоги модов.
- Starfall Client распространяется по лицензии **MIT**.

Starfall не связан с Mojang Studios или Microsoft. Minecraft — товарный знак Mojang Synergies AB.

---

<details>
<summary><b>English</b></summary>

**Starfall** is a Lunar/LabyMod-style client for Minecraft: Java Edition with its own launcher.

- **1.21.11** — the full client: smooth themed menu (Right Shift) with liquid glass and pixel/smooth styles, draggable HUD (FPS, CPS, ping, armor, potions, keystrokes…), combat visuals (target HUD, hitmarkers, damage numbers, hit/kill effects, hitbox), zoom, freelook, fullbright, custom sky, hands, color grading, friends with chat and markers, battleship, pixel-art cosmetics, mini-games, replay and Simple Voice Chat styling.
- **1.16.5 / 1.8.9** — the core: HUD, zoom, fullbright, toggle sprint and the menu.
- **Launcher** (Windows) — installs and starts Minecraft by itself (no Prism needed). It has Microsoft and offline accounts, Starfall and vanilla builds, a built-in Modrinth/CurseForge browser, animated backgrounds, pixel and smooth styles, and auto-updates from this repository's Releases.

Download `StarfallSetup-x.y.z.exe` from [Releases](../../releases/latest), install, sign in, create a *Starfall Client* build and press **Play**.
Requires Windows 10/11 x64; nothing else to install.
</details>
