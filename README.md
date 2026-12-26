# AstralSMP

A Paper plugin for an SMP where every player is given a star. Stars are powered by stardust, which you lose when you die. Landing hits fills a combo bar, and the Ocean star turns a full bar into a flow state.

## Stars

| Star | Status |
| --- | --- |
| Ocean | Passives, flow state and two abilities |
| Fire, Earth, Air | Combo bar only, no powers yet |

### Ocean

- **Passives:** water breathing and faster underwater mining.
- **Flow state:** land 5 hits in a row on the same target. For 15 seconds you get Speed II, Dolphin's Grace, Weaving and Conduit Power, your hits drown the target for 3 seconds, and cooldowns run 25% faster. Being hit by your target before the bar is full resets the combo.
- **Water Vortex** (swap hands key, `F` by default): a whirlpool in front of you that pulls in, damages and slows anything inside for 3 seconds.
- **Hot Bath** (sneak + swap hands key): a pool around you for 10 seconds. It heals you and players you trust, and damages other players through armour.

Abilities recharge faster with more stardust:

| Stardust | State | Water Vortex | Hot Bath |
| --- | --- | --- | --- |
| 3 | Shining | 75s | 60s |
| 2 | Lighted | 105s | 80s |
| 1 | Damaged | 150s | 105s |
| 0 | Dying | No powers | No powers |

## Stardust

- Players start with 3, which is also the maximum.
- Dying costs 1 stardust, which drops as an item.
- Right-click stardust to feed it to your equipped star.

## Commands

| Command | What it does |
| --- | --- |
| `/astral star` | Open the star slot to equip or unequip a star. Right-clicking an empty offhand slot in your inventory also works outside creative mode |
| `/astral info` | Show your star and stardust |
| `/astral withdraw [amount]` | Turn stored stardust into items |
| `/astral trust <add\|remove\|list> [player]` | Choose who your Hot Bath heals |
| `/astral ability <vortex\|bath>` | Use an Ocean ability without the keybind |
| `/astral start` | Admin: give a star to everyone online without one. Later joiners get theirs automatically |
| `/astral set <player> <type>` | Admin: set an online player's star |
| `/astral give <player> [amount]` | Admin: give 1-64 stardust items |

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

The combo bar uses a custom font from a resource pack. To play without it, set `use-resource-pack: false` in the config for a plain text bar.

Building the pack needs Python 3 and Pillow.

**Fedora**

```sh
sudo dnf install python3-pillow
python3 make_pack.py
```

**Ubuntu / Debian**

```sh
sudo apt install python3-pil
python3 make_pack.py
```

**Windows (PowerShell)**

```powershell
python -m pip install pillow
python make_pack.py
```

This creates `AstralPack.zip` for players to install, plus `flow_preview.gif` and `strip.png` to preview the bar.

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

## Configuration

Settings are in `plugins/AstralSMP/config.yml`. Restart the server after changing them.

| Setting | Default | Meaning |
| --- | --- | --- |
| `starting-stardust` | 3 | Stardust given with a player's first star |
| `animation-seconds` | 5 | Length of the star reveal |
| `use-resource-pack` | true | Use the custom bar instead of plain text |
| `flow-seconds` | 15 | Length of flow state |
| `hot-bath-seconds` | 10 | Length of Hot Bath |
| `vortex-damage` | 8 | Damage per second in Water Vortex |
| `hot-bath-damage` | 3 | Damage per second in Hot Bath |
| `drown-damage` | 2 | Damage per second while drowning |

Damage is in health points, so 2 is one heart. Player data is saved in `plugins/AstralSMP/players.yml`.

## Adding a star

Add it to `StarType.java` and to `STARS` in `make_pack.py`, in the same order. The frame counts in `StarBar.java` and `make_pack.py` must also match.
