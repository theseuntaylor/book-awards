import SwiftUI

/// "Likely to watch" only (off: every show), then which venues to show, as a toolbar menu of toggles;
/// the icon fills when anything is filtered out.
struct VenueFilterMenu: View {
    @EnvironmentObject private var model: AppModel

    var body: some View {
        Menu {
            Toggle("Likely to watch", isOn: $model.likelyToWatchOnly)
            Section("Venues") {
                ForEach(model.theatreVenues, id: \.self) { venue in
                    Toggle(venue, isOn: shown(venue))
                }
            }
        } label: {
            Image(systemName: filtering ? "line.3.horizontal.decrease.circle.fill" : "line.3.horizontal.decrease.circle")
        }
        .accessibilityLabel("Filter shows")
    }

    private var filtering: Bool { model.likelyToWatchOnly || !model.hiddenVenues.isEmpty }

    private func shown(_ venue: String) -> Binding<Bool> {
        Binding(
            get: { !model.hiddenVenues.contains(venue) },
            set: { isOn in
                if isOn { model.hiddenVenues.remove(venue) } else { model.hiddenVenues.insert(venue) }
            }
        )
    }
}
