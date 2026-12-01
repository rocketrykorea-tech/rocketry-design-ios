// SPDX-License-Identifier: GPL-3.0-or-later
import SwiftUI

@main
struct RocketryDesignApp: App {
    var body: some Scene {
        // One window: two would overwrite each other's kept design (see also Info.plist).
        WindowGroup {
            AppView()
                .ignoresSafeArea(.container) // the view still ends above the keyboard
                .onOpenURL { AppController.shared.openFromOutside($0) }
        }
    }
}

private struct AppView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> AppController { AppController.shared }

    func updateUIViewController(_ controller: AppController, context: Context) {}
}
