# Chaosglotze – notes for agents

Android TV app for media.ccc.de: one module `app` (Kotlin, Compose for TV, Media3), website in `site/`.

- Code, comments, commits: English. UI strings: `values/strings.xml` (en) and `values-de/strings.xml` (de), always both.
- `data/` and the `*Logic` files are plain Kotlin without Android; test them in `DataTest.kt`.
- Pages are shown by `nav/Shell.kt` from the back stack in `nav/Navigator.kt`. Every page needs something focusable,
  otherwise the rail takes the focus. Focus is remembered per page (`ui/Focus.kt`).
- Heading font Space Grotesk, body Figtree. Conference logos stay the original ones; tune background and scale in
  `site/config/conferences.json` and raise `version` there. Installed apps load it from the website.
- `AppTest.kt` drives the real app with remote keys and recorded API answers and takes the screenshots. After a UI
  change: `./gradlew :app:recordRoborazziDebug`, then look at the pictures. If a test asked for new pictures, run
  `tools/fetch_test_images.py` and record again.
- `site/img/*.webp` are these screenshots (`convert <png> -resize 1600x -quality 84 <webp>`), also used by the README.
- CI plays a talk and a live stream on a TV emulator (`tools/tv_smoke_test.sh`, pictures in the artifact `tv`).
- Release: change `version.txt` and push to `main`. The signing key is only in the repository secrets
  `CG_KEYSTORE_BASE64` and `CG_KEYSTORE_PASSWORD`; it must never change, or installed apps cannot update.
