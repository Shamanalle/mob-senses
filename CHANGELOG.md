# Changelog

All notable changes are listed here, newest first. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/);
each version is in English, then in Russian.

## [Unreleased]

## [1.8.0] - 2026-12-07

### English

#### Added
- **Flashier Flashlights & tactical flashlight support.** Native zero-dependency integration for *Flashier Flashlights* (live ON/OFF state and battery energy, excluding switched-off, depleted, or inventory-stashed flashlights), *Flashier Flashlights Curios Slot* and **Curios API** (`1.16.5 – 26.1`), *`[TaCZ Addon] Gun Flashlight`* (Weak, Strong, and Strobe modes, plus invisible IR mode), *TACZ Open Lights*, *Immersive Flashlights*, *Powered Flashlight*, *TCT Flashlight* (including wearable headlamps), *Another Flashlight Mod*, and *Simple Flashlight*. Shining an active flashlight or headlamp in darkness now casts a bounded directional beam with ambient darkness-contrast scaling, non-tinted glass-safe sightlines (no X-ray through solid walls), fair two-stage reaction when shining on a mob from behind (suspicious glance first, full alert if kept lit), and Stealth HUD light-bar parity.
- **Superb Warfare (SBW) vehicles & generic motorized vehicles.** Full zero-dependency support for *Superb Warfare* (`v0.8.4 – 1.21`) vehicle-mounted weapons with dual-layer firing detection (sync reflection for hitscan `@ray` lasers, cannons, autocannons, and machine guns plus an expanded projectile scan covering 15 newly added SBW ordnance types including `agm_65`, `kh_39`, `mk_82`, `mk_84`, `sc_250`, `sc_50`, `bor_57`, `mini_bomb`, `melon_bomb`, `food_rain_atom_bomb`, `grapeshot`, `swarm_drone`, `smelly_boy`, `reforging_gravity_ball`, and `reforging_lightning_ball`), unmanned autonomous turrets and artillery (`hpj_11`, `laser_tower`, `waveforce_tower`, `mortar`), tiered vehicle engine acoustics (silent, electric, light, armored, and aircraft tiers plus urgent vehicle horns and loud-engine sound cover masking), opaque armored cabin concealment (`hidePassenger && isEnclosed`: blocks held light, blood scent, and X-ray mob sight while silent inside tanks/APCs without affecting glass cabs or RC drones), generic modded motorized vehicle fallback (including Paper, Purpur, Folia, and Spigot), and live Stealth HUD noise parity.
- **New server settings & GUI controls.** Available in `mobsenses-server.properties` (auto-upgraded on load), `/mobsenses set|get|reset` (including new `flashlight` and `vehicles` categories), and the *Senses & World* tab:
  - `flashlight_beam_enabled` (`true` / `false`, default `true`): Enable or disable directional flashlight and headlamp beam detection in darkness.
  - `flashlight_beam_range` (`0 – 48` blocks, default `24.0`): Maximum open-air beam detection distance in darkness.
  - `flashlight_beam_angle` (`5° – 60°`, default `25.0`): Maximum beam cone half-angle in degrees.
  - `vehicle_engine_range` (`0 – 128` blocks, default `24.0`, `0` = disabled): Baseline engine noise radius for motorized vehicles, scaled per acoustic tier from electric drones to armored vehicles and aircraft.

### Русский

