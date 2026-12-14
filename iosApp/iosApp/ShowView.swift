import SwiftUI
import ComposeApp

struct ShowView: View {
    @EnvironmentObject private var model: AppModel
    let show: Show
    @State private var imageLoaded = false

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 24) {
                if let imageUrl = show.imageUrl, let url = URL(string: imageUrl) {
                    // The box takes the screen's width and a 16:10 height; the image
                    // fills it as an overlay, so a large image can't widen the page.
                    Color.clear
                        .aspectRatio(16 / 10, contentMode: .fit)
                        .frame(maxWidth: .infinity)
                        .overlay {
                            AsyncImage(url: url) { image in
                                image.resizable().scaledToFill()
                                    .onAppear { imageLoaded = true }
                            } placeholder: {
                                Color.secondary.opacity(0.15)
                            }
                        }
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                        .accessibilityElement()
                        .accessibilityLabel("Artwork for \(show.title)")
                        // Maestro doesn't see the image inside AsyncImage, so the box says when it has loaded.
                        .accessibilityIdentifier(imageLoaded ? "show-image" : "show-image-loading")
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
