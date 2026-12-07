# Mach Tunes

![Mach Tunes](app/src/main/res/drawable-xhdpi/banner.png)

One Android TV app for everything you listen to: internet radio, podcasts, music from your own server and audiobooks.

## Screenshots

<p>
  <img src="fastlane/metadata/android/en-US/images/tvScreenshots/1.jpg" width="49%" alt="Home with a featured station and recent listening">
  <img src="fastlane/metadata/android/en-US/images/tvScreenshots/2.jpg" width="49%" alt="A radio station playing, with saved stations on the right">
</p>
<p>
  <img src="fastlane/metadata/android/en-US/images/tvScreenshots/3.jpg" width="49%" alt="A podcast episode playing, with the show's episodes on the right">
  <img src="fastlane/metadata/android/en-US/images/tvScreenshots/4.jpg" width="49%" alt="An audiobook playing, with its chapters on the right">
</p>

## Features

- **Radio:** stations from the [Radio Browser](https://www.radio-browser.info/) directory, by country, popularity and genre. Favourite stations are kept on the TV.
- **Podcasts:** search and subscribe, with episode lists, speeds from 1.0 to 2.0, and the place you stopped kept for each episode. Subscriptions can be imported from an OPML file and kept in step with a gpodder account. Your own Podcast Index key adds a second search.
- **Music:** albums, artists, playlists and favourites from a server of your own that speaks the Subsonic protocol, such as Navidrome, with a queue, shuffle and repeat.
- **Audiobooks:** public-domain books from [LibriVox](https://librivox.org/), and books from an [Audiobookshelf](https://www.audiobookshelf.org/) server of your own, with chapters and the place you stopped.
- **Now playing:** the cover and controls on the left and a list on the right: the queue for music, a show's episodes, a book's chapters, or your favourite stations.
- **Home, Library and Search:** Home shows what you were listening to, Library shows what you saved, and one Search covers every kind.
- **Themes:** Dark and Light.
- **TV home screen:** rows for continue listening, favourite stations, podcasts, audiobooks, starred albums, playlists and favourite artists, on Android TV 8.0 or later. Only Continue Listening appears by itself; the others can be added from the home screen's settings.
- **Updates:** Settings → About → Check for updates downloads the latest release and opens Android's installer.

Everything streams; nothing is downloaded. Mach Tunes has no account and no server of its own.

## Requirements

Android TV 7.0 or later. Music and Audiobookshelf need a server of your own.

## Install

Download `mach-tunes-universal-release.apk` from [Releases](https://github.com/machtvapps/mach-tunes/releases/latest) and install it on the TV.

## Permissions

- **Internet:** to reach the directories, feeds and your servers.
- **All files access:** only if you turn it on, to choose an OPML file from the TV's storage in Settings → Import subscriptions.
- **Install unknown apps:** asked the first time you install an update from About.
- **TV home screen programs:** to put Mach Tunes rows on the Android TV home screen. Turn them off in Settings → Appearance.

## Your sign-in details

Server passwords and keys are stored on the TV, encrypted with a key held in the Android Keystore. They are sent only to the server you entered.

## Build

Requires JDK 17 or later and the Android SDK.

    ./gradlew assembleDebug

## Credits

Text is set in [Inter](https://github.com/rsms/inter), under the SIL Open Font License. Icons are [Cupertino Icons](https://github.com/flutter/packages/tree/main/third_party/packages/cupertino_icons), under the MIT License. Playback uses [AndroidX Media3](https://github.com/androidx/media); images load with [Glide](https://github.com/bumptech/glide), and SVG pictures are drawn with [AndroidSVG](https://github.com/BigBadaboom/androidsvg).

## License

GNU General Public License v3.0. See [LICENSE](LICENSE).