#### Добавлено
- **Поддержка *Flashier Flashlights* и тактических фонариков.** Нативная интеграция без сторонних зависимостей для *Flashier Flashlights* (реальное состояние ВКЛ/ВЫКЛ и заряд батареи, без ложных срабатываний на выключенные, разряженные или убранные в инвентарь фонарики), *Flashier Flashlights Curios Slot* и **Curios API** (`1.16.5 – 26.1`), *`[TaCZ Addon] Gun Flashlight`* (режимы Weak/Strong/Strobe и невидимый для мобов ИК-режим), *TACZ Open Lights*, *Immersive Flashlights*, *Powered Flashlight*, *TCT Flashlight* (включая налобные фонари), *Another Flashlight Mod* и *Simple Flashlight*. Включённый в темноте фонарик или налобник даёт ограниченный направленный луч с контрастным масштабированием от освещённости, честной трассировкой сквозь обычное стекло (без просвечивания глухих стен), справедливой двухфазной реакцией при освещении моба со спины (сначала настороженный разворот, затем полная тревога при удержании луча) и точным отображением на шкале света Stealth HUD.
- **Техника *Superb Warfare* (SBW) и сторонний моторизованный транспорт.** Полная поддержка бортового вооружения *Superb Warfare* (`v0.8.4 – 1.21`) с двухуровневым обнаружением стрельбы (отражение синхронизируемого состояния для мгновенных `@ray`-лазеров, пушек, автопушек и пулемётов + расширенный поиск снарядов с 15 новыми боеприпасами SBW: `agm_65`, `kh_39`, `mk_82`, `mk_84`, `sc_250`, `sc_50`, `bor_57`, `mini_bomb`, `melon_bomb`, `food_rain_atom_bomb`, `grapeshot`, `swarm_drone`, `smelly_boy`, `reforging_gravity_ball` и `reforging_lightning_ball`), автономных турелей и артиллерии (`hpj_11`, `laser_tower`, `waveforce_tower`, `mortar`), уровневой акустики двигателей (бесшумная техника, электро, лёгкий транспорт, бронетехника и авиация + тревожные гудки и маскировка тихих звуков шумом мотора), скрытности внутри закрытых бронекабин (`hidePassenger && isEnclosed`: блокирует свет в руках, запах крови и рентген-зрение мобов, пока танк или БТР заглушен, не затрагивая остеклённые кабины и RC-дроны), а также универсальной поддержки движения модового транспорта (включая Paper, Purpur, Folia и Spigot) и синхронизации шкалы шума Stealth HUD.
- **Новые настройки сервера и элементы GUI.** Доступны в `mobsenses-server.properties` (с автообновлением при загрузке), командах `/mobsenses set|get|reset` (включая новые категории `flashlight` и `vehicles`) и на вкладке *Senses & World*:
  - `flashlight_beam_enabled` (`true` / `false`, по умолчанию `true`): включает или отключает обнаружение направленного луча фонариков и налобных фонарей в темноте.
  - `flashlight_beam_range` (`0 – 48` блоков, по умолчанию `24.0`): максимальная дальность луча в темноте на открытом воздухе.
  - `flashlight_beam_angle` (`5° – 60°`, по умолчанию `25.0`): максимальный полуугол конуса луча в градусах.
  - `vehicle_engine_range` (`0 – 128` блоков, по умолчанию `24.0`, `0` = выкл): базовая дальность шума двигателя моторизованного транспорта, масштабируемая по классам от электромоторов и дронов до бронетехники и авиации.

## [1.7.2] - 2026-11-27

### English

#### Fixed
- **Fixed Forge & NeoForge modpack crash alongside *Voice Physics* and other mods.** Removed a compile-only annotation class (`com.github.bsideup.jabel.Desugar`) from the release jars that caused a duplicate-package (`ResolutionException`) crash at startup when installed together with *Voice Physics*, *Player Statuses* or other mods bundling the same package.

### Русский

#### Исправлено
- **Исправлен вылет сборок на Forge и NeoForge вместе с *Voice Physics* и другими модами.** Из релизных jar-файлов убран служебный класс аннотации времени компиляции (`com.github.bsideup.jabel.Desugar`), из-за дублирования пакета которого игра падала при запуске (`ResolutionException`) вместе с *Voice Physics*, *Player Statuses* и другими модами с тем же пакетом.

## [1.7.1] - 2026-11-25

### English

#### Fixed
- **Fixed singleplayer `"Server closed"` crash on Fabric `1.21 – 1.21.4`.** Resolved a binary `NoSuchMethodError` caused by `Player.isCreative()` changing its Intermediary ID between Minecraft `1.21.4` (`method_7337`) and `1.21.5+` (`method_68878`), which crashed the integrated/dedicated server on the very first tick after a player joined.
- **Fixed Forge `1.19.3` compatibility.** Resolved `Projectile.getOwner()` and GUI `AbstractWidget.setY(int)` SRG method name differences between `1.19.3` and `1.19.4`.
- **Hardened server tick isolation.** Wrapped server hearing and client-sync tick handlers with deduplicated `ModLog.failure` guards so unexpected exceptions from third-party entities or mods never crash or shut down a world.

### Русский

#### Исправлено
- **Исправлен вылет «Server closed» при входе в одиночный мир и на сервер на Fabric `1.21 – 1.21.4`.** Устранена бинарная ошибка `NoSuchMethodError` из-за смены Intermediary-ID метода `Player.isCreative()` между Minecraft `1.21.4` (`method_7337`) и `1.21.5+` (`method_68878`), приводившая к падению встроенного или выделенного сервера на первом же тике после входа игрока.
- **Исправлена совместимость с Forge `1.19.3`.** Устранены расхождения SRG-имён `Projectile.getOwner()` и `AbstractWidget.setY(int)` между `1.19.3` и `1.19.4`.
- **Усилена защита серверных тиков.** Обработчики игровых событий, слуховых тиков и синхронизации клиентов обёрнуты в перехватчики с дедуплицированным логированием `ModLog.failure`, чтобы непредвиденные сбои сторонних модов не останавливали сервер.

## [1.7.0] - 2026-11-23

### English

