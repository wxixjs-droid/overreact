# Overreact 1.2.0

- Added Shy, Genki and Cool alongside the original Tsundere delivery. The four sets share 64 recorded lines. Try them in the Audio tab.
- Removed the J picker and manual reaction requests. Reactions trigger through gameplay.
- The mannequin now advances every half second by default, including after severe Gloom.
- A camera turn no longer ends a reaction when its player goes off screen. First-person effects keep their position as they fall.
- Fixed the dark exclamation mark with world lighting off. Raised the Gloom stripes and kept punctuation together on impact.
- Fixed server settings arriving late on some connections and preserved existing preferences when upgrading.
- Changed the default settings shortcut to the left bracket key. Existing key bindings are preserved.

# Overreact 1.1.1

- Restored the original 1.0.2 gaze, turn and failed placement triggers, including the original cooldown defaults.
- Added 20 Japanese voice cues across nine reactions. Gloom picks a line based on severity. Other reactions use a shared event seed to choose takes.
- Added a Japanese voice acting toggle in General and retained the nine classic sound effects.
- Updated the localized trigger hints. Kept the J menu and the three new gameplay reactions.

# Overreact 1.1.0

- Added Affection, Joy and Panic with original icons, beveled models, animations and world collisions.
- Added nine positional sound effects with a master switch, volume control and manual preview.
- Added the optional J menu with keyboard shortcuts, cooldowns and server-side validation.
- Tightened gesture detection, narrowed the focus area and canceled pending reactions during combat and item use.
- Added an independent switch for turn reactions and translated trigger hints on reaction cards.
- Extended the mannequin demo, preserved old settings and updated the network protocol to v2.

# Overreact 1.0.2

- Aligned reaction groups to the camera and preserved their orientation at release.

# Overreact 1.0.1

- Added gravity, ground collisions and bouncing to all reactions.

# Overreact 1.0.0

- Added gaze and turn detectors, including the shared Anger and Baka state machine.
- Added three levels of Gloom based on server-side gameplay events.
- Added a mannequin demo for solo play and a configurable valuable item tag.
- Added versioned Fabric payloads, server validation, per-reaction cooldowns and rate limits.
- Added head-pose tracking, world-space motion, block surface detection and fading between reactions.
- Connected local display filters and added read-only server information to the settings screen.
- Added English and Russian translations, a 512×512 icon and automated checks.
