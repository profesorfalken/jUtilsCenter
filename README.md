# jUtils Center

A desktop app that shows how your computer is doing at a glance:
what is using CPU and memory, how much disk space is left, how the
network is doing, which processes are open, and whether your security
settings are in order. No commands, no hidden menus.

![COMMAND theme](screenshots/overview-command.png)
![SIGNAL theme](screenshots/overview-signal.png)

The screenshots use demo data (`--mock`); the real app reads your own
machine, **read-only**: it never changes a single system setting.

## Download and run (no compiling)

The easiest way is the Linux package produced by every build:

1. Go to the **Actions** tab of this repository and open the latest
   completed run.
2. Download **jUtilsCenter-linux-app-image** and unpack it.
3. Run `./jUtilsCenter/bin/jUtilsCenter`.

It is self-contained (everything it needs is inside): nothing else
to install. For now the ready-made package is for **Linux**; on
Windows and macOS you still need to build from source (below).

## Changelog

### 0.3.1

- Lower CPU usage while the app is open: the interface refreshes less often and only redraws what changed
- The loading spinner now stops animating once data has arrived
- Fixed automatic screen-scale detection on HiDPI displays

### 0.3.0

- Faster and more consistent live CPU and memory readings on Linux and Windows, with the previous backend kept as a fallback
- Everything else continues to work as before

### 0.2.0

- Dropped JDK 25 requirement — now runs on **JDK 17+** (LTS)
- JavaFX lowered from 25 to 21 (compatible with Java 17)

### 0.1.0

- Initial release

## Build from source

You need **JDK 17 or newer** and **Maven**. Then:

```bash
mvn javafx:run            # start the app in development mode
./tools/package-linux.sh  # build the Linux package (target/package)
```

On Linux you need an X11/XWayland graphical session to see the
window. To try it without touching your real hardware:

```bash
mvn javafx:run -Djavafx.args="--mock"
```

## What you can see

- **Overview**: the overall health of your machine (performance,
  security, and whether the data is up to date), the key metrics with
  a 2-minute chart, the biggest consumers and the battery.
- **CPU, Memory and Sensors**: per-core load, memory used and
  available, temperatures and fans. If a value does not exist on your
  machine you will see `N/A` instead of an invented number.
- **Disk and Network**: space used and free on every mount, read and
  write speeds, network interface and total transferred data.
- **Processes**: the full list with search, who is eating CPU and
  memory, and the option to close a process (after confirming).
- **Software**: operating system, kernel, Java runtime and installed
  packages.
- **Security**: nine read-only checks (secure boot, disk encryption,
  firewall, SSH…) with a suggestion on how to fix anything that
  fails. If something cannot be verified, it says so honestly
  instead of giving a false pass.
- **Diagnostics**: the health of the app itself, with a button to
  copy a summary if something goes wrong.

## Two themes and two languages

The interface is in **English** by default, with Spanish available
in Settings. Choose between the **COMMAND** theme (dark with an
orange accent) and **SIGNAL** (a green terminal look); it applies
instantly and is remembered for next time. There is also a **privacy
mode** that hides the machine name, IPs, user names and commands.

Handy keys: `F1`–`F11` switch pages, `Ctrl+,` opens Settings.

## Contributing

Thanks for wanting to help! You do not need to be an expert: fixing
a translation, improving a theme or adding a check are all great
ways to start.

1. Fork the repository and clone it.
2. Create a branch for your change (`git checkout -b my-change`).
3. Make the change. Code and comments go in English.
4. Check everything still works: `mvn test`
5. Open a pull request explaining what you changed and why.

If you are not sure where to start, the missing pieces of the app
(GPU readings, more languages, Windows/macOS installers) make good
first projects. Bug reports with a screenshot help a lot too: tell
us what you did, what you expected and what happened instead.

## License

Apache License 2.0 (see `LICENSE`). Fonts (Barlow, VT323,
IBM Plex Mono) are OFL and third-party libraries keep their own
licenses; see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)
for the details.
