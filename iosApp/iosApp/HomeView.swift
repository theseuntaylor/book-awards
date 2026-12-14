import SwiftUI
import ComposeApp

/// Home: the most recent award years as a list with year headers. Older years live in the Library tab.
struct HomeView: View {
    @EnvironmentObject private var model: AppModel
    let openLibrary: () -> Void

    var body: some View {
        NavigationStack {
            Group {
                if model.nominations == nil {
                    ProgressView()
                } else {
                    List {
                        // One pinned heading per year and award, e.g. "2026 (Booker Prize)".
                        ForEach(model.homeYears, id: \.year) { group in
                            ForEach(group.awards, id: \.award) { awardGroup in
                                Section {
                                    ForEach(awardGroup.nominations, id: \.self) { nomination in
                                        NavigationLink(value: nomination) {
                                            NominationRow(nomination: nomination, readingStatus: model.readingStatus(of: nomination))
                                        }
                                    }
                                } header: {
                                    YearAwardHeading(year: group.year, award: awardGroup.award)
                                }
                            }
                        }
                        Section {
                            Button("Earlier years are in the Library", action: openLibrary)
                        }
                    }
                    .listStyle(.plain)
                    .refreshable { await model.refresh() }
                }
            }
            .navigationTitle("Book Awards")
            .toolbar {
                ToolbarItemGroup(placement: .primaryAction) {
                    AwardFilterMenu()
                    ReminderButton()
                }
            }
            .navigationDestination(for: Nomination.self) { BookView(nomination: $0) }
        }
    }
}