#### Added
- **Native *Iron's Arms 'n Artifice* (`irons_artifice`) support.** All firearms (including *Flintlock*, *Musket*, *Blunderbuss*, *Blackpowder Revolver*, *Six-Shooter*, *Arquebus*, and *Clockwork Rifle*), attached *Suppressor* modifiers (`16` blocks suppressed vs `44` blocks unsuppressed), fast `irons_artifice:bullet` projectiles/wall-impact lures, magazine ammo tracking across Forge `1.20.1` NBT & NeoForge `1.21.1+` Data Components, and *Illificer* / *Gunslinger* enemies are now fully integrated — while gun modifiers, hats, blackpowder, and mechanical parts are excluded.
- **Configurable Directional Mob Field of View (FOV & blind spot).** Optional forward sight cone with a stealth blind spot behind mobs' backs across Fabric, Quilt, Forge, NeoForge, Paper, Purpur, and Folia (disabled by default via `sight_fov_enabled=false` so servers keep vanilla `360°` vision until opted in, and configurable live on the *Senses & World* tab, via `/mobsenses set`, or in `mobsenses-server.properties`):
  - `sight_fov_enabled` (`true` / `false`, default `false`): Limits unaware mobs to a forward cone instead of noticing stealth players directly behind them.
  - `sight_fov_degrees` (`30° – 360°`, default `150°`): Horizontal vision cone width centered on the mob's head rotation (`360°` restores full awareness).
  - `sight_back_sense_range` (`0 – 16` blocks, default `2` blocks): Close-range "sixth-sense" perimeter behind a mob's back (`0` creates a pure blind spot). Mobs actively engaged in combat or directly hurt retain full `360°` awareness.

### Русский

#### Добавлено
- **Нативная поддержка *Iron's Arms 'n Artifice* (`irons_artifice`).** Все виды огнестрела (*Flintlock*, *Musket*, *Blunderbuss*, *Blackpowder Revolver*, *Six-Shooter*, *Arquebus*, *Clockwork Rifle*), модификатор глушителя *Suppressor* (`16` блоков с глушителем против `44` без него), быстрые пули `irons_artifice:bullet` и их отвлекающие попадания в стены, отслеживание патронов как через NBT на Forge `1.20.1`, так и через Data Components на NeoForge `1.21.1+`, а также враги *Illificer* и *Gunslinger* теперь полностью поддерживаются (при этом сами модификаторы, шляпы, порох и детали механизмов не считаются оружием).
- **Настраиваемый угол зрения мобов (FOV и слепая зона за спиной).** Опциональный направленный конус обзора со слепой зоной за спиной на Fabric, Quilt, Forge, NeoForge, Paper, Purpur и Folia (по умолчанию выключен `sight_fov_enabled=false`, чтобы сохранялся привычный обзор `360°`, и легко включается на вкладке *Senses & World*, командой `/mobsenses set` или в `mobsenses-server.properties`):
  - `sight_fov_enabled` (`true` / `false`, по умолчанию `false`): ограничивает зрение спокойных мобов передним конусом вместо обнаружения сквозь затылок.
  - `sight_fov_degrees` (`30° – 360°`, по умолчанию `150°`): горизонтальная ширина конуса обзора от поворота головы моба (`360°` отключает слепую зону).
  - `sight_back_sense_range` (`0 – 16` блоков, по умолчанию `2` блока): ближний радиус «шестого чутья» за спиной моба (`0` делает слепую зону полной). При открытом бое или получении прямого урона мобы сохраняют круговую внимательность `360°`.

## [1.6.1] - 2026-11-14

### English

#### Added
- **Full customization for blood scent walls, stealth ambushes & boss protection.** Four new settings are available in `mobsenses-server.properties`, `/mobsenses set|get|reset`, and the *Senses & World* settings screen (plus live sliders for darkness minimum visibility, injury threshold, investigation speed/duration, max alerted mobs, and max horde allies):
  - `scent_wall_muffling` (`0.0` – `3.0`, default `1.0`): Solid walls now muffle and block blood scent trails just like sound (`0` ignores walls as before; sealed rooms contain blood scent). The live *Blood Trail* meter on *Senses & World* shows open-air vs. stone-wall range (`air/wall m`).
  - `ambush_reaction_enabled` (`true` / `false`, default `true`) and `ambush_flee_health_threshold` (`0` – `100%`, default `35%`): Toggle whether unseen snipers trigger ambush sweep/retreat reactions, and adjust the low-HP retreat threshold (`0%` means mobs never flee and always sweep toward the shot).
  - `ignore_bosses` (`true` / `false`, default `true`): Automatically excludes vanilla and modded bosses (Wither, Ender Dragon, Elder Guardian, Warden, `#mobsenses:bosses` / `#c:bosses` / `#forge:bosses`, and `*_boss` entities) unless explicitly allowed via `extra_listeners`.

