import SwiftUI
import ComposeApp

struct ShowRow: View {
    @EnvironmentObject private var model: AppModel
    let show: Show

    var body: some View {
        HStack(alignment: .center, spacing: 12) {
            ShowThumbnail(imageUrl: show.imageUrl, title: show.title)
            VStack(alignment: .leading, spacing: 2) {
                Text(show.venue)
                    .font(.bodyFont(.caption, medium: true))
                    .foregroundStyle(.secondary)
                Text(show.title)
                if let line = show.note ?? show.credits {
                    Text(line)
                        .font(.bodyFont(.subheadline))
                        .foregroundStyle(.secondary)
                        .lineLimit(2)
                }
                HStack(spacing: 6) {
                    Text(model.dateLabel(show))
                        .font(.bodyFont(.subheadline, medium: true))
                        .foregroundStyle(ThemeColor.primary)
                    if show.likelyToWatch {
                        LikelyToWatchChip()
                    }
                    if let status = model.status(of: show) {
                        LabelChip(text: status.label, container: ThemeColor.secondaryContainer, content: ThemeColor.onSecondaryContainer)
                    }
                }
            }
        }
    }
}

/// The venue's artwork, cropped square; a blank tile keeps rows aligned when a show has none.
private struct ShowThumbnail: View {
    let imageUrl: String?
    let title: String

    var body: some View {
        ZStack {
            Color.secondary.opacity(0.15)
            if let imageUrl, let url = URL(string: imageUrl) {
                AsyncImage(url: url) { image in
                    image.resizable().scaledToFill()
                } placeholder: {
                    Color.clear
                }
                .accessibilityLabel("Artwork for \(title)")
            }
        }
        .frame(width: 56, height: 56)
        .clipShape(RoundedRectangle(cornerRadius: 8))
    }
}
