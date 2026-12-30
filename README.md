<img src="screenshots/icon-512.png" width="96" alt="">

# Mailbox

Email in black and white, where a swipe turns a page. It works with IMAP or POP3 and SMTP. For the [Mudita Kompakt](https://mudita.com/products/kompakt/) and other E Ink devices with Android 8 or later.

| | | | |
|---|---|---|---|
| ![The inbox](screenshots/1-inbox.png) | ![A message](screenshots/2-message.png) | ![A reply](screenshots/3-reply.png) | ![Display settings](screenshots/4-display.png) |

## Features

- **Your own accounts:** any server that speaks IMAP or POP3 and SMTP with a password.
- **Page turns:** a swipe moves one page and stops, with no scrolling or animation.
- **Easy reading:** black and white in the phone's own font, the message body included.
- **Dark mode:** from its own switch, or following the phone.
- **Lock screen:** with [Glance](https://github.com/wanderwildwood/hitome), the unread count shows there.

Everything it does, in detail: [the guide](docs/GUIDE.md).

## Push email

With folders set to push, Mailbox keeps a connection to the mail server open, so new mail shows up as it arrives. Android then asks for a notification to stay up. To hide it, press **Configure notification** on the Push info page and switch it off there; push keeps working. Or press **Disable push** there to check every so often, with no notification.

## Good to know

- There is no "Sign in with Google" or Microsoft. Gmail, Yahoo, AOL and Fastmail take an app password instead. Outlook.com cannot be used.
- On the Kompakt, DuraSpeed stops new mail being checked until Mailbox is switched on in its list. Mailbox shows a notification that helps; [the guide](docs/GUIDE.md#on-a-mudita-kompakt) has the steps.

## Install

Download [tayori.apk](https://github.com/wanderwildwood/tayori/releases/latest/download/tayori.apk) and open it on the phone. For updates, use [InkWell](https://github.com/kongeskog/inkwell) or [Obtainium](https://github.com/ImranR98/Obtainium).

## Privacy

Your mail goes between the phone and the servers you give it, and nothing is sent to the developer. Setting up an account looks up your provider, which tells the address's domain, not the address, to that domain, to Mozilla and possibly to Google Public DNS. Pictures in messages load only if you ask. The full list is in the [privacy policy](PRIVACY.md).

## Building

Needs JDK 21. The build is large.

```
./gradlew :app-thunderbird:assembleFossRelease
```

Without a signing key of your own in `signing/`, the APK comes out unsigned.

## Credits and license

A fork of [Thunderbird for Android](https://github.com/thunderbird/thunderbird-android), which was K-9 Mail before it, by MZLA Technologies and the Thunderbird and K-9 Mail contributors (Apache License 2.0, see [LICENSE-APACHE-2.0](LICENSE-APACHE-2.0) and [NOTICE](NOTICE)). Nearly all of it is theirs. [Lato](https://www.latofonts.com/), inside Mudita's MMD library, is by Łukasz Dziedzic ([SIL Open Font License 1.1](LICENSE-Lato-OFL.txt)).

[GPL-3.0-only](LICENSE). Questions and ideas: [Discord](https://discord.gg/UMW8yJg7dQ).