#### Improved & Fixed
- **Investigation target-lock parity & intentional lure priority.** Alerted mobs across Fabric, Quilt, Forge, NeoForge, and Paper/Folia now share the same close-target focus lock so distant ambient noises cannot pull a guard away from a much closer disturbance right in front of it, while thrown `Q` item decoys and bullet wall impacts cleanly override that lock to distract guards on demand.
- **Automatic config upgrade.** Existing `mobsenses-server.properties` files from earlier versions automatically gain the new `1.6.1` keys and bilingual comments on load without overwriting any of your saved values.

### Русский

#### Добавлено
- **Удобная настройка запаха сквозь стены, реакции на засаду и защиты боссов.** Четыре новых параметра появились одновременно в `mobsenses-server.properties`, командах `/mobsenses set|get|reset` и на экране *Senses & World* (вместе с ранее скрытыми ползунками порога темноты, порога ранения, скорости/длительности осмотра, лимита мобов и союзников орды):
  - `scent_wall_muffling` (`0.0` – `3.0`, по умолчанию `1.0`): сплошные стены теперь ослабляют и блокируют запах крови (при `0` работает как раньше сквозь стены; закрытые комнаты удерживают запах). В карточке *Blood Trail* на экране *Senses & World* теперь показывается дальность на открытом воздухе и за 1 каменной стеной (`воздух/стена м`).
  - `ambush_reaction_enabled` (`true` / `false`, по умолчанию `true`) и `ambush_flee_health_threshold` (`0` – `100%`, по умолчанию `35%`): позволяют включать/отключать реакцию на скрытую атаку и настраивать процент HP, ниже которого раненый моб убегает от выстрела (`0%` — мобы не убегают и всегда идут прочёсывать сторону атаки).
  - `ignore_bosses` (`true` / `false`, по умолчанию `true`): автоматически исключает ванильных и модовых боссов (Визера, Дракона Края, Древнего стража, Хранителя, теги `#mobsenses:bosses` / `#c:bosses` / `#forge:bosses` и сущности `*_boss`), если они не добавлены вручную в `extra_listeners`.

#### Улучшено и исправлено
- **Единый приоритет ближней цели и приманок на всех платформах.** На Fabric, Quilt, Forge, NeoForge и Paper/Folia мобы теперь одинаково не отвлекаются на слабый дальний фоновый шум, когда уже идут к гораздо более близкой цели, а брошенные клавишей `Q` предметы и попадания пуль в стену всегда перебивают этот замок, позволяя надёжно отводить стражу.
- **Автообновление конфига.** Старые файлы `mobsenses-server.properties` автоматически дополняются новыми параметрами `1.6.1` и двуязычными комментариями при загрузке без потери ваших настроек.

## [1.6.0] - 2026-11-14

### English

#### Added
- **Thrown-item decoys (`Q`), sound masking & expanded block acoustics.** Dropping an item (`Q`) now creates a material-scaled impact sound where it lands — bells and metal gear clatter far, stone and glass clink, and wool or feathers land softly — so you can distract guards and pull mobs away. Loud ambient and combat noises (thunder, explosions, bells, gunshots) dynamically mask quieter steps and block actions, wading in water or walking on rain-soaked ground amplifies footsteps, and 1,000+ vanilla and modded blocks now map across 11 acoustic materials.
- **Two-stage suspicion, hazard-safe pathing, horde fan-out & ambush reactions.** Unaware mobs hearing a faint sound near the outer edge of range pause and glance toward the source first (`?`) before advancing on a second cue; investigating mobs avoid stepping into lava, fire, magma, powder snow or open trapdoor/fence-gate drops; rallied allies fan out in a ring instead of stacking on one block (with `horde_alert_range` now defaulting to `8` blocks); and unseen long-range or dark ambushes make healthy mobs sweep in your direction while badly wounded mobs scramble for cover instead of snapping onto your exact coordinates. All four tactical behaviors can be toggled live on the *Senses & World* tab (`sound_cover_enabled`, `decoy_throw_enabled`, `safe_goal_filter`, `suspicion_enabled`).
- **Live HUD alert indicator.** The Stealth HUD now shows `[?]` (*Suspicious*) and `[!]` (*Searching*) badges whenever your actions alert nearby mobs, and computes exposure and status from whichever HUD meters you keep enabled.

