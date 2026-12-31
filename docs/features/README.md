# Feature status

Use this list to check what works, what has been tested and what still needs a playthrough.
**Blank entries mean unknown.** Check the notes for the version, test scope and remaining gaps.

The notes below on quests, Ley Line Outcrops and Miliastra Wonderland refer to
[AstaPS 7.3.215](https://github.com/MeChen618/AstaPS/releases/tag/7.3.215) and the
[recommended resource revision](../../README.md#requirements) (`228a5c3`). Earlier test results are labeled by version.
When updating a status, record the server build, resource revision, steps tested, observed result and any remaining gaps.
Link the relevant issue, test or PR so others can repeat the check.

Each feature can have the following statuses:

| Status                                                                | Description                                                                                                                                                            |
| --------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| ![unknown](https://img.shields.io/badge/unknown-gray)                 | The feature has not been investigated sufficiently to determine its implementation state. An empty status means unknown.                                               |
| ![investigating](https://img.shields.io/badge/investigating-gray)     | Protocol analysis, reverse engineering, client inspection, or investigation of existing implementations is underway, but implementation status is not yet established. |
| ![not-implemented](https://img.shields.io/badge/not--implemented-red) | The feature is understood well enough to establish that the server does not implement it.                                                                              |
| ![in-progress](https://img.shields.io/badge/in--progress-yellow)      | Code is being developed, but the feature is not yet ready.                                                                                                             |
| ![implemented](https://img.shields.io/badge/implemented-yellow)       | The implementation is present, but it has not yet been demonstrated to satisfy the feature's expected behavior.                                                        |
| ![verified](https://img.shields.io/badge/verified-green)              | The feature has passed defined checks for its documented scope. This does not necessarily mean every edge case has been tested.                                        |
| ![complete](https://img.shields.io/badge/complete-green)              | All known requirements and acceptance criteria for the documented scope are implemented and verified. This is a stronger claim than simply working.                    |
| ![broken](https://img.shields.io/badge/broken-red)                    | The feature is present but fails a required behavior, or a regression has rendered it unusable. Use the Notes column to describe the failure.                          |
| ![unsupported](https://img.shields.io/badge/unsupported-purple)       | The feature is _intentionally_ unsupported, excluded from the project scope, or impossible to support under the current constraints. Explain the reason in Notes.      |

> [!NOTE]
> Much of the information in this document is based on the [Genshin Impact Fandom Wiki](https://genshin-impact.fandom.com/wiki/Genshin_Impact_Wiki). Data references are sourced from [Lunaris' API](https://lunaris.moe/) and/or [Project Amber's API](https://gi.yatta.moe/en/). Thank you to those contributors and sources.

# Game systems

## Exploration

See [Exploration documentation](./exploration.md) for more information.

| Feature           | Status | Notes |
| ----------------- | ------ | ----- |
| Player mechanics  |        |       |
| General mechanics |        |       |
| Obstacles         |        |       |
| Misc. mechanics   |        |       |

### Puzzles

| Feature         | Status | Notes |
| --------------- | ------ | ----- |
| Common puzzles  |        |       |
| Mondstadt       |        |       |
| Dragonspine     |        |       |
| Windrest Peak   |        |       |
| Temple of Space |        |       |
| Liyue           |        |       |
| The Chasm       |        |       |
| Chenyu Vale     |        |       |
| Inazuma         |        |       |
| Sumeru          |        |       |
| Fontaine        |        |       |
| Natlan          |        |       |
| Nod-Krai        |        |       |
| Snezhnaya       |        |       |

## Progression

See [Progression documentation](./progression.md) for more information.

| Feature                        | Status | Notes |
| ------------------------------ | ------ | ----- |
| Achievements                   |        |       |
| Adventure Rank and World Level |        |       |
| Adventurer Handbook            |        |       |
| Experience                     |        |       |
| Friendship Level               |        |       |
| Offering systems               |        |       |
| City Reputation                |        |       |
| Serenitea Pot                  |        |       |

## Quests

**How many quests can players finish?** The overall rate is unknown ([#334](https://github.com/MeChen618/AstaPS/issues/334)).
[PR #342](https://github.com/MeChen618/AstaPS/pull/342) found registered handlers for 25,822 of 26,401 quest execution entries in the 7.3 data.
The [coverage tool](../../tools/quest-coverage.py) counts each action at quest start, completion or failure. One quest can contribute many entries.
To verify a [quest](./quests.md), follow its prerequisites through normal play, complete its objectives and check the reward and saved progress after reconnecting.

| Feature                           | Status | Notes |
| --------------------------------- | ------ | ----- |
| Archon quests / Main story quests |        |       |
| Interlude quests                  |        |       |
| Story quests                      |        |       |
| World quests                      |        |       |
| Event quests                      |        |       |
| Commissions                       |        |       |
| Random Events                     |        |       |

## Activities

See [Activities documentation](./activities.md) for more information.

| Feature                       | Status                                             | Notes                                                             |
| ----------------------------- | -------------------------------------------------- | ----------------------------------------------------------------- |
| Domains                       |                                                    |                                                                   |
| Exploration                   |                                                    |                                                                   |
| Fishing                       |                                                    |                                                                   |
| Genius Invocation TCG         |                                                    |                                                                   |
| Imaginarium Theater           |                                                    |                                                                   |
| Ley Line Outcrops | ![implemented](https://img.shields.io/badge/implemented-yellow) | 7.1 fixed [manual interaction](https://github.com/MeChen618/AstaPS/pull/209) and [camp progression](https://github.com/MeChen618/AstaPS/pull/216). [In-game tests](https://github.com/MeChen618/AstaPS/issues/174#issuecomment-6360065317) covered Revelation rewards with resin spending disabled. [PR #300](https://github.com/MeChen618/AstaPS/pull/300) fixed and tested the 40-resin double claim in 7.2. **Unknown on 7.3**. With `resinUsage=true`, check both Wealth and Revelation in game for a 40-resin deduction, two reward rolls and progression to the next camp. |
| Repertoire of Myriad Melodies |                                                    |                                                                   |
| Spiral Abyss                  |                                                    |                                                                   |
| Stygian Onslaught             |                                                    |                                                                   |
| Travelers' Tales              |                                                    |                                                                   |
| Valiant Chronicles            |                                                    |                                                                   |
| Miliastra Wonderland | ![implemented](https://img.shields.io/badge/implemented-yellow) | Basic [local hall, profile and avatar support](../beyond-services-7.2.md) is present in the [server code](../../src/main/java/emu/grasscutter/game/beyond). Full 7.3 gameplay coverage is **unknown**. [#338](https://github.com/MeChen618/AstaPS/issues/338) has no confirmed roadmap. |
| Edge of Survival              |                                                    |                                                                   |
| Reset                         |                                                    |                                                                   |

## Items, Shops and Crafting

See [Items documentation](./items.md) for more information.

| Feature        | Status | Notes |
| -------------- | ------ | ----- |
| Inventory      |        |       |
| Food & Potions |        |       |
| Gadgets        |        |       |
| Shops          |        |       |
| Crafting       |        |       |
| Forging        |        |       |
| Cooking        |        |       |
| Processing     |        |       |

## Combat

General combat only. For specific monsters, see [Enemies](#enemies). For playable characters' attack, skill, burst, talents or passives, see [Characters](#characters).

See [Combat documentation](./combat.md) for more information.

| Feature                        | Status | Notes |
| ------------------------------ | ------ | ----- |
| General Combat                 |        |       |
| Elements & Elemental Reactions |        |       |
| Team Bonus                     |        |       |
| Attributes                     |        |       |
| Mechanics                      |        |       |

## Enemies

See [Enemies documentation](./enemies.md) for more information.

| Feature         | Status | Notes |
| --------------- | ------ | ----- |
| Common Enemies  |        |       |
| Elite Enemies   |        |       |
| Normal Bosses   |        |       |
| Weekly Bosses   |        |       |
| Special Enemies |        |       |
| Wildlife        |        |       |

## Characters

See [Characters documentation](./characters.md) for more information.

| Feature                | Status | Notes |
| ---------------------- | ------ | ----- |
| Levelling & Ascensions |        |       |
| Talents                |        |       |
| Constellations         |        |       |
| Weapons                |        |       |
| Artifacts              |        |       |
| Friendship             |        |       |
| Dressing Room          |        |       |

## Account

See [Account documentation](./account.md) for more information.

| Feature              | Status | Notes |
| -------------------- | ------ | ----- |
| Login/Register       |        |       |
| Multiplaform support |        |       |
| Paimon Menu          |        |       |
| Mail                 |        |       |
| Party                |        |       |
| Photo mode           |        |       |
| Shortcut wheel       |        |       |
| Quick start          |        |       |

## Multiplayer

See [Multiplayer documentation](./multiplayer.md) for more information.

| Feature    | Status | Notes |
| ---------- | ------ | ----- |
| Co-Op Mode |        |       |
| Friends    |        |       |
| Chat       |        |       |

## Monetization

See [Monetization documentation](./monetization.md) for more information.

| Feature                         | Status | Notes |
| ------------------------------- | ------ | ----- |
| Battle Pass                     |        |       |
| Blessing of the Welkin Moon     |        |       |
| Character Outfits Shop          |        |       |
| Gift Shop                       |        |       |
| Paimon's Bargains               |        |       |
| Genesis Crystal                 |        |       |
| Primogem                        |        |       |
| Original Resin                  |        |       |
| Wishes                          |        |       |
| Time gatekeeping configurations |        |       |

# Server administration

TODO
