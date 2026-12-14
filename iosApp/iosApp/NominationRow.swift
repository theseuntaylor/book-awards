import SwiftUI
import ComposeApp

struct NominationRow: View {
    let nomination: Nomination
    let readingStatus: ReadingStatus?

    var body: some View {
        HStack(alignment: .center, spacing: 12) {
            BookThumbnail(url: nomination.coverThumbnailUrl)
            HStack(alignment: .firstTextBaseline) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(nomination.award.displayName)
                        .font(.bodyFont(.caption, medium: true))
                        .foregroundStyle(.secondary)
                    Text(nomination.title)
                    HStack(spacing: 6) {
                        Text(nomination.author)
                            .font(.bodyFont(.subheadline))
                            .foregroundStyle(.secondary)
                        if let readingStatus {
                            ReadingStatusBadge(status: readingStatus)
                        }
                    }
                }
                Spacer()
                if nomination.status == .winner {
                    WinnerChip()
                } else {
                    Text(nomination.status.label)
                        .font(.bodyFont(.caption, medium: true))
                        .foregroundStyle(.secondary)
                }
            }
        }
    }
}

/// The cover, uncropped at the theatre thumbnail's height; a blank tile keeps rows aligned when a book has none.
/// Hidden from accessibility: the row already reads the title, and the UI test counts "Cover of …" images.
private struct BookThumbnail: View {
    let url: String?

    var body: some View {
        ZStack {
            Color.secondary.opacity(0.15)
            if let url, let imageURL = URL(string: url) {
                AsyncImage(url: imageURL) { image in
                    image.resizable().scaledToFill()
                } placeholder: {
                    Color.clear
                }
            }
        }
        .frame(width: 38, height: 56)
        .clipShape(RoundedRectangle(cornerRadius: 6))
        .accessibilityHidden(true)
    }
}