#### Fixed
- **Scorched Guns 2 air guns & suppressed weapons.** Air and pneumatic weapons (*Scorched Guns 2* `IAirGun` and quiet guns), integrally suppressed firearms (*VSS Vintorez*, *AS Val*, *MP5SD*, *Honey Badger*, *Welrod*, *De Lisle*, *VSSK*), *Superb Warfare* suppressors/`bocek`/`taser`, and offhand firearms held while throwing items or shooting bows are now classified accurately instead of counting as loud unsilenced gunshots.
- **Cross-version & Folia stability (`1.16.5 – 26.3`).** Fixed command source resolution on `1.21 – 1.21.1`, `fallDistance` lookup on `1.21 – 1.21.4`, Forge `1.16.5` SRG client/tag lookups, Forge `1.21` and `1.21.6–1.21.7` HUD overlay fallback, Paper `1.21.3 – 26.3` `Biome` linkage in weather checks, and Folia region-thread safety.

### Русский

#### Добавлено
- **Приманки броском предмета (`Q`), маскировка звуков и расширенная акустика блоков.** Брошенный клавишей `Q` предмет создаёт звук при падении, зависящий от материала (колокола и металл гремят далеко, камень и стекло слышны средне, шерсть и перья падают тихо), позволяя отвлекать мобов и уводить их в сторону. Громкие звуки поблизости (гром, взрывы, колокол, выстрелы) маскируют тихие шаги и действия с блоками, ходьба в воде или по мокрой под дождём земле звучит отчётливее, а более 1000 ванильных и модовых блоков теперь распределены по 11 акустическим материалам.
- **Двухфазная настороженность, безопасные маршруты, рассредоточение орды и реакция на засаду.** Незнающие об игроке мобы на границе слышимости сначала замирают и оборачиваются на слабый звук (`?`), а идут на проверку при повторном шуме; на пути к цели мобы не заходят в лаву, огонь, магму, рыхлый снег или открытые люки; позванные союзники распределяются по кругу вместо толпы в одной точке (`horde_alert_range` по умолчанию теперь `8` блоков); а при скрытой атаке издалека или из темноты здоровые мобы прочёсывают сторону выстрела, тогда как тяжело раненые отступают вместо мгновенного наведения на точные координаты. Все четыре тактические механики включаются и выключаются на вкладке *Senses & World* (`sound_cover_enabled`, `decoy_throw_enabled`, `safe_goal_filter`, `suspicion_enabled`).
- **Индикатор тревоги на HUD.** На Stealth HUD теперь отображаются метки `[?]` (*Подозрение*) и `[!]` (*Поиск*), когда ваши действия встревожили мобов поблизости, а общий уровень заметности и статус рассчитываются только по включённым полоскам.

#### Исправлено
- **Пневматика Scorched Guns 2 и бесшумное оружие.** Пневматическое оружие (*Scorched Guns 2* `IAirGun` и тихие стволы), оружие с интегрированным глушителем (*ВСС «Винторез»*, *АС «Вал»*, *MP5SD*, *Honey Badger*, *Welrod*, *De Lisle*, *VSSK*), глушители и тихое оружие *Superb Warfare* (`bocek`, `taser`), а также огнестрел во второй руке при броске предметов или стрельбе из лука теперь распознаются корректно и не засчитываются как громкие выстрелы.
- **Стабильность между версиями и на Folia (`1.16.5 – 26.3`).** Исправлено разрешение команд на `1.21 – 1.21.1`, чтение `fallDistance` на `1.21 – 1.21.4`, SRG-имена на Forge `1.16.5`, запасной рендер HUD на Forge `1.21` и `1.21.6–1.21.7`, совместимость с `Biome` на Paper `1.21.3 – 26.3` при проверке погоды и потокобезопасность регионов на Folia.

## [1.5.0] - 2026-11-11

### English

#### Added
- **In-game settings screen.** Tune your Stealth HUD with a live interactive preview on the *Stealth HUD* tab, and adjust presets, hearing, firearms, voice chat, torchlight stealth, blood trails and world settings on the *Senses & World* tab. Open it from Mod Menu (Fabric and Quilt), *Mods → Config* (Forge and NeoForge), your own key in *Controls*, or `/mshud`.
- **Live sync between client and server.** When both sides have Mob Senses — including Paper, Purpur and Folia servers — your Stealth HUD automatically uses the active preset and multipliers of the server or dimension so its audible distance readout stays accurate. Server operators can adjust presets and sliders live on the *Senses & World* tab, or hide the client HUD for fair PvP and horror play.
- **Clickable `/mobsenses` replies and staff bypass.** `/mobsenses` chat replies now include clickable controls to switch presets and settings directly from chat, and servers can grant vanished moderators a bypass permission so mobs ignore their extra noise, held light and blood trails.
- **Forge 1.16.5 – 1.17.1 and more firearm mods.** The universal Forge and NeoForge file now covers every Minecraft version from 1.16.5 to 26.3, matching Fabric and Paper, and firearm and suppressor detection now also supports *Superb Warfare* and *Just Enough Guns*.

