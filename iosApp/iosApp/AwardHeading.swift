import SwiftUI
import ComposeApp

/// The award the year's books below it were nominated for; a label in the list, not a tappable row.
struct AwardHeading: View {
    let award: Award

    var body: some View {
        Text(award.displayName)
            .font(.headingFont(.subheadline, medium: true))
            .foregroundStyle(.secondary)
            .accessibilityAddTraits(.isHeader)
            .listRowSeparator(.hidden)
            .padding(.top, 8)
    }
}
