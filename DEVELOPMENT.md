# Petrochemical Works development guide

## Baseline on December 29, 2026

The private GitHub main branch was verified at b73847a, version 0.8.60. The local development branch contains 0.8.61-rc1. It is a test candidate. The original integrated source is available at archive/rc1 (56a8d2a), which has independent ancestry. Use development/playtest-3 for future work and comparisons with main. The old Ports & Freight folder still exists in historical main. Its independent repository has the same five source revisions.

## What changed

- Towers gained configurable product outlets, feed checks, gas fractionation and tutorial changes. Preserve old tower saves.
- Valves pass suction or pressure from either side. Mixed pipe sizes, manifold settings, pipeline boosters, taps and distance losses have server checks.
- Power work covers breaker recovery, voltage matching, motor buffers, an extra-large motor and electrical connections. Power Grid is optional. Its terminal drops and mining tags are conditional.
- Machine work covers bucket interactions, cooling towers, heat exchange, foundation icons and removing parts one at a time. The DCS now asks for a plant name and supports renaming through the header.
- Leak and fire changes include spills, tank damage, ignition and extinguishing. A cache invalidation crash and a boundary case for nearby tanks were corrected.

## Where to resume

1. Read ../development/SESSION.md. Use the original playtest list and test guide together. Checkboxes are historical. Confirm behavior before marking an issue complete.
2. Play the tower and pump cases first, particularly 67–68, 76, 100 and 102. Try suction and discharge, reversed placement order and reconnecting on reload. Check 78 after leaving the breaker off, 84 with occupied faces, and 75 with a new and a saved plant.
3. Verify station 13 in a disposable world. The previous server stopped before the final measurements. Inspect guide13.py, t13.txt, t13l.txt and t13c.txt in ../development/world-tools. Confirm a single lever starts the skid, flowback accumulates and the comparison well stays idle. Recheck station 14, quench placement, station 16 under load and station 17 power. Verify the control room, fire demonstration and cracking furnace against the list. Leave the giant refinery benchmark (112) until last.
4. Check visuals, multiplayer, frame time, full pack startup, and a copy of a legacy world before release. No deployment was performed in this handoff.

## Build locally

Use Java 21, Minecraft 1.21.1, NeoForge 21.1.267, Create 6.0.10 and TFMG 1.3.3a-community. The two local worktrees have separate ignored run/mods directories. For a clean checkout use the local dependency snapshot. See ../development/README.md.

    export JAVA_HOME="$HOME/.local/jdks/jdk-21.0.13.1+2"
    ./gradlew --offline --no-daemon build

The mod is in build/libs. Use the wrapper directly here. tools/build.sh targets the former SMB workflow and can overwrite the cache. For a full asset rebuild run the following in order and review git diff. Python dependencies include NumPy and Pillow. The geometry pass uses GCC and OpenMP and may take minutes.

    for tool in plant_models tower_models shapes scenes content gen_data; do
        python3 "tools/$tool.py" || break
    done

Then run `python3 tools/check_models.py`. It finds models and textures that are named somewhere and do not exist, which no server test sees.

Java lives in src/main/java/dev/trey/tfmgpetro. Models come from tools and art. Edit tools/lang.d for English text. Keep goggle lines short. Recipes use real parts, with distinctive Mechanical Crafter patterns. Fluids require powered pumps except for intended gravity behavior. No free energy loops. Preserve FE fallback and optional Power Grid support. The recorded pack setting for forgeEnergyPerWatt was 0.184. Verify before assuming a live setting.

## Verification

Use a disposable checkout with a fresh run directory containing only test mods. Run one suite at a time. Replace plant with refinery, units, hand, pipes or wires for specific checks.

    ./gradlew --offline --no-daemon --console=plain runSelftest -Ppart=plant

Look for the mod's selftest DONE marker, every FAIL or exception, missing tags and recipe loading errors. For optional compatibility, put Power Grid in libs for compile-only use and leave it out of run/mods in the disposable checkout. Never run the harness against a personal save. The prior harness stopped test JVMs after DONE, so Gradle reported exit 143. A stopped task by itself proves nothing. The normal build succeeded separately.

The RC recorded 468 plant and 73 refinery pass lines with Power Grid and 391 plant pass lines without it. These include overlapping cases and skip messages. Zero mod assertion failures in those final logs. Native Power Grid acceleration was unavailable. See ../development/tests and ../development/builds/Playtest-3-checks.txt. Client UI and performance still require playtesting.
