import SwiftUI
import ComposeApp

/// Upcoming London theatre, with the curated picks first, then on now, opening in the next month, and later.
struct TheatreView: View {
    @EnvironmentObject private var model: AppModel
    @State private var onScreen = false

    var body: some View {
        NavigationStack {
            Group {
                if model.shows == nil {
                    ProgressView()
                } else if model.theatreSections.isEmpty {
                    // A scroll view so pull to refresh still works on an empty list.
                    ScrollView {
                        VStack(spacing: 12) {
                            if model.theatreVenues.isEmpty {
                                Text("No shows listed right now")
                                    .foregroundStyle(.secondary)
                            } else {
                                // The shows are there; the filters hid them all.
                                Text("No shows match your filters")
                                    .foregroundStyle(.secondary)
                                Button("Clear filters") { model.clearShowFilters() }
                            }
                        }
                        .padding(.top, 32)
                        .frame(maxWidth: .infinity)
                    }
                } else {
                    List {
                        ForEach(model.theatreSections, id: \.section) { group in
                            Section {
                                ForEach(group.shows, id: \.self) { show in
                                    NavigationLink(value: show) {
                                        ShowRow(show: show)
                                    }
                                    .accessibilityIdentifier("show-row")
                                }
                            } header: {
                                Text(group.section.label)
                                    .font(.headingFont(.title3))
                                    .foregroundStyle(ThemeColor.primary)
                            }
                        }
                    }
                    .listStyle(.plain)
                }
            }
            .refreshable { await model.refreshShows() }
            .navigationTitle("Theatre")
            .toolbar {
                ToolbarItemGroup(placement: .primaryAction) {
                    VenueFilterMenu()
                    ShowReminderButton()
                }
            }
            .navigationDestination(for: Show.self) { ShowView(show: $0) }
            .onAppear {
                onScreen = true
                model.showPendingShowsMessage()
            }
            .onDisappear { onScreen = false }
            .onChange(of: model.pendingShowsMessage) { _ in
                if onScreen { model.showPendingShowsMessage() }
            }
        }
    }
}
