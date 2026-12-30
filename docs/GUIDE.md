# 便り tayori — Mailbox

Mailbox for an E Ink phone: IMAP or POP3 in, SMTP out, in black and white, and a swipe turns
a page.

*Tayori* is 便り — word from someone: a letter, news, the thing you hope is in the box.

Built for the [Mudita Kompakt](https://mudita.com/products/kompakt/), whose 4.3" panel has
sixteen grays, a slow redraw, and is read outdoors as often as indoors.

Fork of [Thunderbird for Android](https://github.com/thunderbird/thunderbird-android),
which was K-9 Mail before it, with the mail itself left as they built it and the screen
redrawn for this one.

| | |
|---|---|
| ![The inbox](../screenshots/1-inbox.png) | ![A message](../screenshots/2-message.png) |
| ![A reply](../screenshots/3-reply.png) | ![Display settings](../screenshots/4-display.png) |

## What changed from Thunderbird

- **Black and white, in the phone's own font**, the message body included.
- **A swipe turns one page and stops**, in the inbox, in a message and in settings. In
  settings a page holds whole rows: one that does not fit at the foot waits for the next page.
  In the inbox the message the foot cuts through shows there, and opens the next page whole.
  In a message, the line the old page cut through opens the new one. Nothing scrolls on its own
  and nothing animates.
- **No avatars and no icons on settings rows.** The name is the thing.
- **Dialogs and menus are white inside a black rim**, and never gray out the screen behind
  them.
- **It opens on your address.** No welcome page and no Thundermail.
- **Dark mode**, from its own switch in Settings, or following the phone's dark setting. On KompaktOS the
  phone's own dark mode and text size are used, and Mailbox shows no setting for either.
  Pictures in a message keep their colors.

## On the lock screen

With [Glance](https://github.com/wanderwildwood/hitome) installed, how much mail is unread shows
on the Kompakt's lock screen, beside Messaging's count. The switch is in Settings.

## Signing in

Any server that speaks IMAP or POP3 and SMTP with a password. Setting up an account, it
looks up how to reach your provider (Gmail, iCloud and Zoho are already known to it and need no
lookup); if it cannot find out, you fill the servers in by hand.

Needs Android 8.0 or newer.

**There is no "Sign in with Google" or Microsoft.** Those sign-ins are registered to
Mozilla's app, not to this one. Gmail, Yahoo, AOL and Fastmail take an app password
instead, made in the account's own security settings. Outlook.com no longer accepts one,
so it cannot be used here.

## What it sends where

Your mail goes between the phone and the servers you give it, and nowhere else. Setting up
an account also asks the address's own domain, and Mozilla's list of providers at
`autoconfig.thunderbird.net`, how to reach them; Mozilla is told the domain, not the
address. The lookup of the domain's mail server may fall back to Google Public DNS, which is
then told the domain too. Pictures in a message are not fetched unless you ask, per message or for an account. See [PRIVACY.md](../PRIVACY.md).

## On a Mudita Kompakt

DuraSpeed, a MediaTek service on the Kompakt, closes installed apps a few minutes after the
screen goes dark and keeps them closed until they are opened again. For Mailbox that means new
mail is not looked for until you open the app. Mudita's own apps are on its allow list; this one
has to be added, once.

Kompakt's Settings has no way in to DuraSpeed: no menu entry, and no search box to look for it
in. Its own screen will not open for another app either, but its App info page will. While Mailbox
is at risk it keeps a notification up saying so; tapping it gives **Open DuraSpeed**. Then, on
the phone:

1. Tap **Open** on DuraSpeed's App info page.
2. Switch **Mailbox** on in the list. **On means allowed** to run in the background, which is
   easy to read the wrong way round. Switching DuraSpeed off at the top works too, for every app.
3. Back in Mailbox, answer **It's switched on**. Mailbox cannot read DuraSpeed's list, so this is how
   it knows; if DuraSpeed shuts it down anyway, the notification comes back.

## Push email

With an account's folders set to push, Mailbox keeps a connection open to the mail server so new
mail shows up as it arrives. Android then asks for a notification to stay up while Mailbox runs in
the background. It can be hidden: **Configure notification** on Mailbox's Push info page opens that
one notification's settings, and switching it off there leaves push working. Mail that need not
come at once can be checked every so often instead: **Disable push** on the same page, and then no
notification is needed.

## Getting it, and keeping it

Download <https://github.com/wanderwildwood/tayori/releases/latest/download/tayori.apk> and
sideload it. That address always points at the newest release, and every release publishes a
`.sha256` beside the APK.

For updates, add this repository to [Obtainium](https://github.com/ImranR98/Obtainium):

    https://github.com/wanderwildwood/tayori

**The application id is settled** — updates install over what you have, keeping your
accounts and mail. It installs beside Thunderbird rather than over it.

Questions, ideas, or just saying hello: the wander the dev Discord, <https://discord.gg/UMW8yJg7dQ>

## Building

```
./gradlew :app-thunderbird:assembleFossRelease
```

JDK 21. The build is large: Gradle and Kotlin are each held to 4 GB in `gradle.properties`.

A release is signed by a keystore in `signing/`, which is not in this repository. Without
it the release APK builds **unsigned** and will not install anywhere — there is no
fallback key by design.

## Credit

Thunderbird for Android by MZLA Technologies and the Thunderbird and K-9 Mail contributors,
Apache License 2.0 — nearly all of this is theirs, and its history is kept here whole. The
libraries it bundles are each under their own license.

[Lato](https://www.latofonts.com/), which comes inside Mudita's MMD library, is by Łukasz Dziedzic,
SIL Open Font License 1.1
([LICENSE-Lato-OFL.txt](../LICENSE-Lato-OFL.txt)).

## License

**GNU General Public License, version 3 only (GPL-3.0-only).** See [LICENSE](../LICENSE). Thunderbird's own code
remains under the Apache License 2.0 ([LICENSE-APACHE-2.0](../LICENSE-APACHE-2.0), [NOTICE](../NOTICE)),
which lets it be carried into a GPL work.

Copyright © wander wildwood for the changes, and © the Thunderbird and K-9 Mail authors for
everything else.
