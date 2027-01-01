# RealmLens

*[Leia em português](README.pt-BR.md)*

RealmLens scores hands of the card game *Fantasy Realms* from a photo. Point the camera at the cards at the end of a round, check the list of cards it recognised, and see the points of each card and the total of every player. It works entirely offline.

> Unofficial fan app. Not affiliated with Strohmann Games, WizKids or the game's publishers. It contains no artwork from the game.

## Download and install

Requires Android 10 or newer.

1. On your phone, open the [latest release](https://github.com/leonhgomes/realmscore-ocr/releases/latest) and download the file ending in `.apk`.
2. Open the downloaded file. If Android asks, allow your browser to install unknown apps.
3. Tap **Install**.

**To update,** download the new APK and install it over the old one. Your settings are kept. Do not uninstall the app first, as that erases them.

## Features

- **Recognises cards with the camera.** Card names appear live over the image, and the whole hand is read at once. Recognition happens on the device.
- **Scores the whole table.** Enter each player's hand and the discard pile, by photo or from a list, and see the scoreboard. One button clears everything for the next game.
- **Explains the score.** For each card you can see the bonuses, penalties and blanking effects that led to its points.
- **Cursed Hoard expansion.** Supports the new suits and the cursed items, which are also recognised in the photo. The expansion can be switched off in Options.
- **Languages.** The interface and card names are available in English, Brazilian Portuguese and German.

## Privacy

The only Android permission the app asks for is the camera. It has no internet permission, so photos and hands cannot leave your phone. There are no accounts, ads or trackers.

## Credits and thanks

RealmLens is a modified version (fork) of **[RealmScore](https://github.com/BastianSetter/realmscore)**, created by **[Bastian Setter](https://github.com/BastianSetter)**.

Thank you, Bastian, for building RealmScore and sharing it as free software. The scoring engine with the full rules of the game, the card data, the first version of the camera scan and much of the interface are his work. RealmLens would not exist without it.

The fork was started in December 2026 by [Leonardo](https://github.com/leonhgomes), based on RealmScore 1.4.0. It adds Portuguese, recognition of the expansion cards and cursed items, live recognition in the camera, and a screen that scores the whole table. The games, history and statistics of RealmScore are hidden here; if you want them, use the original app. Please report problems with RealmLens here, not to the original project.

Text recognition uses [Google ML Kit](https://developers.google.com/ml-kit/vision/text-recognition/v2), which is not free software.

## Building

Open the project in Android Studio and choose the `playDebug` variant, or run:

```
./gradlew :app:assemblePlayDebug
```

`assemblePlayRelease` produces an unsigned APK unless a `keystore.properties` file exists in the project root, with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`. That file and the key must never be committed.

## License

GPL-3.0-or-later, like the original. See [LICENSE](LICENSE).
