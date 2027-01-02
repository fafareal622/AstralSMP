# AstralSMP

A Paper plugin for an SMP where every player is given a star. Stars are powered by stardust, which you lose when you die. Each star has its own bar, a flow state to fight your way into, and its own abilities.

## Stars

`/astral starinfo` explains all of this in game.

Every star has a **primary** ability (swap hands key, `F` by default) and a **secondary** ability (sneak + swap hands key). The Ocean, Fire and Blood stars also have a **tertiary** ability, used with `/astral ability tertiary`. Only you see the chat messages about your abilities, cooldowns and flow state. A ring of water, sparks, shadow, fire or blood circles your legs, so that others can see which star you have. Set `halo: false` in the config to turn it off.

### Ocean

- **Passives:** water breathing, faster underwater mining, and double damage with weapons of the water: tridents, thrown or in hand, and any weapon with Impaling or Riptide.
- **Bar:** fill 5 stages by hitting the same target. Only hits made with your attack cooldown recovered count. A mob is worth 1 stage and a player 1½. Wind charges never count as hits, for any star. Being hit by your target resets it.
- **Flow state:** a full bar gives you 15 seconds of Speed I, Dolphin's Grace, Weaving and Conduit Power. Your hits drown the target for 3 seconds and cooldowns run 25% faster.
- **Primary, Water Vortex:** a 7 block tall water tornado in front of you full of sparkles that pulls in and slows anything inside for 3 seconds, and deals 1.5 hearts a second through armour.
- **Secondary, Hot Bath:** a pool that follows you for 10 seconds. It heals you and players you trust and makes you all fire immune, and damages other players through armour. It puts out every fire it touches and turns lava into obsidian.
- **Tertiary, Fishies:** 15 random sea creatures appear in the 10x10 area around you, from cod to guardians. They never harm you or players you trust, and stay until they die or despawn like any other. Its cooldown is always 10 minutes, apart from the flow state's 25%.

### Velocity

- **Passives:** Speed I and Haste I.
- **Bar:** a segment sweeps back and forth. Hit something while it touches the line in the middle and the bar flashes and the speed meter goes up by a fifth, as long as your attack cooldown had recovered. The meter waits 2 seconds, then drains. From a third you have Speed II, and at maximum velocity Speed III.

| Speed meter | What you get |
| --- | --- |
| 1/3 | Haste II, Weaving and a white and yellow trail |
| 2/3 | Also sparks on the trail, and every hit takes 3 seconds off your cooldowns. Hit the same target 3 times without taking damage to flashbang it: 2 hearts, and players see only white for a moment |
| Full | Maximum velocity, this star's flow state: the meter can't go up, drains much more slowly, and you keep everything above until it is empty. You leave white and yellow afterimages, and every hit also strikes the target with lightning and resets Sonic Dash |

- **Primary, Sonic Dash:** dash 5 blocks. Anything you pass through is hit by an explosion of sparks.
- **Secondary, Supersonic Instinct:** a yellow ring surrounds you for 5 seconds, sparks crackle over you and you leave yellow, orange and white afterimages. You have Speed III and dodge every hit, blinking out of sight for a moment. Falling, drowning and the void still hurt.
- **Parry:** you have 1 second after each dodge to use Supersonic Instinct again and counter. The attacker takes the damage you dodged (2 to 10 hearts, before their armour) and is knocked back.

### Void

- **Passive:** every third hit (attack cooldown recovered, no damage taken in between) withers the target for 2 seconds and darkens the edges of their screen. It fills your bar by 10% for a player, 2% for a mob. The number under the bar shows how full it is, and a full bar is this star's flow state.
- **Primary, Shadow Swarm:** three wisps haunt the player within 10 blocks nearest your crosshair for 15 seconds. The target glows, and their whole view throbs in time with a heartbeat. Once a second one of them swoops around its target and bites through their chest for 1 heart, which armor doesn't reduce. The wisps that are left take turns, so it goes on until all three are gone. Otherwise they drift behind their target. Whoever destroys one takes 1.5 hearts, and you gain 10%.
- **Secondary, Gravitational Burst:** depends on your bar.

