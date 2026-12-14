import SwiftUI
import ComposeApp

/// The pinned heading for one award's books in a year, e.g. "2026 (Booker Prize)"; the award is 2pt smaller.
struct YearAwardHeading: View {
    let year: Int32
    let award: Award

    var body: some View {
        let yearText = Text(String(year)).font(.headingFont(.title3))
        let awardText = Text(" (\(award.displayName))").font(.headingFont(.title3, smallerBy: 2))
        Text("\(yearText)\(awardText)")
            .foregroundStyle(ThemeColor.primary)
            .accessibilityAddTraits(.isHeader)
    }
}
