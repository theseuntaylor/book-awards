import SwiftUI
import ComposeApp

struct ShowView: View {
    @EnvironmentObject private var model: AppModel
    let show: Show

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 24) {
                if let imageUrl = show.imageUrl, let url = URL(string: imageUrl) {
                    AsyncImage(url: url) { image in
                        image.resizable().scaledToFill()
                    } placeholder: {
                        Color.secondary.opacity(0.15)
                    }
                    .frame(maxWidth: .infinity)
                    .aspectRatio(16 / 10, contentMode: .fit)
                    .clipShape(RoundedRectangle(cornerRadius: 12))
                }

                VStack(alignment: .leading, spacing: 4) {
                    Text(show.title)
                        .font(.headingFont(.title2))
                    if let credits = show.credits {
                        Text(credits).font(.bodyFont(.headline))
                    }
                    Text(show.venue)
                        .font(.bodyFont(.subheadline))
                        .foregroundStyle(.secondary)
                    Text(model.dateLabel(show))
                        .font(.bodyFont(.subheadline, medium: true))
                        .foregroundStyle(ThemeColor.primary)
                    if show.likelyToWatch {
                        LikelyToWatchChip()
                    }
                }

                ShowStatusMenu(status: model.status(of: show), onChange: { model.setStatus($0, for: show) })

                if let url = URL(string: show.url) {
                    Link(destination: url) {
                        Label("Book tickets", systemImage: "ticket")
                            .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.bordered)
                    .controlSize(.large)
                    .accessibilityIdentifier("book-tickets")
                }

                if let note = show.note {
                    BookSection(title: "Why it's here") { Text(note) }
                }
                if let description = show.description_ {
                    BookSection(title: "About") { Text(description) }
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding()
        }
        .navigationBarTitleDisplayMode(.inline)
    }
}
