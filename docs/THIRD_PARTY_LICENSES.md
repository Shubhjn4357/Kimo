# Kimo Editor — Third-Party Licenses & Attribution Inventory

All upstream repositories audited in M0 remain strictly in `third_party/upstream/` for reference and are **excluded** from the production APK. Any algorithms or Kotlin files adapted into Kimo Editor preserve the required copyright and license notices below, and will be surfaced in the in-app **Third-Party Notices** screen (`M11`).

| Component / Repository | Upstream URL | Audited Commit SHA | License | Obligation & Status |
|---|---|---|---|---|
| **OpenMotion** | `https://github.com/Yuan-ManX/open-motion` | `1c93d99b064e8674f244a8f24227358ec6f61618` | **MIT** | Preserve MIT copyright & permission notice for adapted easing/keyframe/preset logic |
| **Cicada** | `https://github.com/wquguru/cicada` | `be9785d562dfcfd22e3d1753a991400c5781f330` | **Apache-2.0** | Preserve Apache-2.0 LICENSE/NOTICE and state modifications for adapted `Segmenter`/`VoiceGate`/audio logic |
| **Handy** | `https://github.com/cjpais/Handy` | `e95d488805ed95268f5f0e7482b806c4d9851d51` | **MIT** | Preserve MIT copyright & permission notice for adapted VAD smoothing, chunking, and resumable HTTP downloader patterns |
| **Shruti (Code & Weights)** | `https://github.com/udgamlabs/shruti` | `68a8d77e88e58ed1201cc20a9c4adc5d9750723f` | **Apache-2.0** | Preserve Apache-2.0 LICENSE and `NOTICE` file |
| **Cactus Runtime / Mirage** | `https://github.com/cactus-compute/cactus` / `Cactus-Compute/mirage` | Runtime v4.1.0 (pinned) | **Apache-2.0** | Preserve Apache-2.0 notice; verify model card terms per downloaded `.cact` weight |
| **Android Jetpack / Media3 / Compose / Room** | `developer.android.com` | Pinned via `libs.versions.toml` | **Apache-2.0** | Standard AndroidX attribution |
| **Bundled Fonts (`font-util`)** | Google Fonts (local `.ttf` in `res/font/`) | Verified at M1 install | **SIL OFL 1.1 / Apache-2.0** | Include exact font license notices in M11 |
| **Offline Translation Pack** | Evaluated in M7 (OPUS-MT / ML Kit) | Verified at M7 | **MIT / CC-BY-4.0 / Apache-2.0** | Verify exact model license before catalog inclusion |
