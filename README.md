# LahLah Post for Android

Two kinds of post, sent with your own accounts:

- **Video marketing:** choose a video, write the words once or let AI write them for each channel, and post it to YouTube, TikTok and Instagram Reels.
- **Social marketing:** say what the post is about and AI writes one for Facebook, LinkedIn and Instagram, with an AI image, your own photo or no image.

The app is a client of the [LahLah Post](https://socialmediapost.tertiaryinfotech.com) website: accounts, channels, scheduled posts and history are the same in both.

## Build and test

```bash
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
./gradlew :app:installDebug
./gradlew :app:testDebugUnitTest
./gradlew :app:connectedDebugAndroidTest   # needs an emulator or phone
./gradlew :app:bundleRelease               # signed when keystore/ is present
```

Needs Android 8.0 or later. Debug builds accept these launch options:

```bash
adb shell am start -n sg.com.tertiarycourses.lahlahpost.debug/sg.com.tertiarycourses.lahlahpost.MainActivity \
  --es server http://10.0.2.2:3000   # another server
  --ez demo true                     # answers from memory, no account needed
  --ez reset true                    # start signed out
```

`scripts/make_keystore.sh` makes the upload key. `scripts/play_release.py` publishes to Google Play.

## Privacy

Passwords for the social networks are typed on each network's own sign-in page, never in the app. The account can be deleted in the app.
[Privacy](https://www.tertiaryinfotech.com/privacy) and [Terms](https://www.tertiaryinfotech.com/terms).