#### Fixed
- Small fixes.

### Русский

#### Добавлено
- **Экран настроек в игре.** Настраивайте индикатор скрытности с живым интерактивным предпросмотром на вкладке *Stealth HUD*, а пресеты, слух, оружие, голосовой чат, свет факела, след крови и параметры мира — на вкладке *Senses & World*. Открывается через Mod Menu (Fabric и Quilt), *Mods → Config* (Forge и NeoForge), свою клавишу в настройках управления или команду `/mshud`.
- **Живая синхронизация клиента и сервера.** Когда мод установлен с обеих сторон — в том числе при входе на серверы Paper, Purpur и Folia — индикатор скрытности сам учитывает активный пресет и множители сервера или текущего измерения для точного расчёта радиуса слышимости. Операторы сервера могут менять пресеты и ползунки прямо на вкладке *Senses & World*, а для честного PvP и хоррора сервер может скрыть клиентский HUD.
- **Кликабельные ответы `/mobsenses` и обход для персонала.** В ответах `/mobsenses` появились кликабельные кнопки для быстрого переключения пресетов и параметров прямо из чата, а модераторам в ванише можно выдать право обхода, чтобы мобы не реагировали на их дополнительный шум, свет в руке и след крови.
- **Forge 1.16.5 – 1.17.1 и новые оружейные моды.** Универсальный файл Forge и NeoForge теперь охватывает все версии Minecraft от 1.16.5 до 26.3 наравне с Fabric и Paper, а поддержка огнестрельного оружия и глушителей дополнена модами *Superb Warfare* и *Just Enough Guns*.

#### Исправлено
- Мелкие исправления.

## [1.4.0] - 2026-11-10

### English

#### Added
- **Redesigned Stealth & Noise HUD and `/mshud` command:** players can now switch between `tactical` (chamfered card with dynamic stealth eye, `30%`/`65%` threshold ticks and transient peak-hold markers) and `minimal` (slim bar strip) styles, see their estimated audible distance (`~Xm`) and `[Whisper]` vs `[Voice]` status, enjoy smooth auto-hide fading, and configure everything on any server without operator permissions via `/mshud` (`/mobsenseshud`).
- **Expanded loader & version coverage:** dedicated native builds for Fabric `1.19 – 1.20.6` (including `1.20.1`) and Forge `1.18 – 1.19.4` & `1.20.5 – 1.21.5` (including `1.21.1`), plus full client Stealth HUD and `/mshud` support on Forge `1.20.5 – 26.3`.

#### Fixed
- **Stealth, sight and hearing accuracy:** preset sight multipliers (`subtle`, `hardcore`), `darkness_stealth_enabled`, invisibility potions on the HUD, Swift Sneak on leggings, open fence gates/trapdoors passing sound, bullet wall-impact raycasts through tall grass/open doors, custom `scent_mobs` and `investigate_speed` in sight/scent investigation now all work accurately across Forge, NeoForge, Fabric and Paper/Folia.
- **Multiplayer & LAN polish:** LAN guests no longer trigger the host's HUD, debug particle traces are sent only to nearby operators, and Folia pathfinding runs safely on each mob's region thread.

### Русский

#### Добавлено
- **Обновлённый HUD скрытности и команда `/mshud`:** появились стили `tactical` (тактическая карточка с динамической иконкой глаза, рисками порогов `30%`/`65%` и удержанием пиков шума) и `minimal` (тонкая полоска), отображение радиуса слышимости (`~Xм`), раздельные метки `[Шёпот]` и `[Голос]`, плавное автоскрытие и клиентская команда `/mshud` (`/mobsenseshud`), доступная каждому игроку на любом сервере без прав оператора.
- **Расширенная поддержка версий и загрузчиков:** добавлены нативные сборки для Fabric `1.19 – 1.20.6` (включая `1.20.1`) и Forge `1.18 – 1.19.4` и `1.20.5 – 1.21.5` (включая `1.21.1`), а также полноценная работа клиентского HUD и `/mshud` на Forge `1.20.5 – 26.3`.

#### Исправлено
- **Точность скрытности, зрения и слуха:** множители зрения пресетов (`subtle`, `hardcore`), настройка `darkness_stealth_enabled`, учёт невидимости на HUD, зачарование «Проворство» на поножах, прохождение звука через открытые калитки и люки, трассировка выстрелов сквозь траву и открытые двери, пользовательский список `scent_mobs` и `investigate_speed` теперь работают точно на Forge, NeoForge, Fabric и Paper/Folia.
- **Мультиплеер и LAN:** действия гостей в мире по сети (LAN) больше не дёргают HUD хоста, частицы `/mobsenses debug` видят только ближайшие операторы, а поиск пути на Folia выполняется строго в потоке региона моба.

