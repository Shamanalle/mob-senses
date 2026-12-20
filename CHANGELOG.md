# Changelog

All notable changes are listed here, newest first. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/);
each version is in English, then in Russian.

## [Unreleased]

## [1.9.2] - 2026-12-19

### English

#### Added
- **Minecraft 26.4 & 26.4.1 support.** Updated Mob Senses (including the Stealth HUD, in-game settings screen, sound occlusion, and visibility rules) for **Minecraft 26.4 and 26.4.1** across **Fabric, Quilt, Forge, NeoForge, Paper, Purpur, Folia, and Spigot** — bundled inside the same three universal downloads (`1.16.5 – 26.4.1`).

### Русский

#### Добавлено
- **Поддержка Minecraft 26.4 и 26.4.1.** Обновили Mob Senses (включая Stealth HUD, внутриигровой экран настроек, распространение звука через блоки и скрытность) для **Minecraft 26.4 и 26.4.1** на **Fabric, Quilt, Forge, NeoForge, Paper, Purpur, Folia и Spigot** — всё по-прежнему в тех же трёх универсальных файлах для `1.16.5 – 26.4.1`.

## [1.9.1] - 2026-12-13

### English

#### Added
- **Speaker, radio & media-block distractions.** Zombies and other hostile mobs are now drawn to active speakers, radios, TVs, cinema screens, and projectors from **CineBloco**, **WATERFrAMES**, **Etched**, **Simple Radio**, and other audio-block mods. CineBloco portable players also attract mobs when set to loudspeaker mode (both in hand and placed in the world), while listening with headphones keeps you silent.
- **Automatic ally protection & quicker mob blacklists.** Tamed companions, owned pets, hired guards, and same-team mobs are now automatically ignored by Mob Senses across Fabric, Quilt, Forge, NeoForge, Paper, and Folia — without using up nearby sound alert slots when you fire a weapon. You can also use `blacklist` as an alias and add or remove mobs one at a time with `/mobsenses set ignored_mobs +mod:mob` or `-mod:mob`.

#### Fixed
- **Rooftop `Q`-drop item decoys.** Dropping an item with `Q` while looking steeply down from a rooftop or using throw-charge mods now triggers distractions reliably right where the item lands.
- **Suppressed gunshots alongside backport libraries (MesdagPortLib).** Fixed a conflict on Minecraft 1.20.1 where MesdagPortLib prevented Mob Senses from reading gun attachments, causing suppressed shots to be treated as loud unsuppressed gunfire (and affecting weapon overrides and modded flashlight checks).

### Русский

#### Добавлено
- **Привлечение мобов звуком колонок, радио и медиаблоков.** Зомби и другие враждебные мобы теперь реагируют на включённые колонки, радиоприёмники, телевизоры, киноэкраны и проекторы из **CineBloco**, **WATERFrAMES**, **Etched**, **Simple Radio** и других похожих модов. Портативные плееры из CineBloco тоже привлекают мобов, когда включён громкоговоритель (и в руках, и поставленные в мире), а в режиме наушников остаются неслышными.
- **Автоматическая защита союзников и удобный чёрный список мобов.** Приручённые питомцы, наёмные стражники и мобы из вашей команды теперь автоматически игнорируются на Fabric, Quilt, Forge, NeoForge, Paper и Folia — и больше не перехватывают лимит тревоги при вашей стрельбе. Для чёрного списка также добавлен алиас `blacklist`, а добавлять или убирать мобов можно по одному командами `/mobsenses set ignored_mobs +mod:mob` и `-mod:mob`.

#### Исправлено
- **Бросок приманки на `Q` с крыш.** Бросок предмета клавишей `Q` при взгляде круто вниз с крыши или с модами на усиленный бросок теперь надёжно привлекает мобов к точке падения.
- **Глушители вместе с библиотеками бэкпорта (MesdagPortLib).** Исправлен конфликт на Minecraft 1.20.1, из-за которого MesdagPortLib мешал Mob Senses считывать обвесы оружия — в результате выстрелы с глушителем считались громкими (а также не работали индивидуальные настройки оружия и проверки модовых фонариков).

## [1.9.0] - 2026-12-09

### English

#### Added
- **SEM (*Simple Enemy Mod*) & SBW Combined Arms stealth compatibility.** Hostile soldiers and vehicle crews now respect darkness, crouching, crawling, and mob field of view without freezing in place, breaking patrols, or staring at hidden players while undetected. Allied PMC units, PMC commanders, neutral medics, and friendly factions are no longer treated as hostile threats. Also improves stealth behavior for vanilla mobs (including Piglins, Hoglins, Zoglins, and Breezes) so mobs stop staring at hidden players.
- **Crawling & prone stealth.** Crawling in TaCZ, vanilla 1-block tunnels, and popular prone/crawl mods (*Crawl*, *GoProne*, *ParCool*, *Personality*) is now much quieter than walking and lowers your visual profile, matching both mob detection and the Stealth HUD.

