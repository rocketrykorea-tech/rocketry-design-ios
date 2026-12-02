// SPDX-License-Identifier: GPL-3.0-or-later
// Store screenshots: only in builds made with SCREENSHOTS (codemagic.yaml, ios-screenshots). The app
// that is distributed does not contain this file's code.
#if SCREENSHOTS
import WebKit

enum Screenshots {
    /// "-RocketryScene N" sets up scene N (1-7, the same scenes as the Google Play screenshots).
    static var script: WKUserScript? {
        let arguments = ProcessInfo.processInfo.arguments
        guard let at = arguments.firstIndex(of: "-RocketryScene"), at + 1 < arguments.count,
              let scene = Int(arguments[at + 1]), (1...7).contains(scene) else { return nil }
        return WKUserScript(source: source.replacingOccurrences(of: "SCENE", with: String(scene)),
                            injectionTime: .atDocumentEnd, forMainFrameOnly: true)
    }

    /// Uses the page's own functions (app.js), as a person would by tapping.
    private static let source = """
    (async () => {
      const wait = ms => new Promise(done => setTimeout(done, ms));
      while (document.body.dataset.ready !== 'true') await wait(200);
      const idle = async () => { await wait(300); while (busy) await wait(100); await wait(300); };
      const build = () => {
        edit('build', ['Bodytube']);
        edit('build', ['Trapezoidal']);
        edit('buildMotor', [info.defaultMotor, info.defaultDelay]);
        edit('build', ['Parachute']);
      };
      const example = async () => {
        adopt('', () => call('open', exampleOf('simple').ork, ''), '');
        await idle();
      };
      const fly = async () => {
        showTab('launch');
        simulate();
        await idle();
      };
      dirty = false;
      newDesign();
      await idle();
      switch (SCENE) {
        case 1: break;
        case 2: openExamples(info.examples[0]); break;
        case 3: build(); say(''); ui.pages.design.scrollTop = 0; break;
        case 4: build(); say(''); openPart(S.built.fins); break;
        case 5: build(); say(''); chooseMotor(S.mounts[0].id, S.mounts[0].motor); break;
        case 6: await example(); await fly(); await wait(1000); ui.pages.launch.scrollTop = ui.results.offsetTop - 4; break;
        case 7: await example(); await fly(); fullPlot(); break;
      }
      document.body.dataset.scene = 'done';
      await wait(1500);
      window.webkit.messageHandlers.rocketry.postMessage({action: 'sceneDone'});
    })();
    """

    /// The scene is on screen: the build machine waits for this file (tmp/scene-done in the app's
    /// data folder) before it takes the screenshot, because the engine starts slowly in a simulator.
    static func markDone() {
        try? Data().write(to: FileManager.default.temporaryDirectory.appendingPathComponent("scene-done"))
    }
}
#endif