## [1.3.1] - 2026-11-10

### English

#### Added
- **Bullet impacts draw mobs where the shot lands:** firing at a distant wall now makes noise at the point of impact, so a silenced shot into a wall across the area can distract or lure nearby mobs away from you.
- **More settings and easier commands:** server owners can now fine-tune sight, darkness stealth, blood trails, custom scent-tracking mobs, through-wall hearing and horde size in `config/mobsenses-server.properties`, view settings by group with `/mobsenses get <category>`, and reset any option (or the whole config) to defaults with `/mobsenses reset`.
- **More `/mobsenses hud` options:** players can now adjust HUD opacity, screen offset and individual bars, or reset the HUD to defaults directly from chat.
- **Invisibility and small fixes:** potions of invisibility now hide you from mobs at a distance as long as you are not holding a light source. Small fixes.

### Русский

#### Добавлено
- **Звук попадания пули в стену:** выстрел в далёкую стену теперь создаёт шум в точке попадания, поэтому выстрелом с глушителем можно отвлечь или выманить мобов в сторону.
- **Больше настроек и удобные команды:** в `config/mobsenses-server.properties` добавлены настройки зрения, скрытности в темноте, следа крови, дополнительных мобов-ищеек, слышимости сквозь стены и размера орды. Посмотреть группу настроек теперь можно через `/mobsenses get <категория>`, а сбросить отдельный параметр или весь конфиг к стандартным значениям — командой `/mobsenses reset`.
- **Расширенная настройка `/mobsenses hud`:** прозрачность, сдвиг по экрану и отдельные полоски индикатора теперь можно менять или сбрасывать прямо из чата.
- **Невидимость и мелкие исправления:** зелье невидимости теперь скрывает игрока от взгляда мобов на расстоянии, если в руке нет источника света. Мелкие исправления.

## [1.3.0] - 2026-11-10

### English

#### Added
- **Detailed server configuration:** server owners can now adjust the hearing distance of every sound type (footsteps, breaking and placing blocks, doors, chests, combat, explosions, gunshots, suppressors and individual weapons), wall muffling, voice chat, sight, blood scent, mob investigation speed and custom listener or ignored mobs in `config/mobsenses-server.properties` or in-game with `/mobsenses set`.
- **Weather, Feather Falling and horde alerts:** rain and thunderstorms now help mask your sounds, boots with Feather Falling or Swift Sneak make footsteps quieter, and alerted mobs can optionally call nearby allies to investigate together.
- **HUD command and auto-hide:** players can now toggle the stealth HUD, switch between compact and full mode, move it on the screen or enable auto-hide when everything is quiet via `/mobsenses hud`.
- **Long-distance investigation:** mobs that hear a loud sound from far away now reliably walk the whole distance to investigate it.

### Русский

#### Добавлено
- **Подробная настройка сервера:** в `config/mobsenses-server.properties` и в команде `/mobsenses set` теперь можно отдельно настроить дальность каждого вида звука (шагов, ломания и установки блоков, дверей, сундуков, боя, взрывов, выстрелов, глушителей и конкретного оружия), глушение стенами, голосовой чат, зрение, запах крови, скорость расследования, а также списки мобов.
- **Погода, «Невесомость» и призыв орды:** дождь и гроза теперь приглушают звуки игрока, ботинки с «Невесомостью» или «Проворством» делают шаги тише, а встревоженные мобы при желании могут звать с собой ближайших сородичей.
- **Команда `/mobsenses hud` и автоскрытие:** игроки могут включать и выключать HUD скрытности, менять его положение, компактный режим и автоскрытие в тишине прямо командой `/mobsenses hud`.
- **Расследование далёких звуков:** мобы, услышавшие громкий шум издалека, теперь уверенно доходят до его источника даже с больших расстояний.

## [1.2.0] - 2026-11-09

### English

