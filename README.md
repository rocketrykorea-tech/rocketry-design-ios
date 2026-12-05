# Rocketry Design for iOS

An offline iPhone and iPad app for designing model rockets and predicting their flights, based on [OpenRocket](https://github.com/openrocket/openrocket) 24.12. It is the iOS version of the Android app [Rocketry Design](https://github.com/rocketrykorea-tech/rocketry-design).

This is an independent app, **not an official OpenRocket app**. It comes with no warranty. Its results are estimates and do not show that a launch is safe.

The app shows its own pages (`web`) in a WKWebView. They use the same Java engine as the Android app, converted to JavaScript with [TeaVM](https://teavm.org) 0.17.0. Nothing is loaded from the internet.

## What is here

| Folder | Content |
|---|---|
| `app` | The Xcode project: the Swift app around the pages, the icon, and `app/Web`, which the scripts below make |
| `web` | The screens (HTML, CSS, JavaScript) |
| `engine/overlay` | Replacements for parts of Java that TeaVM lacks or handles differently (see below) |
| `engine/bridge` | The commands that the screens send to the engine |
| `engine/compiler` | The TeaVM settings and the step that prepares the classes for it |
| `engine/probe`, `engine/tools`, `ui-check.js` | Checks |
| `licenses` | The notices for the converter's runtime (TeaVM, JZlib) |
| `tools/teavm-0.17.0/SHA256SUMS.txt` | The TeaVM files that the build checks before it uses them |

The engine and the shared app code (engine access, drawing, settings, texts) are not repeated here. They are the source of the Android app, [rocketry-design](https://github.com/rocketrykorea-tech/rocketry-design): use the release with the same version as this one (tag `v2.4.2` for 2.4.2).

## Building

You need Windows, PowerShell 7 and JDK 17, and a Mac with Xcode for the app itself (this project uses [Codemagic](https://codemagic.io), see `codemagic.yaml`).

1. Get the Android source (`git clone --branch v2.4.2 https://github.com/rocketrykorea-tech/rocketry-design`) and build its engine as its README says: `./app/Build-Engine.ps1 … -Output ./build/engine.jar`.
2. Put the 30 JAR files of TeaVM 0.17.0 and its dependencies from Maven Central into `tools/teavm-0.17.0`: `teavm-tooling`, `-classlib`, `-core`, `-platform`, `-jso`, `-jso-apis`, `-jso-impl`, `-metaprogramming-api`, `-metaprogramming-impl`, `-extension-spi`, `-extension-spi-util`, `-extension-apis`, `-interop` and `-relocated-libs-asm`, `-asm-tree`, `-asm-analysis`, `-asm-commons`, `-asm-util`, `-hppc`, `-rhino` (all `org.teavm`, 0.17.0), `commons-cli` 1.11.0, `jzlib` 1.1.3, `joda-time` 2.12.2, `hppc` 0.10.0, `rhino` 1.9.1, and `asm`, `asm-tree`, `asm-analysis`, `asm-commons`, `asm-util` 9.10.1. The build stops if one of them differs from `SHA256SUMS.txt`.
3. Convert the engine and make the pages (`$src` is the Android source from step 1):

```powershell
$jdk = 'C:\path\to\jdk-17'
$core = "$src/engine/core/src/main/java/info/openrocket/core"
./Build-Engine-iOS.ps1 -Core $core -EngineJar $src/build/engine.jar -Jdk $jdk -Android $src/app -Main rocketry.offline.Bridge -Output engine.js
./Make-Web.ps1 -Android $src/app
```

The first script runs the Android source's PC checks, converts the motor data, and converts the engine (`build/js/engine.js`). The second writes `app/Web`: do not edit that folder. Then build `app/RocketryDesign.xcodeproj` with Xcode.

## Windows and web versions

The same pages (`web`) also make the Windows app and the web version. `app.js` asks the iOS app, the Windows app or the browser, whichever it runs in.

- **Windows** (`windows`): a small C# program that shows the pages in Microsoft Edge WebView2. It is compiled with the C# compiler that comes with Windows (.NET Framework 4.8), so no SDK is installed. Unpack the WebView2 SDK [Microsoft.Web.WebView2 1.0.4370.26](https://www.nuget.org/packages/Microsoft.Web.WebView2/1.0.4370.26) (a `.nupkg` is a zip file) into `windows/tools/webview2`, do step 3 above, then run `./windows/Build-Windows.ps1 -Android $src/app`. The program folder is `windows/build/Rocketry Design`, the zip is next to it. The open design is kept in `%LOCALAPPDATA%\RocketryDesign`.
- **Web** (`site`): after step 3, `./site/Make-Site.ps1 -Android $src/app` writes `site/build/app`, a page that can be installed and used offline. It is published at <https://rocketrykorea-tech.github.io/rocketry-design/app/>.

## Checks

- `Check-Engine.ps1` (same `-Core`, `-EngineJar`, `-Jdk`, `-Android`): compares the replacement classes with the JDK, and the answers and the shared self-test of the converted engine (run in headless Edge) with the same classes on the PC. Run the two commands of step 3 again afterwards, because it builds other entry points. Newer Edge versions (158 on this PC, 2026-12-02) print nothing when headless; then serve `check-page.html` as `index.html` next to the converted check (`script.js`) and the PC output (`pc.txt`) and open it in a browser: it applies the same rules.
- `ui-check.js`: uses the screens like a person would. Start `java ServeWeb.java app/Web 8765` (only reachable from this PC), open `http://localhost:8765/?test&lang=ko` (`test` replaces opening and saving files with stand-ins the check controls), load `ui-check.js` as a script, and run `await uiCheck()`. Keep the browser visible, or it can take more than a minute.

## What replaces parts of Java

`engine/compiler/Stage.java` replaces these by name in copies of the classes, so the same JAR can be tested on the PC:

- `Class.getMethod` (`Methods`): TeaVM can return a superclass's hidden static method. Saving an ORK file then lost parts of the rocket without an error.
- `Class.forName`: a generated table (`EngineClasses`).
- `String.format` (`Format`): TeaVM has no `%e` and `%g`, and its `%f` rounds differently.
- Text files (`Bundle`): TeaVM's `Properties` reader breaks Korean, Japanese and Chinese texts.
- `UUID`, `Collator`, `ConcurrentLinkedQueue` and the SAX types.

`engine/overlay` also has the XML parser, the preferences, the motor data format, logging and the text lookup. The conversion stops if a class comes from a source without a license notice.

## Licenses

- The app and OpenRocket: **GNU GPL, version 3 or later**, with OpenRocket's additional permission (`LICENSE.TXT`). OpenRocket is copyright © Sampo Niskanen and contributors.
- JTS, SLF4J and exp4j: see the Android source (`app/licenses/THIRD_PARTY.TXT`). TeaVM and JZlib: `licenses/THIRD_PARTY_IOS.TXT`. The Windows app also comes with the WebView2 SDK's files (BSD license, added by `Build-Windows.ps1`). The apps show all of them.
- The GPL does not give permission to use trademarks. The ROCKETRY name, logo and symbol belong to their owner. If you publish a changed version, use your own name, icon, bundle ID and contact details.

Questions: help@rocketryindustry.com
