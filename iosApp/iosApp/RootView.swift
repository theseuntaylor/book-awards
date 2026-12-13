import SwiftUI

enum AppTab: Hashable {
    case home, library, theatre
}

struct RootView: View {
    @StateObject private var model = AppModel()
    @State private var tab = AppTab.home

    var body: some View {
        TabView(selection: $tab) {
            HomeView(openLibrary: { tab = .library })
                .tabItem { Label("Home", systemImage: "house") }
                .tag(AppTab.home)
            LibraryView()
                .tabItem { Label("Library", systemImage: "books.vertical") }
                .tag(AppTab.library)
            if model.theatreEnabled {
                TheatreView()
                    .tabItem { Label("Theatre", systemImage: "theatermasks") }
                    .tag(AppTab.theatre)
            }
        }
        .environmentObject(model)
        .tint(ThemeColor.primary)
        .font(.bodyFont(.body))
        .overlay(alignment: .bottom) {
            ToastView(message: model.toast)
                .padding(.bottom, 64)
        }
        .task { await model.start() }
    }
}