#### Fixed
- **Flashlight & light stealth fixes.** Crouching or crawling with an active flashlight, headlamp, or torch no longer dims its Light level on the Stealth HUD or hides it from mobs. Also fixes daytime and nighttime HUD light accuracy on Minecraft `1.16.5 – 1.20.6`, light detection when standing on Soul Sand, Mud, slabs, and dirt paths, dense foliage blocking light rays, and false light readings from decorative items like torchflowers and amethyst shards.
- **Stealth polish & Paper/Bukkit parity.** Fixes several stealth edge cases — rain muffling sound deep underground, swapping identical guns on the hotbar triggering false gunshots, anvil-renamed items spoofing stealth gear or suppressors, and mounted mobs staying stuck in search state — and brings flashlight beam detection and glass-aware light line-of-sight to Paper, Purpur, Spigot, and Folia.

### Русский

#### Добавлено
- **Совместимость скрытности с SEM (*Simple Enemy Mod*) и SBW Combined Arms.** Враждебные солдаты и экипажи техники теперь учитывают темноту, присед, ползание и угол зрения мобов — они больше не замирают на месте, не сбиваются с патрулей и не смотрят на скрытого игрока, пока не заметили его. Союзные бойцы ЧВК, командиры ЧВК, нейтральные медики и дружественные фракции больше не воспринимаются как враждебные угрозы. Также улучшено поведение скрытности у ванильных мобов (включая пиглинов, хоглинов, зоглинов и вихрей), чтобы они перестали смотреть на незамеченного игрока.
- **Скрытность при ползании и положении лёжа.** Ползание в TaCZ, ванильных тоннелях высотой в 1 блок и популярных модах на ползание (*Crawl*, *GoProne*, *ParCool*, *Personality*) теперь заметно тише обычной ходьбы и снижает визуальную заметность — одинаково для обнаружения мобами и для Stealth HUD.

#### Исправлено
- **Исправления фонариков и освещённости.** Присед или ползание с включённым фонариком, налобником или факелом больше не занижают показатель света на Stealth HUD и не скрывают его от мобов. Также исправлены точность дневного и ночного освещения на HUD в Minecraft `1.16.5 – 1.20.6`, определение света на песке душ, грязи, плитах и тропинках, перекрытие лучей света густой листвой и ложные показания света от декоративных предметов вроде факельника и осколков аметиста.
- **Полировка скрытности и паритет на Paper/Bukkit.** Исправлен ряд пограничных случаев — приглушение звука дождём глубоко под землёй, ложные выстрелы при переключении между одинаковым оружием на хотбаре, подделка скрытного снаряжения или глушителей через переименование на наковальне и зависание верховых мобов в состоянии поиска. На Paper, Purpur, Spigot и Folia также добавлены обнаружение луча фонарика и прохождение света сквозь обычное стекло.

## [1.8.0] - 2026-12-07

### English

#### Added
- **Flashlights & TaCZ weapon lights.** Added support for *Flashier Flashlights* (including its Curios slot), TaCZ gun flashlights (*Gun Flashlight*, *TACZ Open Lights*), and other popular flashlight mods. Only active, charged flashlights make you visible — switched-off, dead, inventory-stashed, or IR-mode lights keep you hidden. In the dark, your flashlight beam can alert mobs you shine it on (blocked by walls and tinted glass, shines through clear glass) and shows up on the Stealth HUD.
- **Superb Warfare vehicles & modded transport.** Mobs now hear vehicle engines (scaled from quiet drones and cars to tanks and helicopters), horns, vehicle-mounted weapons (machine guns, cannons, rockets, bombs, lasers), and autonomous turrets. Sitting inside sealed armored hulls (tanks/APCs) hides held light and blood scent while parked and silent, while engines and gunfire still draw mobs to the vehicle. Also works as a fallback for other modded vehicles and shows up on the Stealth HUD.
- **New settings** (in config, `/mobsenses`, and the *Senses & World* screen): `flashlight_beam_enabled`, `flashlight_beam_range`, `flashlight_beam_angle`, and `vehicle_engine_range`.

### Русский

#### Добавлено
- **Фонарики и подствольные фонари TaCZ.** Добавлена поддержка *Flashier Flashlights* (включая слот Curios), подствольных фонариков TaCZ (*Gun Flashlight*, *TACZ Open Lights*) и других модов на фонарики. Мобы реагируют только на включённый и заряженный фонарик — выключенный, разряженный, убранный в инвентарь или переведённый в ИК-режим фонарь не выдаёт игрока. В темноте луч фонарика привлекает мобов при засветке (проходит через обычное стекло, но не сквозь стены) и отображается в Stealth HUD.
- **Техника Superb Warfare и сторонний транспорт.** Мобы теперь слышат шум двигателей (от тихих дронов и машин до танков и вертолётов), гудки, стрельбу из бортового вооружения (пулемёты, пушки, ракеты, бомбы, лазеры) и автономные турели. Внутри закрытой брони танков и БТР свет и запах крови не выдают экипаж, пока техника заглушена, а работающий мотор и выстрелы по-прежнему привлекают мобов. Также добавлена базовая поддержка другого модового транспорта и отображение шума в Stealth HUD.
- **Новые настройки** (в конфиге, командах `/mobsenses` и в GUI *Senses & World*): `flashlight_beam_enabled`, `flashlight_beam_range`, `flashlight_beam_angle` и `vehicle_engine_range`.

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
