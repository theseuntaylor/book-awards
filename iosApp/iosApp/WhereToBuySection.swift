import SwiftUI
import ComposeApp

/// Links that search each shop for the book; the links themselves are built in Kotlin (BookShops.kt).
struct WhereToBuySection: View {
    let nomination: Nomination

    var body: some View {
        BookSection(title: "Where to buy") {
            ForEach(nomination.shopLinks, id: \.shop) { link in
                if let url = URL(string: link.url) {
                    Link(destination: url) {
                        HStack {
                            Text(link.shop)
                            Spacer()
                            Image(systemName: "arrow.up.right")
                                .font(.footnote)
                                .foregroundStyle(.secondary)
                        }
                    }
                    .accessibilityLabel(link.shop)
                    .accessibilityHint("Searches \(link.shop) for \(nomination.title)")
                }
            }
        }
    }
}
