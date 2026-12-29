# Attribution and data

- Sakina TV builds on [CleanYourTV](https://github.com/Gathin23/cleanyourtv), copyright 2026 Gathin. See [MIT license](LICENSE).
- Outfit is distributed under [SIL OFL 1.1](launcher/FONT-LICENSE-OFL.txt).
- The on-device artwork model is distributed with its [license](launcher/app/src/main/assets/modesty-license.txt). Its decisions are approximate.
- The public edition uses the November 2026 [Raed Addala dataset](https://www.kaggle.com/datasets/raedaddala/100000-movies-100-years-of-data-rich-metadata) for the local IMDb Parents Guide category index. See [source notice and license](launcher/app/src/main/assets/parents-guide-sources.txt). Regenerate with `python tools/guide_index.py PATH_TO_ARCHIVE.zip`. The index stores identifiers and severity levels only. It is a snapshot and may differ from current votes.
- The themed mosque scenes are generated illustrations. Recitation links refer to MP3Quran. No recitation recordings, movies or broadcasts are bundled. Network media belong to their respective owners.
- Gradle wrapper and build tools, AndroidX, TensorFlow Lite and ZXing use their upstream licenses including the [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0). NanoHTTPD is distributed under [BSD 3-Clause](https://github.com/NanoHttpd/nanohttpd/blob/master/LICENSE.md).