| Bar | Effect | Uses | Cooldown (shining / lighted / dying) |
| --- | --- | --- | --- |
| 30-64% | A 3x3 force field for 4 seconds, with atomic rings circling you and shadow afterimages. Each push deals 1.5 hearts, which armor doesn't reduce. Someone stuck in it is hurt once a second | 30% | 70s / 90s / 120s |
| 65-99% | A 6 block sphere: everything in it takes 2.5 hearts and is frozen as a black figure for 5 seconds, with dark screen edges | 65% | 110s / 140s / 170s |
| 100% | A black hole above you for 6 seconds that drags in players within 8 blocks and deals them 2.5 hearts a second, which armor doesn't reduce | 100% | 150s / 190s / 230s |

### Fire

- **Passives:** endless fire resistance, and Fire Aspect II on any weapon you hold for as long as you hold it. Lava and fire placed with a bucket or flint and steel you own (see [Owned items](#owned-items)) deal double fire damage to others.
- **Bar:** goes from white to orange to red and round again, each colour sliding in from the left and flashing as it reaches each colour. The colour nearest to when you use an ability decides what it does.
- The bar is shaped like the Ocean bar, in gold, orange and red, and wrapped in flames.
- **Small bar:** a full one is this star's flow state and unlocks Fireball, which uses all of it.
- **Primary, Ember Wave:** a wave of fire. Its damage can't be reduced, and its fire ignores Fire Resistance.
- **Secondary, Ignition Burst:** three abilities in one.
- **Tertiary, Fireball:** a fireball waits in front of you for up to 15 seconds. Punch it to launch it at the speed of a ghast's. It explodes like a charged creeper, sets the crater on fire and deals 6 hearts to full Protection IV diamond on a direct hit.

| Colour | Ember Wave | Ignition Burst |
| --- | --- | --- |
| White | 4 blocks, 40° wide, 1 heart, 4 seconds of fire | After a 2.5 second vortex, a 7x7 burst that knocks back like Knockback III and sets fire that burns three times as hard for 4 seconds |
| Orange | 6 blocks, 60° wide, 2½ hearts, 6 seconds of fire | A 12 block beam for 4 seconds, drawn at knee height so that it hides nobody. You can't move or be hurt. Each second it deals 1 heart that can't be reduced, stuns for 1.5 seconds and sets fire for 3. Stunned players can still be hurt by anyone, and can eat |
| Red | 8 blocks, 80° wide, 4 hearts, 8 seconds of fire | Fills half of the small bar |

### Blood

- **Passive:** every 3rd hit (attack cooldown recovered) pulls blood out of the target and into you. The bar then starts to glow red. Sneak when the glow is at its brightest and turns gold to catch the blood: 10% for a player's blood, 5% for a mob's. Sneak too early or too late and it is lost.
- **Blood Meter:** a full bar is this star's flow state. An ability drains it by 5% a second and lasts until it is empty, so only one can be going at a time. Catching more blood makes it last longer.
- **Primary, Heart Accumulation:** takes hearts from the player within 8 blocks nearest your crosshair and adds them to yours: 2 below half a bar, 3 from half. A player you trust is given that many instead, at no cost to you. Everyone's hearts go back to normal when it ends. It always leaves at least 1 heart.
- **Secondary, Bio Enhancement:** your 10 hearts turn dark red and are worth 20, with Regeneration II, Weaving and Resistance I.
- **Tertiary, Bloodlust:** needs a full bar. Strength II, Speed II, Weaving and a trail of blood, and hits heal you by the damage they deal, but you only have three quarters of your hearts.

## Crafting and the ritual

`/astral recipe` shows both recipes. Right-click a **Star Reroll** to change stars. To summon stardust, put a beacon on a 3x3 of gold, iron, diamond, redstone, lapis, coal, copper, emerald and netherite blocks and drop 3 player heads on it. The beacon's own beam rises for as long as the ritual lasts, with small copies of the nine blocks circling it, each giving off a Minecraft effect of its own. A wave of sparks rolls out every 5 seconds, and rockets go up when the ritual begins and when stardust forms. During the next 10 minutes, one player dropping a **Stardust Summoner** and a **Star Reroll** on the beacon summons 1 stardust only they can pick up.

### Cooldowns

Each ability's icon sits above the bar with a green `Ready`, a yellow `Active` while it is going, or the seconds left in red.

Abilities recharge faster with more stardust:

| Stardust | State | Water Vortex | Hot Bath | Fishies | Sonic Dash | Supersonic Instinct | Ember Wave | Ignition Burst | Fireball | Heart Accumulation | Bio Enhancement | Bloodlust |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 4-5 | Shining | 75s | 60s | 600s | 15s | 70s | 90s | 80s | 300s | 70s | 110s | 100s |
| 2-3 | Lighted | 105s | 80s | 600s | 20s | 95s | 120s | 110s | 360s | 100s | 150s | 130s |
| 1 | Dying | 150s | 105s | 600s | 35s | 140s | 160s | 150s | 420s | 150s | 200s | 210s |
| 0 | Dead | The star stops working | | | | | | | | | | |

## Stardust

- Players start with 5, which is also the maximum. It belongs to you, not your star: changing, rerolling or being given a star never changes it.
- Dying costs 1 stardust, which drops as an item. Your head drops too, and works for the ritual.
- Right-click stardust to feed it to your equipped star.
- A star can be taken out of its slot, but not dropped. It also stays with you when you die.

## God armor

The **God Helmet**, **God Chestplate**, **God Leggings** and **God Boots** are netherite armor that only admins can hand out, with `/astral giveitem`. Putting on all four makes the letters of an enchanting table circle your body for 3 seconds, and they spell "void". For as long as you wear them you have endless Fire Resistance, Speed I and Strength II. Use `/astral ability quaternary` for its **Special**:

- For 8 seconds, time runs five times slower for everything inside a clear ball, with rings running down it as if a drop of water landed on top, that reaches 10 blocks in every direction: mobs, other players, arrows, fireballs, falling blocks, TNT and dropped items. The ball appears around you and stays where you used it, even if you walk out. Walking, jumping, falling, attacking and mining are all slowed.
- You have Speed II. Your own time isn't slowed, and neither is that of what you ride, what you shoot and anyone else whose Special is on. Players in creative mode aren't slowed.
- Slowed players see a faint rainbow turning around the edges of their screen.
- You leave neon afterimages behind wherever you go, each in the pose you had there.
- A wave in the same colours runs out over the ground to the edge of the ball and back in at the end, and your hits burst into sparks.
- It ends early if you take a piece off. The cooldown is 100 seconds from when you use it.

Star abilities of slowed players still work at full speed, and so does swimming.

## Owned items

Tools, weapons, armour, buckets and potions belong to whoever crafts them, upgrades them at a smithing table, takes them out of a brewing stand or takes them from the creative menu. The owner is written on the item and never changes. Other items, and ones you find, trade for or pick up, get no owner.

## Combat

### Combat tag

Players who fight are in combat for 15 seconds after the last hit. Crossed swords beside the hotbar empty as the time runs out, with the seconds left next to them. `/astral combat` opens a menu to change everything about it:

| Page | What you can change | On by default |
| --- | --- | --- |
| Front | Whether tagging is on, and how long it lasts | On, 15 seconds |
| When you get tagged | Hits, projectiles, star abilities, explosions and mobs, and whether the attacker, the victim or both are tagged | All but mobs, for both |
| Blocked in combat | Ender pearls, chorus fruit, elytra, Riptide, spear lunges, flying, teleports, portals, commands, ender chests, totems, building, changing star | Elytra, flying, teleports, commands, changing star |
| Leaving in combat | Dying on the spot, telling everyone, whether lost connections and kicks count, extra stardust dropped, and a ban of 5 minutes to 7 days | Dying, telling everyone, lost connections |

Admins can always use commands. The commands everyone can still use are `allowed-commands` in `plugins/AstralSMP/combat.yml`. Stopping the server never punishes anyone.

### Item cooldowns

`/astral itemcd` opens a menu with every item that has its own cooldown. Add one from the suggestions, or by clicking it in your inventory. Each item has a table: a column for everyone and one for each star, and a row for out of combat and in combat. Click a cell, a star or a row to select it, and change it with the buttons below. Shift-click selects more than one.

A star without a time of its own follows everyone's, and a time that isn't set for combat is the same as out of it. If nothing is set, the item works as it does in Minecraft. The menu says what starts each item's cooldown. Swords, axes, spears and maces can't hit until it is over, and a totem can't save you.

### Death messages

A death caused by a star names the player and the ability, such as "Steve was boiled in Alex's Hot Bath". If something else finishes a player off within 10 seconds of an ability, that is added to the message.

## Commands

| Command | What it does |
| --- | --- |
| `/astral star` | Open the star slot to equip or unequip a star. Right-clicking an empty offhand slot in your inventory also works outside creative mode |
| `/astral starinfo [star]` | Open a menu that explains every star: its passives, bar, flow state, abilities and cooldowns |
| `/astral info` | Show your star and stardust |
| `/astral withdraw [amount]` | Turn stored stardust into items |
| `/astral trust <add\|remove\|list> [player]` | Choose who your Hot Bath heals and who Heart Accumulation gives hearts to. Players are told when you trust them, but not when you stop |
| `/astral ability <primary\|secondary\|tertiary>` | Use an ability without the keybind |
| `/astral ability quaternary` | Use the ability of a special item, for now the God armor |
| `/astral recipe` | Look at the crafting recipes |
| `/astral start` | Admin: give a star to everyone online without one. Later joiners get theirs automatically |
| `/astral set <player> <star>` | Admin: set an online player's star to `ocean`, `velocity`, `void`, `fire` or `blood` |
| `/astral rcd [player]` | Admin: reset a player's ability cooldowns |
| `/astral flowstate [player]` | Admin: put a player in their star's flow state |
| `/astral give <player> [amount\|reroll\|summoner]` | Admin: give stardust or a special item |
| `/astral giveitem <item> [player]` | Admin: give `god_helmet`, `god_chestplate`, `god_leggings`, `god_boots`, or all of them with `god_set` |
| `/astral combat` | Admin: open the combat tagging menu |
| `/astral itemcd` | Admin: open the item cooldown menu |

Admin commands need the `astral.admin` permission, which operators have by default.

## Building

You need **JDK 25 or newer**. You don't need to install Maven: the included `mvnw` script downloads the right version the first time you run it. The plugin targets Paper 26.3.

### 1. Install the JDK

**Fedora**

```sh
sudo dnf install java-25-openjdk-devel
```

The `-devel` package matters. Without it you only get the Java runtime, which can't compile code.

**Ubuntu / Debian**

```sh
sudo apt install openjdk-25-jdk
```

If your release doesn't have this package, use a JDK from [Adoptium](https://adoptium.net/temurin/releases/?version=25).

**Windows**

Install JDK 25 or newer from [Adoptium](https://adoptium.net/temurin/releases/?version=25).

### 2. Build the plugin

Run this from the project folder.

**Linux**

```sh
./mvnw package
```

**Windows (PowerShell)**

```powershell
.\mvnw.cmd package
```

The plugin is saved as `target/AstralSMP.jar`. Copy it into your server's `plugins` folder and restart the server.

### 3. Build the resource pack

The pack works on Minecraft 1.21.11 to 26.3. To let players on versions older than 26.3 join, the server needs ViaVersion and ViaBackwards. The pack draws the bars, cooldowns and white flash. The bars sit above the held item name and stay clear of all other text. The pack replaces Minecraft's text shader with each version's own plus a few lines that draw the flow state glow; all other text is drawn as usual. To play without it, set `use-resource-pack: false` in the config for a plain text bar.

The heartbeat's zoom needs **FOV Effects** (Options > Accessibility) above 0%, which it is by default.

Building it needs [Rust](https://rust-lang.org/tools/install/) 1.85 or newer.

**Fedora**

```sh
sudo dnf install cargo
```

**Ubuntu / Debian and Windows**

Install Rust with [rustup](https://rustup.rs). Packaged versions on older releases can be too old. On Windows it may ask you to install the Visual Studio C++ build tools.

Then run this from the project folder. It's the same on every system:

```sh
cargo run --release --manifest-path pack-builder/Cargo.toml
```

This creates `target/AstralPack.zip` for players to install.

The bars, screen overlays and item textures are drawn by `pack-builder/art.py` and committed under `pack-builder/assets/generated`. After changing it, run `python3 pack-builder/art.py` (needs Pillow and NumPy) and commit the results.

Update the plugin and pack together. Replace any older Astral pack in the client and reload resources with F3+T.

### Troubleshooting

**`release version 25 not supported`**: Maven is using an older JDK. Run `./mvnw -version` (`.\mvnw.cmd -version` on Windows) to see which one, then point `JAVA_HOME` at the newer JDK for the current terminal:

```sh
# Fedora
export JAVA_HOME=/usr/lib/jvm/java-25-openjdk
```

```sh
# Ubuntu / Debian (64-bit Intel/AMD)
export JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64
```

```powershell
# Windows: change the path to match your JDK folder
$env:JAVA_HOME = "C:\Program Files\Java\jdk-26.0.2"
```

**`./mvnw: Permission denied`** on Linux: run `chmod +x mvnw`.

## Automatic builds

GitHub Actions tests and builds the plugin and the pack on every push to `main` and every pull request. To download them, open the run on the [Actions](https://github.com/fafareal622/AstralSMP/actions) page and scroll to **Artifacts**.

### Making a release

1. Set the new version in `pom.xml` and `src/main/resources/plugin.yml`, then commit and push.
2. Tag that commit with the same version and push the tag:

```sh
git tag v1.2.3
git push origin v1.2.3
```

The jar and the pack then appear on the [Releases](https://github.com/fafareal622/AstralSMP/releases) page. If the versions don't match, nothing is published.

## Configuration

Settings are in `plugins/AstralSMP/config.yml`. Restart the server after changing them.

| Setting | Default | Meaning |
| --- | --- | --- |
| `starting-stardust` | 5 | Stardust given with a player's first star |
| `animation-seconds` | 5 | Length of the star reveal |
| `use-resource-pack` | true | Use the custom bars instead of plain text |
| `flow-seconds` | 15 | Length of Ocean's flow state |
| `drown-damage` | 2 | Damage per second while drowning |
| `vortex-forced-damage` | 3 | Damage per second in Water Vortex, ignoring armour |
| `hot-bath-damage` | 3 | Damage per second in Hot Bath |
| `hot-bath-seconds` | 10 | Length of Hot Bath |
| `meter-drain-seconds` | 20 | Time for a full speed meter to empty |
| `velocity-flow-seconds` | 45 | Length of Velocity's flow state |
| `dash-damage` | 28.6 | Sonic Dash damage before armour. This is 2.5 hearts to full Protection IV diamond, but 14 hearts to someone without armour |
| `instinct-seconds` | 5 | Length of Supersonic Instinct |
| `lightning-damage` | 5 | Lightning damage before armour |
| `flashbang-damage` | 4 | Flashbang damage, ignoring armour |
| `flashbang-seconds` | 1.5 | Time the screen stays white before it fades. 0 turns the white screen off |
| `fireball-damage` | 48.6 | Fireball damage on a direct hit, before armour. This is 6 hearts to full Protection IV diamond |
| `special-seconds` | 8 | How long the God armor slows time |
| `special-cooldown-seconds` | 100 | Time until it can be used again, counted from when it was used |

Damage is in health points, so 2 is one heart. Player data is saved in `plugins/AstralSMP/players.yml`, and what you change in the combat and item cooldown menus in `plugins/AstralSMP/combat.yml`.

## Code

- `Stars` passes hits, damage and ticks to each player's `Star`. There is one class for each star.
- `Combo`, `SpeedMeter`, `Sweep` and `Cooldowns` hold the rules. They don't need a server, so `RulesTest` can check them on every build.
- `CombatRules` holds and saves everything the admin menus change. `CombatTag`, `ItemCooldowns` and `KillCredit` act on it.
- `pack-builder` is a Rust program that draws the resource pack. The plugin itself is Java, because Paper only runs Java plugins.

### Adding a star

1. Add it to `StarType` and create its class in `Stars`.
2. Draw its bar and two icons in `pack-builder/src`, and give them characters in `main.rs`.
3. Add the same characters to `Glyphs`.