#### Added
- **Gun mod support (TaCZ, PointBlank, MrCrayfish's Gun Mod, Scorched Guns):** firing a gun carries far across the area and draws nearby mobs to investigate, while attaching a suppressor or silencer muffles the shot to close range.
- **Client HUD settings (`config/mobsenses-client.properties`):** you can now move the HUD to any screen corner or above the hotbar, adjust its offset and opacity, switch to compact mode, toggle individual bars, or hide it completely in the client config file without restarting the game.

### Русский

#### Добавлено
- **Поддержка оружейных модов (TaCZ, PointBlank, MrCrayfish's Gun Mod, Scorched Guns):** выстрелы из огнестрельного оружия разносятся далеко по округе и стягивают мобов к стрелку, а установленный глушитель снижает слышимость выстрела до ближней дистанции.
- **Файл настроек клиентского HUD (`config/mobsenses-client.properties`):** теперь в клиентском файле настроек (без команд и без перезапуска игры) можно перенести HUD в любой угол экрана или над хотбаром, задать отступы и прозрачность, включить компактный режим, скрыть отдельные полоски или полностью выключить HUD.

## [1.1.0] - 2026-11-06

### English

#### Added
- **Visible blood trail:** badly wounded players (at or below half health) now leave small crimson blood droplets on the ground along the trail that zombies and spiders follow, so players without the client mod can also see when they are bleeding.

### Русский

#### Добавлено
- **Видимый след крови:** сильно раненные игроки (половина здоровья и меньше) теперь оставляют на земле небольшие капли крови по следу, за которым идут зомби и пауки, поэтому кровотечение видно даже без клиентского мода.

## [1.0.0] - 2026-11-06

### English

#### Added
- **Hearing and investigation:** hostile mobs (`#mobsenses:listeners`) hear footsteps (louder when running, quieter when sneaking, muffled on wool and carpet, louder on gravel and metal), breaking and placing blocks, doors, trapdoors, fence gates, chests, barrels, shulker boxes, combat, projectiles, explosions, bells, note blocks and eating. Stone and brick walls muffle sound heavily, wood and glass less, and open doors let sound through. Alerted mobs walk to where the sound came from, look around and return to their business.
- **Simple Voice Chat support:** mobs hear players speaking in voice chat. Loudness is measured relative to each player's own normal speaking voice, so a quiet microphone gives no unfair stealth advantage; whispering stays quiet and shouting carries far.
- **Light, stealth and blood scent:** holding a torch, lantern or glowstone makes you visible from farther away, while sneaking in the dark hides you and lets distant pursuers lose track of you. Badly wounded players (at or below half health) leave a scent trail that zombies and spiders follow.
- **Client stealth HUD:** players who install the mod on the client see a compact indicator of their current noise, light exposure, voice activity and blood scent.
- **Commands and settings (`/mobsenses`):** presets `off`, `subtle`, `default` and `hardcore`, `hearing` and `sight` multipliers, `voice on|off`, per-world presets (`world <world|here> <preset|inherit>`), live `reload`, `status` with 1-minute event and alerted-mob counters, and `/mobsenses debug [on|off]` particle traces for operators. Replies come in the player's language: English, Russian, Ukrainian, German, Spanish, Portuguese or Chinese.
- **Universal files for Minecraft 1.16.5 – 26.3:** one jar for Fabric and Quilt (`1.16.5 – 26.3`), one jar for Forge and NeoForge (`1.16.5 – 26.3`), and one plugin jar for Paper, Purpur, Folia and Spigot (`1.16.5 – 26.3`).

### Русский

#### Добавлено
- **Слух и расследование:** враждебные мобы (`#mobsenses:listeners`) слышат шаги (бег громче, шаг в приседе тише, шерсть и ковёр глушат шаги, а гравий и металл выдают), ломание и установку блоков, двери, люки, калитки, сундуки, бочки, шалкеры, бой, снаряды, взрывы, колокола, нотные блоки и еду. Каменные и кирпичные стены сильно глушат звук, дерево и стекло слабее, а открытые двери пропускают его. Встревоженный моб идёт к источнику шума, осматривается и возвращается к своим делам.
- **Поддержка Simple Voice Chat:** мобы слышат голос игроков в голосовом чате. Громкость отсчитывается от обычного голоса каждого игрока, поэтому тихий микрофон не даёт нечестной скрытности; шёпот слышно только вблизи, а крик — издалека.
- **Свет, скрытность и запах крови:** факел, фонарь или светокамень в руке делают игрока заметным издалека, а присед в темноте скрывает и позволяет оторваться от далёких преследователей. Сильно раненные игроки (половина здоровья и меньше) оставляют след, по которому идут зомби и пауки.
- **Клиентский HUD скрытности:** у игроков с модом на клиенте отображается компактный индикатор текущего шума, освещённости, активности голоса и запаха крови.
- **Команды и настройки (`/mobsenses`):** пресеты `off`, `subtle`, `default` и `hardcore`, множители `hearing` и `sight`, переключение `voice on|off`, пресеты для отдельных миров (`world <мир|here> <пресет|inherit>`), `reload` без перезапуска, `status` со счётчиками шума и встревоженных мобов за минуту, а также частицы `/mobsenses debug [on|off]` для операторов. Ответы приходят на языке игрока: английском, русском, украинском, немецком, испанском, португальском или китайском.
- **Универсальные файлы для Minecraft 1.16.5 – 26.3:** один jar для Fabric и Quilt (`1.16.5 – 26.3`), один jar для Forge и NeoForge (`1.16.5 – 26.3`) и один плагин для Paper, Purpur, Folia и Spigot (`1.16.5 – 26.3`).
