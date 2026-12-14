# ChristmasCalendar

A small Paper plugin (Minecraft 1.21.11) that adds a Christmas advent calendar: one gift per day, December 1–25.

## How it works

- `/christmas calendar` opens a 6-row chest with 25 days.
  - Today: gift head with a glint, click to open.
  - Future days: locked gift heads.
  - Collected days: lime glass pane. Missed days: gray glass pane (missed gifts can't be claimed later).
  - Each day can be claimed once per player. A day without a gift shows a message.
- `/christmas calendar set <1-25>` (permission `christmascalendar.admin`, default: op) opens a chest. Put the gifts for that day in it and close it to save.
- `/christmas calendar get <1-25>` (admin) gives you the gift of any day, without marking it as collected.
- `/christmas calendar reset [player]` (admin) clears who collected which day, for everyone or one player. Gifts are kept.
- The calendar closes after December 25.

## What it touches

- No network access, no external commands, no other plugins needed.
- It only writes three files in `plugins/ChristmasCalendar/`:
  - `config.yml` – time zone (default `GMT+2`) and the gift head texture
  - `gifts.yml` – the gifts for each day
  - `claims.yml` – which days each player (by UUID) has claimed

All the code is in one file: `src/main/java/christmascalendar/ChristmasCalendar.java`.

## Build it yourself

Requires Java 21 and Maven:

```
mvn package
```

The plugin jar is created in `target/ChristmasCalendar-1.0.0.jar`. Put it in the server's `plugins` folder and restart.
