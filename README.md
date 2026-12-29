# <img src="./app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="48"> MP Manager

MP Manager is a free Material Design file manager for Android. It offers an open source alternative to MT Manager.

![MP Manager screenshot](./images/Ss1.png)
![MP Manager screenshot](./images/Ss2.png)

[![GitHub Release](https://img.shields.io/github/v/release/AbdurazaaqMohammed/MP-Manager?style=for-the-badge&logo=github&label=Download&color=purple)](https://github.com/AbdurazaaqMohammed/MP-Manager/releases)

[![Telegram Discussion](https://img.shields.io/badge/Telegram%20Discussion-2CA5E0?style=for-the-badge&logo=telegram&logoColor=white)](https://t.me/MP_Manager_Discussion)

[![Donate](https://img.shields.io/badge/Donate-0079C1?style=for-the-badge&logo=paypal)](https://paypal.me/AbdurazaaqMohammed)

MP Manager browses and manages local, root, and network storage in two panes. It also supports APK signing, decompilation, editing, patching, and dumping. Full documentation with screenshots is available on the [website](https://abdurazaaqmohammed.github.io/mpmanager.html).

## Features

| Area | Highlights | Docs |
|---|---|---|
| File Manager | Dual pane navigation, advanced search (including inside archives), archives browsed as folders (ZIP, RAR, zst, backups), recycle bin, checksums, root / Shizuku / Dhizuku access | [File Manager](https://abdurazaaqmohammed.github.io/mpmanager/file-manager.html) |
| Network | FTP and SFTP servers, FTP and SFTP clients, FTPS, WebDAV and SMB clients, server discovery, encrypted saved profiles | [Network](https://abdurazaaqmohammed.github.io/mpmanager/network.html) |
| Media | Audio and video player with background mini player, image editor, EXIF editing, PDF viewer, SVG rendering and native Lottie preview | [Media](https://abdurazaaqmohammed.github.io/mpmanager/media.html) |
| APK Tools | Install and sign APKs, decompile and build, privacy audit and sanitization, APK protection detection, JADX decompilation, multi-DEX browsing, dex and ARSC editors, manifest quick edit, AAPT2 optimization, LSPatch integrated mode, IL2CPP dumper, Jiagu unpacker, native library patcher | [APK Tools](https://abdurazaaqmohammed.github.io/mpmanager/apk-tools.html) |
| Editors | Text editor with syntax highlighting and AXML decoding, custom syntax import and export, JSON translation mode, structured code formatter, hex editor, compare text, archives, resources and dex files | [Editors](https://abdurazaaqmohammed.github.io/mpmanager/editors.html) |
| Tools | Command Shell, Smart App Ops, SetEdit, SQLite viewer and editor, partition dumper, boot image tools, ARM64 disassembler, File Crypto and Decryption, Web Preview Studio, Logcat reader, OCR, Tasks panel, theme editor, plugins and tool packs | [Tools](https://abdurazaaqmohammed.github.io/mpmanager/tools.html) |
| AI and MCP | Built-in MCP server: let AI tools drive the app's file, ZIP and APK engines with a strict access policy | [AI and MCP](https://abdurazaaqmohammed.github.io/mpmanager/ai-mcp.html) |

## Download

Grab the latest APK from [Releases](https://github.com/AbdurazaaqMohammed/MP-Manager/releases). Minimum Android version is 6.0.

## Contributing

Pull requests are welcome. Read these standards before you change application code:

- [Three-layer architecture standard](docs/THREE_LAYER_ARCHITECTURE.md)
- [UI standard](docs/UI_STANDARD.md)
- [Public API catalog](docs/PUBLIC_APIS.md)
- [Developer interface usage guide](docs/DEVELOPER_INTERFACE_GUIDE.md)
- [Current project structure and memory](docs/PROJECT_MEMORY.md)

To extend MP Manager with plugins, use the [third-party plugin guide](docs/THIRD_PARTY_PLUGINS.md) and the [standalone plugin template](samples/plugin-template/). Build plugins in their own repositories with the [plugin SDK](plugin-sdk/). Plugins do not need a host signing key or in-process code loading.

## Translations

The app supports English and 16 translated languages. The APK ships English resources only, and the app downloads other languages on demand. Translated languages include Russian, Simplified Chinese, Spanish, Indonesian, Arabic, Persian, and Thai. More translations cover Turkish, Vietnamese, German, French, Hindi, Italian, Japanese, Korean, and Portuguese. New translations are welcome via pull request. See [Downloadable Language Packs](docs/LANGUAGE_PACKS.md) for the pack format and build steps.

## Why is AI used to develop MP Manager?

I started MP Manager almost ten years ago and planned it for years with little progress. The app barely worked at first, so I delayed posting it on GitHub. AI development helped me advance MP Manager much faster.

Some people claim AI only helps unskilled developers. I believe AI helps regular people build alternatives to paid software. Companies profit from AI, yet some campaigns encourage users to reject it. I want you and me to build tools that serve our own needs.

So far I have not spent money on AI for MP Manager. You can use AI to contribute to MP Manager yourself.
Some free AI services provide referral credits for my usage. Use these referral links if you want to support them:
  * [WorkBuddy](https://workbuddy.ai/invite?code=KGGFX6GZ) offers monthly credits and promotions for DeepSeek, GLM, MiniMax, and other models.
    * You have to download the program and send at least one message (no charge) for me to get credits.
  * [ZCode](https://zcode.z.ai/invite/CW3JK87H) offers GLM 5.3/Flash with regular free promotions like 500 million free tokens on weekends.
    * You have to download the program and complete onboarding (no charge) for me to get credits.
* If the app gets more pull requests it may become eligible for the free [Claude for Open Source](https://claude.com/contact-sales/claude-for-oss) program

## License

MP Manager is licensed under the [GNU GPL v3](LICENSE).
